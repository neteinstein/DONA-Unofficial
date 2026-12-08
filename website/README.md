# dona.pedrovicente.pt

The DONA Unofficial App's public showcase page (the unofficial app for [dona.life](https://dona.life)
home systems), plus the place people download it and its updates from.
Because the GitHub repository is private, its release files can't be linked to directly,
so a Cloudflare Worker serves both the page and the downloads:

| Path | What it serves |
| --- | --- |
| `/` | The page (`src/index.html`) |
| `/api/releases` | Every published version, newest first (the page's version list) |
| `/api/releases/latest` | The newest version, shaped like GitHub's "latest release" response (the app's update check) |
| `/download/latest` | Redirect to the newest version's download |
| `/download/<version>` | That version's APK, e.g. `/download/0.1.0.38` |

The Worker lists the releases that `.github/workflows/release.yml` publishes and streams
their APKs through its own URLs, so visitors never need GitHub access. Drafts, pre-releases
and releases without an APK are skipped. The release list is cached at the edge for five
minutes, so a new release shows up on the site within about five minutes of being published.
Each APK is cached for good after its first download.

## The GitHub token (one-time setup)

The Worker reads the private releases with a fine-grained personal access token:

1. GitHub → Settings → Developer settings → Fine-grained tokens → **Generate new token**.
   - Repository access: **Only select repositories** → `neteinstein/DONA-Unofficial`.
   - Permissions: **Contents: Read-only** (Metadata: Read-only is added automatically).
2. Store it as the Worker secret `GITHUB_TOKEN`, using either:
   - Cloudflare dashboard → Workers & Pages → `dona` → Settings → Variables and Secrets →
     **Add** → type *Secret*, name `GITHUB_TOKEN`; or
   - the command line: `npx wrangler secret put GITHUB_TOKEN` (from this folder).

Until the secret is set, the page still works but shows "Downloads are taking a short
break", and the download URLs answer `503`. When the token expires, replace the secret the
same way.

## Deploying

```sh
cd website
npx wrangler deploy
```

`wrangler.jsonc` attaches the Worker to `dona.pedrovicente.pt` as a custom domain (the
`pedrovicente.pt` zone must be on the same Cloudflare account). Deploying keeps the
`GITHUB_TOKEN` secret.

## Running it locally

```sh
cd website
npx wrangler dev --var GITHUB_TOKEN:<token>
```

`GITHUB_API` (default `https://api.github.com`) can point the Worker at a stand-in API
for testing, e.g. `--var GITHUB_API:http://127.0.0.1:8788`.

## The app's update check

The app's updater (`ReleasesApi` in `core:network`) reads
`https://dona.pedrovicente.pt/api/releases/latest` and downloads the APK from the
`browser_download_url` it returns. That response keeps the shape of GitHub's "latest
release" response (`tag_name` as `v<versionName>`, where `versionName` is
`MAJOR.MINOR.<buildNumber>`, `assets[].name`, `assets[].browser_download_url`), which the
app parses. Keep it that way when changing
the Worker: an incompatible change breaks the update check in every installed copy.
