package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Dark — Minimalist Flat Obsidian Canvas & Elevated Charcoal Cards
val VaultBackground = Color(0xFF0B0D11)
val VaultSurface = Color(0xFF151921)
val VaultSurfaceVariant = Color(0xFF1D232E)
val HairlineDark = Color(0xFF252C38)
val OutlineDark = Color(0xFF364154)
val IvoryInk = Color(0xFFF3F5F9)
val StoneInkDark = Color(0xFF98A3B5)
val MutedInkDark = Color(0xFF6B7587)
val PrimaryAccentDark = Color(0xFF6E8EFF)
val PrimaryAccentCobalt = Color(0xFF4263EB)
val OnPrimaryDark = Color(0xFF0A0E17)
val PrimaryContainerDark = Color(0xFF1D2948)
val OnPrimaryContainerDark = Color(0xFFDCE5FF)

// Semantic Status Palette — Crisp Flat Accents
val ActiveInkDark = Color(0xFF38BDF8)
val ActiveBgDark = Color(0xFF112533)

val OverdueInkDark = Color(0xFFFB7185)
val OverdueBgDark = Color(0xFF2F151D)

val PendingInkDark = Color(0xFFFBBF24)
val PendingBgDark = Color(0xFF2D2311)

val SealedInkDark = Color(0xFF34D399)
val SealedBgDark = Color(0xFF112A22)

// Funding Source Brand Colors
val SourceReddishOrangeDark = Color(0xFFFF6E4A) // Reddish Orange — Shopee SPayLater
val SourceWarmBlueDark = Color(0xFF5B9CF6)      // Warm Blue — BillEase
val SourceLightOrangeDark = Color(0xFFFFB366)   // Lighter Orange — Shopee SLoan
val SourceDeepTealDark = Color(0xFF189E94)     // Deep Teal — My Wallet
val SourceSoftSageDark = Color(0xFF95AB87)     // Soft Sage — My Savings
val SourceOthersDark = Color(0xFF94A3B8)       // Neutral Slate — Others

@Immutable
data class LedgerSemanticColors(
    val isDark: Boolean,
    val hairline: Color,
    val mutedText: Color,
    val activeInk: Color,
    val activeBg: Color,
    val overdueInk: Color,
    val overdueBg: Color,
    val pendingInk: Color,
    val pendingBg: Color,
    val sealedInk: Color,
    val sealedBg: Color,
    val sourceShopee: Color,
    val sourceBillEase: Color,
    val sourceSLoan: Color,
    val sourceMyWallet: Color,
    val sourceMySavings: Color,
    val sourceOthers: Color,
)

val DarkLedgerSemanticColors = LedgerSemanticColors(
    isDark = true,
    hairline = HairlineDark,
    mutedText = MutedInkDark,
    activeInk = ActiveInkDark,
    activeBg = ActiveBgDark,
    overdueInk = OverdueInkDark,
    overdueBg = OverdueBgDark,
    pendingInk = PendingInkDark,
    pendingBg = PendingBgDark,
    sealedInk = SealedInkDark,
    sealedBg = SealedBgDark,
    sourceShopee = SourceReddishOrangeDark,
    sourceBillEase = SourceWarmBlueDark,
    sourceSLoan = SourceLightOrangeDark,
    sourceMyWallet = SourceDeepTealDark,
    sourceMySavings = SourceSoftSageDark,
    sourceOthers = SourceOthersDark,
)

val LocalLedgerColors = staticCompositionLocalOf { DarkLedgerSemanticColors }
