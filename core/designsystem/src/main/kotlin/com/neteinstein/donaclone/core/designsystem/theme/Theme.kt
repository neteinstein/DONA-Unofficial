package com.neteinstein.donaclone.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DonaLightColorScheme =
    lightColorScheme(
        primary = DonaGreenLightPrimary,
        onPrimary = DonaGreenLightOnPrimary,
        primaryContainer = DonaGreenLightPrimaryContainer,
        onPrimaryContainer = DonaGreenLightOnPrimaryContainer,
        secondary = DonaGreenLightSecondary,
        onSecondary = DonaGreenLightOnSecondary,
        secondaryContainer = DonaGreenLightSecondaryContainer,
        onSecondaryContainer = DonaGreenLightOnSecondaryContainer,
        tertiary = DonaGreenLightTertiary,
        onTertiary = DonaGreenLightOnTertiary,
        tertiaryContainer = DonaGreenLightTertiaryContainer,
        onTertiaryContainer = DonaGreenLightOnTertiaryContainer,
        background = DonaGreenLightBackground,
        onBackground = DonaGreenLightOnSurface,
        surface = DonaGreenLightBackground,
        onSurface = DonaGreenLightOnSurface,
        onSurfaceVariant = DonaGreenLightOnSurfaceVariant,
        outline = DonaGreenLightOutline,
        outlineVariant = DonaGreenLightOutlineVariant,
        surfaceContainerLowest = DonaGreenLightSurfaceContainerLowest,
        surfaceContainerLow = DonaGreenLightSurfaceContainerLow,
        surfaceContainer = DonaGreenLightSurfaceContainer,
        surfaceContainerHigh = DonaGreenLightSurfaceContainerHigh,
        surfaceContainerHighest = DonaGreenLightSurfaceContainerHighest,
        surfaceVariant = DonaGreenLightSurfaceVariant,
        surfaceBright = DonaGreenLightBackground,
        surfaceDim = DonaGreenLightSurfaceContainerHighest,
        error = DonaRed40,
        onError = DonaGreenLightOnPrimary,
        errorContainer = DonaRed90,
        onErrorContainer = DonaRed10,
    )

private val DonaDarkColorScheme =
    darkColorScheme(
        primary = DonaGreenDarkPrimary,
        onPrimary = DonaGreenDarkOnPrimary,
        primaryContainer = DonaGreenDarkPrimaryContainer,
        onPrimaryContainer = DonaGreenDarkOnPrimaryContainer,
        secondary = DonaGreenDarkSecondary,
        onSecondary = DonaGreenDarkOnSecondary,
        secondaryContainer = DonaGreenDarkSecondaryContainer,
        onSecondaryContainer = DonaGreenDarkOnSecondaryContainer,
        tertiary = DonaGreenDarkTertiary,
        onTertiary = DonaGreenDarkOnTertiary,
        tertiaryContainer = DonaGreenDarkTertiaryContainer,
        onTertiaryContainer = DonaGreenDarkOnTertiaryContainer,
        background = DonaGreenDarkBackground,
        onBackground = DonaGreenDarkOnSurface,
        surface = DonaGreenDarkBackground,
        onSurface = DonaGreenDarkOnSurface,
        onSurfaceVariant = DonaGreenDarkOnSurfaceVariant,
        outline = DonaGreenDarkOutline,
        outlineVariant = DonaGreenDarkOutlineVariant,
        surfaceContainerLowest = DonaGreenDarkSurfaceContainerLowest,
        surfaceContainerLow = DonaGreenDarkSurfaceContainerLow,
        surfaceContainer = DonaGreenDarkSurfaceContainer,
        surfaceContainerHigh = DonaGreenDarkSurfaceContainerHigh,
        surfaceContainerHighest = DonaGreenDarkSurfaceContainerHighest,
        surfaceVariant = DonaGreenDarkSurfaceContainerHighest,
        surfaceBright = DonaGreenDarkSurfaceContainerHighest,
        surfaceDim = DonaGreenDarkBackground,
        error = DonaRed80,
        onError = DonaRed20,
        errorContainer = DonaRed30,
        onErrorContainer = DonaRed90,
    )

/**
 * App-wide Material3 theme. By default uses the DONA green palette (the same colours as the
 * project website's mock-ups) in both light and dark variants. On Android 12+, when
 * [useDynamicColor] is true (the user's "Wallpaper colors" setting), the scheme is derived
 * from the wallpaper instead.
 */
@Composable
fun DonaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme =
        when {
            useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            darkTheme -> DonaDarkColorScheme
            else -> DonaLightColorScheme
        }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DonaTypography,
        shapes = DonaShapes,
        content = content,
    )
}
