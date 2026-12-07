package com.neteinstein.donaclone.core.model

/** A published release newer than the currently installed build, as identified by `UpdateRepository.checkForUpdate`. */
data class AppUpdate(
    val versionName: String,
    val versionCode: Int,
    val apkDownloadUrl: String,
)
