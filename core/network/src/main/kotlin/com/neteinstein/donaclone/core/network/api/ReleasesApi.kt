package com.neteinstein.donaclone.core.network.api

import com.neteinstein.donaclone.core.network.dto.ReleaseDto
import retrofit2.http.GET

/**
 * Boundary to the app's own release site (dona.pedrovicente.pt, served by `website/src/worker.js`),
 * used to check for and download newer builds of this app — see `.github/workflows/release.yml`
 * for how each release and its signed APK are produced. The site reads the (private) repository's
 * releases itself and streams the APKs from its own URLs, so no GitHub access or token is needed
 * here.
 */
interface ReleasesApi {
    @GET("api/releases/latest")
    suspend fun getLatestRelease(): ReleaseDto
}
