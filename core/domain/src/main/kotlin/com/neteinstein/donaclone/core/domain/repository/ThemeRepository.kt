package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface ThemeRepository {
    fun observeThemeMode(): Flow<ThemeMode>

    suspend fun setThemeMode(mode: ThemeMode)

    /** Whether the app takes its colors from the phone's wallpaper (Android 12+) rather than its
     * own green palette. */
    fun observeUseWallpaperColors(): Flow<Boolean>

    suspend fun setUseWallpaperColors(enabled: Boolean)
}
