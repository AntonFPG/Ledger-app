package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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

/**
 * Forces the minimalist dark-only vault theme across the entire app,
 * ignoring system light mode. Keeps the existing `darkTheme` parameter
 * signature for call-site compatibility.
 */
@Composable
fun InkLedgerTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLedgerColors provides DarkLedgerSemanticColors) {
        MaterialTheme(
            colorScheme = DarkInkVaultColorScheme,
            typography = LedgerTypography,
            shapes = InkLedgerShapes,
            content = content,
        )
    }
}
