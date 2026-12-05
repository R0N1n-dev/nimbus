package com.nimbus.downloader.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class NimbusThemeMode { SYSTEM, LIGHT, DARK }

enum class Accent { MINT, LAVENDER, PEACH, ROSE, SKY, BUTTER }

fun Palette.withAccent(accent: Accent): Palette = when (accent) {
    Accent.MINT -> this
    Accent.LAVENDER -> copy(mint = lavender, mintDeep = lavenderDeep, mintContainer = lavenderContainer)
    Accent.PEACH -> copy(mint = peach, mintDeep = peachDeep, mintContainer = peachContainer)
    Accent.ROSE -> copy(mint = rose, mintDeep = roseDeep, mintContainer = roseContainer)
    Accent.SKY -> copy(mint = sky, mintDeep = skyDeep, mintContainer = skyContainer)
    Accent.BUTTER -> copy(mint = butter, mintDeep = butterDeep, mintContainer = butterContainer)
}

@Immutable
data class NimbusAppearance(
    val palette: Palette,
    val isDark: Boolean,
)

val LocalPalette = staticCompositionLocalOf { PaperLight }
val LocalType = staticCompositionLocalOf { NimbusTypography }

@Composable
fun NimbusTheme(
    mode: NimbusThemeMode = NimbusThemeMode.SYSTEM,
    amoled: Boolean = false,
    accent: Accent = Accent.MINT,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        NimbusThemeMode.SYSTEM -> isSystemInDarkTheme()
        NimbusThemeMode.LIGHT -> false
        NimbusThemeMode.DARK -> true
    }
    val palette = when {
        dark && amoled -> PaperAmoled
        dark -> PaperDark
        else -> PaperLight
    }.withAccent(accent)
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalType provides NimbusTypography,
    ) {
        MaterialTheme(
            colorScheme = if (dark) m3Dark(palette) else m3Light(palette),
            content = content,
        )
    }
}

object NimbusThemeValues {
    val palette: Palette
        @Composable get() = LocalPalette.current
    val type: NimbusType
        @Composable get() = LocalType.current
}

private fun m3Light(p: Palette) = lightColorScheme(
    primary = p.mintDeep,
    onPrimary = Color.White,
    primaryContainer = p.mintContainer,
    onPrimaryContainer = p.ink,
    secondary = p.lavenderDeep,
    onSecondary = Color.White,
    secondaryContainer = p.lavenderContainer,
    onSecondaryContainer = p.ink,
    tertiary = p.peachDeep,
    onTertiary = Color.White,
    tertiaryContainer = p.peachContainer,
    onTertiaryContainer = p.ink,
    error = p.roseDeep,
    onError = Color.White,
    errorContainer = p.roseContainer,
    onErrorContainer = p.ink,
    background = p.background,
    onBackground = p.ink,
    surface = p.surface,
    onSurface = p.ink,
    surfaceVariant = p.surfaceAlt,
    onSurfaceVariant = p.inkMuted,
    outline = p.outline,
    outlineVariant = p.outline,
)

private fun m3Dark(p: Palette) = darkColorScheme(
    primary = p.mintDeep,
    onPrimary = p.background,
    primaryContainer = p.mintContainer,
    onPrimaryContainer = p.ink,
    secondary = p.lavenderDeep,
    onSecondary = p.background,
    secondaryContainer = p.lavenderContainer,
    onSecondaryContainer = p.ink,
    tertiary = p.peachDeep,
    onTertiary = p.background,
    tertiaryContainer = p.peachContainer,
    onTertiaryContainer = p.ink,
    error = p.roseDeep,
    onError = p.background,
    errorContainer = p.roseContainer,
    onErrorContainer = p.ink,
    background = p.background,
    onBackground = p.ink,
    surface = p.surface,
    onSurface = p.ink,
    surfaceVariant = p.surfaceAlt,
    onSurfaceVariant = p.inkMuted,
    outline = p.outline,
    outlineVariant = p.outline,
)
