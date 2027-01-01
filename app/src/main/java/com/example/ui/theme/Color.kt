package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Light — Crisp Slate & Rounded Cobalt
val PaperBackground = Color(0xFFF3F6FA)
val CottonSurface = Color(0xFFFFFFFF)
val PaperSurfaceVariant = Color(0xFFEAEEF5)
val HairlineLight = Color(0xFFDDE3EE)
val OutlineLight = Color(0xFFC5CFE0)
val ObsidianInk = Color(0xFF10141C)
val GraphiteInk = Color(0xFF566073)
val MutedInkLight = Color(0xFF8792A5)
val PrimaryAccentLight = Color(0xFF4263EB)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFE5ECFF)
val OnPrimaryContainerLight = Color(0xFF1B328E)

// Dark — Deep Obsidian Canvas & Soft Elevated Charcoal Cards
val VaultBackground = Color(0xFF0B0D11)
val VaultSurface = Color(0xFF151921)
val VaultSurfaceVariant = Color(0xFF1D232E)
val HairlineDark = Color(0xFF252C38)
val OutlineDark = Color(0xFF364154)
val IvoryInk = Color(0xFFF3F5F9)
val StoneInkDark = Color(0xFF98A3B5)
val MutedInkDark = Color(0xFF6B7587)
val PrimaryAccentDark = Color(0xFF6E8EFF)
val OnPrimaryDark = Color(0xFF0A0E17)
val PrimaryContainerDark = Color(0xFF1D2948)
val OnPrimaryContainerDark = Color(0xFFDCE5FF)

// Semantic Status Palette — Crisp & Scannable on Dark + Light
val ActiveInkLight = Color(0xFF0284C7)
val ActiveBgLight = Color(0xFFE0F2FE)
val ActiveInkDark = Color(0xFF38BDF8)
val ActiveBgDark = Color(0xFF112533)

val OverdueInkLight = Color(0xFFE11D48)
val OverdueBgLight = Color(0xFFFFE4E8)
val OverdueInkDark = Color(0xFFFB7185)
val OverdueBgDark = Color(0xFF2F151D)

val PendingInkLight = Color(0xFFD97706)
val PendingBgLight = Color(0xFFFEF3C7)
val PendingInkDark = Color(0xFFFBBF24)
val PendingBgDark = Color(0xFF2D2311)

val SealedInkLight = Color(0xFF059669)
val SealedBgLight = Color(0xFFD1FAE5)
val SealedInkDark = Color(0xFF34D399)
val SealedBgDark = Color(0xFF112A22)

// Funding Source Brand Colors (User-Provided Career Color Palette)
val SourceGoldenAmberDark = Color(0xFFFFC557)  // Golden Amber — Shopee SPayLater
val SourceGoldenAmberLight = Color(0xFFD99B1C)
val SourceSlateBlueDark = Color(0xFF7B8BB2)    // Slate Blue — BillEase
val SourceSlateBlueLight = Color(0xFF626F91)
val SourceSunsetCoralDark = Color(0xFFFF7A5F)  // Sunset Coral — Shopee SLoan
val SourceSunsetCoralLight = Color(0xFFE55D42)
val SourceDeepTealDark = Color(0xFF189E94)     // Deep Teal — My Wallet
val SourceDeepTealLight = Color(0xFF036E66)
val SourceSoftSageDark = Color(0xFF95AB87)     // Soft Sage — My Savings
val SourceSoftSageLight = Color(0xFF6E8760)
val SourceOthersDark = Color(0xFF94A3B8)       // Neutral Slate — Others
val SourceOthersLight = Color(0xFF64748B)

// Glass Surface & Ambient Mesh Tokens (iPhone-style frosted materials)
val GlassFillLight = Color(0x9EFFFFFF)         // ~62% translucent white
val GlassFillStrongLight = Color(0xD9FFFFFF)   // ~85% frosted white (dialogs / reduce transparency)
val GlassBorderTopLight = Color(0xD9FFFFFF)    // Bright top rim catch
val GlassBorderBottomLight = Color(0x38FFFFFF) // Soft bottom rim
val GlassHighlightTopLight = Color(0x70FFFFFF) // Upper 20% specular wash
val GlassShadowLight = Color(0x1F102052)       // Cool low-opacity ambient shadow
val GlassBlobPrimaryLight = Color(0x384263EB)  // Soft cobalt ambient blob
val GlassBlobSecondaryLight = Color(0x3B7DD3FC)// Soft sky ambient blob
val GlassBlobTertiaryLight = Color(0x2614B8A6) // Subtle teal ambient blob

val GlassFillDark = Color(0x17FFFFFF)          // ~9% smoked translucent glass over dark canvas
val GlassFillStrongDark = Color(0xE8161B26)    // ~91% smoked frosted glass (dialogs / reduce transparency)
val GlassBorderTopDark = Color(0x61FFFFFF)     // ~38% cool top rim catch
val GlassBorderBottomDark = Color(0x14FFFFFF)  // ~8% subtle bottom rim
val GlassHighlightTopDark = Color(0x21FFFFFF)  // Upper 20% faint cool highlight
val GlassShadowDark = Color(0x75000000)        // Deep ambient drop shadow
val GlassBlobPrimaryDark = Color(0x3B4263EB)   // Deep cobalt glow blob
val GlassBlobSecondaryDark = Color(0x2638BDF8) // Soft sky glow blob
val GlassBlobTertiaryDark = Color(0x1FFF7A5F)  // Hint of warm coral glow blob

@Immutable
data class LedgerSemanticColors(
    val isDark: Boolean,
    val hairline: Color,
    val mutedText: Color,
    val rimHighlight: Color,
    val rimShadow: Color,
    val surfaceTopSheen: Color,
    val surfaceBottomShade: Color,
    val insetShadowTop: Color,
    val insetHighlightBottom: Color,
    val cardShadow: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassHighlightTop: Color,
    val glassShadow: Color,
    val glassBlobPrimary: Color,
    val glassBlobSecondary: Color,
    val glassBlobTertiary: Color,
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

val LightLedgerSemanticColors = LedgerSemanticColors(
    isDark = false,
    hairline = HairlineLight,
    mutedText = MutedInkLight,
    rimHighlight = GlassBorderTopLight,
    rimShadow = Color(0x66C3CCDC),
    surfaceTopSheen = GlassHighlightTopLight,
    surfaceBottomShade = Color(0x0A10141C),
    insetShadowTop = Color(0x1F10141C),
    insetHighlightBottom = Color(0xD9FFFFFF),
    cardShadow = GlassShadowLight,
    glassFill = GlassFillLight,
    glassFillStrong = GlassFillStrongLight,
    glassBorderTop = GlassBorderTopLight,
    glassBorderBottom = GlassBorderBottomLight,
    glassHighlightTop = GlassHighlightTopLight,
    glassShadow = GlassShadowLight,
    glassBlobPrimary = GlassBlobPrimaryLight,
    glassBlobSecondary = GlassBlobSecondaryLight,
    glassBlobTertiary = GlassBlobTertiaryLight,
    activeInk = ActiveInkLight,
    activeBg = ActiveBgLight,
    overdueInk = OverdueInkLight,
    overdueBg = OverdueBgLight,
    pendingInk = PendingInkLight,
    pendingBg = PendingBgLight,
    sealedInk = SealedInkLight,
    sealedBg = SealedBgLight,
    sourceShopee = SourceGoldenAmberLight,
    sourceBillEase = SourceSlateBlueLight,
    sourceSLoan = SourceSunsetCoralLight,
    sourceMyWallet = SourceDeepTealLight,
    sourceMySavings = SourceSoftSageLight,
    sourceOthers = SourceOthersLight,
)

val DarkLedgerSemanticColors = LedgerSemanticColors(
    isDark = true,
    hairline = HairlineDark,
    mutedText = MutedInkDark,
    rimHighlight = GlassBorderTopDark,
    rimShadow = Color(0x40000000),
    surfaceTopSheen = GlassHighlightTopDark,
    surfaceBottomShade = Color(0x24000000),
    insetShadowTop = Color(0x54000000),
    insetHighlightBottom = Color(0x14FFFFFF),
    cardShadow = GlassShadowDark,
    glassFill = GlassFillDark,
    glassFillStrong = GlassFillStrongDark,
    glassBorderTop = GlassBorderTopDark,
    glassBorderBottom = GlassBorderBottomDark,
    glassHighlightTop = GlassHighlightTopDark,
    glassShadow = GlassShadowDark,
    glassBlobPrimary = GlassBlobPrimaryDark,
    glassBlobSecondary = GlassBlobSecondaryDark,
    glassBlobTertiary = GlassBlobTertiaryDark,
    activeInk = ActiveInkDark,
    activeBg = ActiveBgDark,
    overdueInk = OverdueInkDark,
    overdueBg = OverdueBgDark,
    pendingInk = PendingInkDark,
    pendingBg = PendingBgDark,
    sealedInk = SealedInkDark,
    sealedBg = SealedBgDark,
    sourceShopee = SourceGoldenAmberDark,
    sourceBillEase = SourceSlateBlueDark,
    sourceSLoan = SourceSunsetCoralDark,
    sourceMyWallet = SourceDeepTealDark,
    sourceMySavings = SourceSoftSageDark,
    sourceOthers = SourceOthersDark,
)

val LocalLedgerColors = staticCompositionLocalOf { DarkLedgerSemanticColors }
