package com.neteinstein.donaclone.core.data.update

import com.neteinstein.donaclone.core.network.donaJson
import com.neteinstein.donaclone.core.network.dto.ReleaseAssetDto
import com.neteinstein.donaclone.core.network.dto.ReleaseDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdateRepositoryImplTest {
    @Test
    fun `parses version and download url from the tag and apk asset`() {
        val release =
            ReleaseDto(
                tagName = "v0.1.0.123",
                assets =
                    listOf(
                        ReleaseAssetDto(
                            name = "DONA-Unofficial-App-0.1.0.123.apk",
                            browserDownloadUrl = "https://example.com/download/0.1.0.123",
                        ),
                    ),
            )

        val update = parseRelease(release)

        assertEquals("0.1.0.123", update.versionName)
        assertEquals(123, update.versionCode)
        assertEquals("https://example.com/download/0.1.0.123", update.apkDownloadUrl)
    }

    @Test
    fun `parses the release site's latest-release response`() {
        // Verbatim what website/src/worker.js answers on /api/releases/latest.
        val body =
            """
            {"tag_name":"v0.1.0.38","name":"Release 0.1.0.38","published_at":"2026-10-07T14:52:39Z",
            "assets":[{"name":"DONA-Unofficial-App-0.1.0.38.apk","size":24117248,
            "content_type":"application/vnd.android.package-archive",
            "browser_download_url":"https://dona.pedrovicente.pt/download/0.1.0.38"}]}
            """.trimIndent()

        val update = parseRelease(donaJson().decodeFromString(ReleaseDto.serializer(), body))

        assertEquals("0.1.0.38", update.versionName)
        assertEquals(38, update.versionCode)
        assertEquals("https://dona.pedrovicente.pt/download/0.1.0.38", update.apkDownloadUrl)
    }

    @Test
    fun `picks the apk asset among other release assets`() {
        val release =
            ReleaseDto(
                tagName = "v0.1.0.456",
                assets =
                    listOf(
                        ReleaseAssetDto(name = "checksums.txt", browserDownloadUrl = "https://example.com/checksums.txt"),
                        ReleaseAssetDto(name = "DONA-Unofficial-App-0.1.0.456.apk", browserDownloadUrl = "https://example.com/app.apk"),
                    ),
            )

        val update = parseRelease(release)

        assertEquals("https://example.com/app.apk", update.apkDownloadUrl)
    }

    @Test
    fun `throws when the latest release has no apk asset`() {
        val release =
            ReleaseDto(
                tagName = "v0.1.0.789",
                assets = listOf(ReleaseAssetDto(name = "checksums.txt", browserDownloadUrl = "https://example.com/checksums.txt")),
            )

        assertThrows(IllegalStateException::class.java) { parseRelease(release) }
    }

    @Test
    fun `throws when the tag has no trailing build number`() {
        val release =
            ReleaseDto(
                tagName = "v0.1.0-beta",
                assets = listOf(ReleaseAssetDto(name = "DONA.apk", browserDownloadUrl = "https://example.com/app.apk")),
            )

        assertThrows(IllegalStateException::class.java) { parseRelease(release) }
    }
}
