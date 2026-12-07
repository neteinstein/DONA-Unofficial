// The dona.pedrovicente.pt Worker: serves the showcase page and hands out the app's APKs.
//
// Releases are published on the (private) GitHub repo by .github/workflows/release.yml. This
// Worker reads them with a read-only token (the GITHUB_TOKEN secret) and streams the APKs through
// its own URLs, so visitors and the app never need GitHub access.
//
//   GET /                      the page
//   GET /api/releases          every published version, newest first (used by the page)
//   GET /api/releases/latest   the newest one, shaped like GitHub's "latest release" response,
//                              so the in-app updater can point here instead of at GitHub
//   GET /download/latest       302 to the newest version's download
//   GET /download/<version>    the APK itself, e.g. /download/0.1.0.38

import page from "./index.html";

const APK_TYPE = "application/vnd.android.package-archive";
const RELEASES_TTL_SECONDS = 300;
const MAX_RELEASE_PAGES = 5;
const VERSION_PATTERN = /^\d+(?:\.\d+){1,3}$/;

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method !== "GET" && request.method !== "HEAD") {
      return new Response("Method not allowed", { status: 405, headers: { Allow: "GET, HEAD" } });
    }

    try {
      const path = url.pathname.replace(/\/+$/, "") || "/";
      if (path === "/" || path === "/index.html") return htmlResponse(request, page, 200);
      if (path === "/api/releases") return await releasesResponse(env, ctx);
      if (path === "/api/releases/latest") return await latestReleaseResponse(url, env, ctx);
      if (path === "/download/latest") return await latestDownloadRedirect(url, env, ctx);
      if (path.startsWith("/download/")) {
        const version = decodeURIComponent(path.slice("/download/".length));
        if (VERSION_PATTERN.test(version)) return await downloadResponse(request, url, env, ctx, version);
      }
      if (path === "/favicon.svg" || path === "/favicon.ico") return faviconResponse();
      if (path === "/robots.txt") {
        return new Response("User-agent: *\nAllow: /\n", { headers: { "Content-Type": "text/plain; charset=utf-8" } });
      }
      return htmlResponse(request, NOT_FOUND_PAGE, 404);
    } catch (error) {
      console.error(JSON.stringify({ message: "request failed", path: url.pathname, error: errorMessage(error) }));
      return new Response("Something went wrong. Please try again in a moment.", {
        status: 500,
        headers: { "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-store" },
      });
    }
  },
};

// ---------------------------------------------------------------------------------------------
// Releases

/**
 * Every published release with an APK, newest first, as
 * `{ version, publishedAt, size, assetId }`. Cached at the edge for a few minutes so a busy page
 * doesn't spend the token's GitHub rate limit. Returns null when GitHub can't be reached or no
 * token is configured.
 */
async function getReleases(env, ctx) {
  if (!env.GITHUB_TOKEN || !env.GITHUB_REPO) {
    console.error(JSON.stringify({ message: "releases unavailable", reason: "GITHUB_TOKEN or GITHUB_REPO not configured" }));
    return null;
  }

  const cache = caches.default;
  const cacheKey = new Request(`https://releases.cache.invalid/${env.GITHUB_REPO}`);
  const cached = await cache.match(cacheKey);
  if (cached) return cached.json();

  const releases = [];
  for (let pageNumber = 1; pageNumber <= MAX_RELEASE_PAGES; pageNumber++) {
    const response = await gitHubFetch(env, `/repos/${env.GITHUB_REPO}/releases?per_page=100&page=${pageNumber}`);
    if (!response.ok) {
      console.error(JSON.stringify({ message: "listing releases failed", status: response.status }));
      return null;
    }
    const batch = await response.json();
    for (const release of batch) {
      const parsed = parseRelease(release);
      if (parsed) releases.push(parsed);
    }
    if (batch.length < 100) break;
  }
  releases.sort((a, b) => compareVersions(b.version, a.version));

  const toCache = new Response(JSON.stringify(releases), {
    headers: { "Content-Type": "application/json", "Cache-Control": `max-age=${RELEASES_TTL_SECONDS}` },
  });
  ctx.waitUntil(cache.put(cacheKey, toCache));
  return releases;
}

function parseRelease(release) {
  if (release.draft || release.prerelease) return null;
  const version = String(release.tag_name || "").replace(/^v/, "");
  if (!VERSION_PATTERN.test(version)) return null;
  const apk = (release.assets || []).find((asset) => /\.apk$/i.test(asset.name));
  if (!apk) return null;
  return { version, publishedAt: release.published_at, size: apk.size, assetId: apk.id };
}

function compareVersions(a, b) {
  const left = a.split(".").map(Number);
  const right = b.split(".").map(Number);
  for (let i = 0; i < Math.max(left.length, right.length); i++) {
    const difference = (left[i] || 0) - (right[i] || 0);
    if (difference !== 0) return difference;
  }
  return 0;
}

async function releasesResponse(env, ctx) {
  const releases = await getReleases(env, ctx);
  const body = {
    available: releases !== null,
    releases: (releases || []).map((release) => ({
      version: release.version,
      publishedAt: release.publishedAt,
      size: release.size,
      url: `/download/${release.version}`,
    })),
  };
  return jsonResponse(body, releases ? `public, max-age=60` : "no-store");
}

/** The newest release in the shape of GitHub's "get the latest release" API. */
async function latestReleaseResponse(url, env, ctx) {
  const releases = await getReleases(env, ctx);
  if (releases === null) return jsonResponse({ message: "Releases are unavailable right now" }, "no-store", 503);
  const latest = releases[0];
  if (!latest) return jsonResponse({ message: "Not Found" }, "no-store", 404);
  return jsonResponse(
    {
      tag_name: `v${latest.version}`,
      name: `Release ${latest.version}`,
      published_at: latest.publishedAt,
      assets: [
        {
          name: `DONA-Unofficial-App-${latest.version}.apk`,
          size: latest.size,
          content_type: APK_TYPE,
          browser_download_url: `${url.origin}/download/${latest.version}`,
        },
      ],
    },
    "public, max-age=60",
  );
}

async function latestDownloadRedirect(url, env, ctx) {
  const releases = await getReleases(env, ctx);
  const latest = releases?.[0];
  if (!latest) return new Response("No download is available right now.", { status: 503, headers: { "Cache-Control": "no-store" } });
  return new Response(null, {
    status: 302,
    headers: { Location: `${url.origin}/download/${latest.version}`, "Cache-Control": "public, max-age=60" },
  });
}

/**
 * Streams one version's APK. A published version's file never changes, so a copy is kept in the
 * edge cache for later downloads in the same region.
 */
async function downloadResponse(request, url, env, ctx, version) {
  const cache = caches.default;
  const cacheKey = new Request(`${url.origin}/download/${version}`);
  const cached = await cache.match(cacheKey);
  if (cached) return request.method === "HEAD" ? new Response(null, cached) : cached;

  const releases = await getReleases(env, ctx);
  if (releases === null) return new Response("Downloads are unavailable right now.", { status: 503, headers: { "Cache-Control": "no-store" } });
  const release = releases.find((candidate) => candidate.version === version);
  if (!release) return new Response("There's no such version.", { status: 404, headers: { "Cache-Control": "no-store" } });

  const headers = new Headers({
    "Content-Type": APK_TYPE,
    "Content-Disposition": `attachment; filename="DONA-Unofficial-App-${version}.apk"`,
    "Cache-Control": "public, max-age=31536000, immutable",
    "X-Content-Type-Options": "nosniff",
  });
  if (request.method === "HEAD") {
    headers.set("Content-Length", String(release.size));
    return new Response(null, { headers });
  }

  // GitHub answers with a redirect to a short-lived signed URL for the file. Follow it by hand,
  // without the token, which must not be sent to the storage host.
  const assetResponse = await gitHubFetch(env, `/repos/${env.GITHUB_REPO}/releases/assets/${release.assetId}`, {
    accept: "application/octet-stream",
    redirect: "manual",
  });
  const location = assetResponse.headers.get("Location");
  const fileResponse =
    assetResponse.status >= 300 && assetResponse.status < 400 && location ? await fetch(location) : assetResponse;
  if (!fileResponse.ok || !fileResponse.body) {
    console.error(JSON.stringify({ message: "apk download failed", version, status: fileResponse.status }));
    return new Response("This download is unavailable right now.", { status: 502, headers: { "Cache-Control": "no-store" } });
  }

  const length = fileResponse.headers.get("Content-Length");
  if (length) headers.set("Content-Length", length);
  const response = new Response(fileResponse.body, { headers });
  ctx.waitUntil(cache.put(cacheKey, response.clone()));
  return response;
}

function gitHubFetch(env, path, { accept = "application/vnd.github+json", redirect = "follow" } = {}) {
  const base = env.GITHUB_API || "https://api.github.com";
  return fetch(`${base}${path}`, {
    redirect,
    headers: {
      Accept: accept,
      Authorization: `Bearer ${env.GITHUB_TOKEN}`,
      "User-Agent": "dona-site",
      "X-GitHub-Api-Version": "2022-11-28",
    },
  });
}

// ---------------------------------------------------------------------------------------------
// Responses

const SECURITY_HEADERS = {
  "Content-Security-Policy":
    "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; " +
    "connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'",
  "Referrer-Policy": "strict-origin-when-cross-origin",
  "X-Content-Type-Options": "nosniff",
  "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
};

function htmlResponse(request, html, status) {
  return new Response(request.method === "HEAD" ? null : html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": status === 200 ? "public, max-age=300" : "no-store",
      ...SECURITY_HEADERS,
    },
  });
}

function jsonResponse(body, cacheControl, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": cacheControl,
      "Access-Control-Allow-Origin": "*",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

const FAVICON =
  '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">' +
  '<stop offset="0" stop-color="#19c46e"/><stop offset="1" stop-color="#00873f"/></linearGradient></defs>' +
  '<rect width="64" height="64" rx="16" fill="url(#g)"/><g fill="none" stroke="#fff" stroke-linecap="round" stroke-linejoin="round" ' +
  'transform="translate(-7.2 -.9) scale(.7)"><path stroke-width="5" d="M48 78V60h12v18h15V54h9L54 27 24 54h9v24z"/>' +
  '<path stroke-width="3" d="M70 28a6 6 0 0 1 6 6M70 22a12 12 0 0 1 12 12M70 16a18 18 0 0 1 18 18"/></g></svg>';

function faviconResponse() {
  return new Response(FAVICON, {
    headers: { "Content-Type": "image/svg+xml", "Cache-Control": "public, max-age=86400" },
  });
}

const NOT_FOUND_PAGE = `<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Not found · DONA Unofficial App</title>
<link rel="icon" href="/favicon.svg" type="image/svg+xml">
<style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#050d0b;color:#eafff4;
font:16px/1.5 ui-sans-serif,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;text-align:center}
a{color:#3ddc97}h1{font-size:4rem;margin:0;letter-spacing:-.04em}</style></head>
<body><main><h1>404</h1><p>This page took a wrong turn.</p><p><a href="/">Back home</a></p></main></body></html>`;

function errorMessage(error) {
  return error instanceof Error ? error.message : String(error);
}
