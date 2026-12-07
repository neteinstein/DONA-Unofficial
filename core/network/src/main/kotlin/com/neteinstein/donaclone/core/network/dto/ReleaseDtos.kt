package com.neteinstein.donaclone.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The fields this client needs from the release site's `api/releases/latest` response, which
 * deliberately keeps the shape of GitHub's "get the latest release" response.
 */
@Serializable
data class ReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val assets: List<ReleaseAssetDto> = emptyList(),
)

@Serializable
data class ReleaseAssetDto(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
)
