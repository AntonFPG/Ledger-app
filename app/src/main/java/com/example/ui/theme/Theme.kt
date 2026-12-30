package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightInkPaperColorScheme = lightColorScheme(
    primary = PrimaryAccentLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = GraphiteInk,
    onSecondary = CottonSurface,
    secondaryContainer = PaperSurfaceVariant,
    onSecondaryContainer = ObsidianInk,
    tertiary = SealedInkLight,
    onTertiary = CottonSurface,
    background = PaperBackground,
    onBackground = ObsidianInk,
    surface = CottonSurface,
    onSurface = ObsidianInk,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = GraphiteInk,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = CottonSurface,
    surfaceContainerLow = PaperBackground,
    surfaceContainer = CottonSurface,
    surfaceContainerHigh = CottonSurface,
    surfaceContainerHighest = PaperSurfaceVariant,
    outline = OutlineLight,
    outlineVariant = HairlineLight,
    error = OverdueInkLight,
    onError = CottonSurface,
    errorContainer = OverdueBgLight,
    onErrorContainer = OverdueInkLight,
)

private val DarkInkVaultColorScheme = darkColorScheme(
    primary = PrimaryAccentDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = StoneInkDark,
    onSecondary = VaultBackground,
    secondaryContainer = VaultSurfaceVariant,
    onSecondaryContainer = IvoryInk,
    tertiary = SealedInkDark,
    onTertiary = VaultBackground,
    background = VaultBackground,
    onBackground = IvoryInk,
    surface = VaultSurface,
    onSurface = IvoryInk,
    surfaceVariant = VaultSurfaceVariant,
    onSurfaceVariant = StoneInkDark,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = VaultBackground,
    surfaceContainerLow = VaultSurface,
    surfaceContainer = VaultSurface,
    surfaceContainerHigh = VaultSurface,
    surfaceContainerHighest = VaultSurfaceVariant,
    outline = OutlineDark,
    outlineVariant = HairlineDark,
    error = OverdueInkDark,
    onError = VaultBackground,
    errorContainer = OverdueBgDark,
    onErrorContainer = OverdueInkDark,
)

val InkLedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
private fun animateThemeColor(target: Color, label: String): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 240),
        label = label,
    )
    return animated
}

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    return target.copy(
        primary = animateThemeColor(target.primary, "primary"),
        onPrimary = animateThemeColor(target.onPrimary, "onPrimary"),
        primaryContainer = animateThemeColor(target.primaryContainer, "primaryContainer"),
        onPrimaryContainer = animateThemeColor(target.onPrimaryContainer, "onPrimaryContainer"),
        background = animateThemeColor(target.background, "background"),
        onBackground = animateThemeColor(target.onBackground, "onBackground"),
        surface = animateThemeColor(target.surface, "surface"),
        onSurface = animateThemeColor(target.onSurface, "onSurface"),
        surfaceVariant = animateThemeColor(target.surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = animateThemeColor(target.onSurfaceVariant, "onSurfaceVariant"),
        surfaceContainerLowest = animateThemeColor(target.surfaceContainerLowest, "surfaceContainerLowest"),
        surfaceContainerLow = animateThemeColor(target.surfaceContainerLow, "surfaceContainerLow"),
        surfaceContainer = animateThemeColor(target.surfaceContainer, "surfaceContainer"),
        surfaceContainerHigh = animateThemeColor(target.surfaceContainerHigh, "surfaceContainerHigh"),
        surfaceContainerHighest = animateThemeColor(target.surfaceContainerHighest, "surfaceContainerHighest"),
        outline = animateThemeColor(target.outline, "outline"),
        outlineVariant = animateThemeColor(target.outlineVariant, "outlineVariant"),
    )
}

@Composable
fun InkLedgerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val targetScheme = if (darkTheme) DarkInkVaultColorScheme else LightInkPaperColorScheme
    val colorScheme = animatedColorScheme(targetScheme)
    val semanticColors = if (darkTheme) DarkLedgerSemanticColors else LightLedgerSemanticColors

    CompositionLocalProvider(LocalLedgerColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LedgerTypography,
            shapes = InkLedgerShapes,
            content = content,
        )
    }
}
