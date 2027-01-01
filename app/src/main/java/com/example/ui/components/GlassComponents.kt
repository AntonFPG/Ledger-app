package com.example.ui.components

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.InkLedgerTheme
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureLarge

/**
 * Checks whether system animations/transparency cues are reduced so frosted surfaces
 * gracefully switch to higher-opacity fills for accessibility and readability.
 */
@Composable
fun rememberReduceTransparencyEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        isReduceTransparencyEnabled(context)
    }
}

private fun isReduceTransparencyEnabled(context: Context): Boolean {
    return runCatching {
        val resolver = context.contentResolver
        val animScale = Settings.Global.getFloat(
            resolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        val transScale = Settings.Global.getFloat(
            resolver,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            1f,
        )
        animScale == 0f && transScale == 0f
    }.getOrDefault(false)
}

/**
 * Atmospheric static radial-gradient mesh background behind every screen.
 * Blurs the static blob layer on API 31+ (Android 12+) and falls back to soft
 * multi-stop radial gradients on API 24-30 so scrolling list rows never pay blur cost.
 */
@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val baseColor = MaterialTheme.colorScheme.background
    val reduceTransparency = rememberReduceTransparencyEnabled()
    val useHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reduceTransparency

    val primaryBlob = ledgerColors.glassBlobPrimary
    val secondaryBlob = ledgerColors.glassBlobSecondary
    val tertiaryBlob = ledgerColors.glassBlobTertiary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor),
    ) {
        val blobModifier = if (useHardwareBlur) {
            Modifier
                .fillMaxSize()
                .blur(56.dp)
        } else {
            Modifier.fillMaxSize()
        }

        Canvas(modifier = blobModifier) {
            val maxDim = maxOf(size.width, size.height)
            if (maxDim <= 0f) return@Canvas

            // Top-left cobalt ambient orb
            val pCenter = Offset(size.width * 0.14f, size.height * 0.12f)
            val pRadius = maxDim * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to primaryBlob,
                        0.52f to primaryBlob.copy(alpha = primaryBlob.alpha * 0.36f),
                        1.0f to Color.Transparent,
                    ),
                    center = pCenter,
                    radius = pRadius,
                ),
                radius = pRadius,
                center = pCenter,
            )

            // Mid-right sky ambient orb
            val sCenter = Offset(size.width * 0.90f, size.height * 0.42f)
            val sRadius = maxDim * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to secondaryBlob,
                        0.50f to secondaryBlob.copy(alpha = secondaryBlob.alpha * 0.35f),
                        1.0f to Color.Transparent,
                    ),
                    center = sCenter,
                    radius = sRadius,
                ),
                radius = sRadius,
                center = sCenter,
            )

            // Lower-left subtle teal (light) / warm coral (dark) accent orb
            val tCenter = Offset(size.width * 0.22f, size.height * 0.86f)
            val tRadius = maxDim * 0.48f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to tertiaryBlob,
                        0.54f to tertiaryBlob.copy(alpha = tertiaryBlob.alpha * 0.30f),
                        1.0f to Color.Transparent,
                    ),
                    center = tCenter,
                    radius = tRadius,
                ),
                radius = tRadius,
                center = tCenter,
            )
        }

        content()
    }
}

/**
 * Reusable frosted-glass surface inspired by iOS "Liquid Glass" materials.
 * Uses a translucent fill, 1dp vertical gradient bevel rim, inner top ~20% specular
 * highlight, soft low-opacity ambient shadow, and subtle spring press animation.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tint: Color? = null,
    borderTopColor: Color? = null,
    borderBottomColor: Color? = null,
    shadowElevation: Dp = 6.dp,
    strong: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val reduceTransparency = rememberReduceTransparencyEnabled()
    val isHighOpacity = strong || reduceTransparency

    val baseFill = remember(ledgerColors, isHighOpacity, tint) {
        val neutral = if (isHighOpacity) ledgerColors.glassFillStrong else ledgerColors.glassFill
        if (tint != null && tint != Color.Transparent) {
            val tintedAlpha = if (isHighOpacity) {
                (if (ledgerColors.isDark) 0.34f else 0.72f)
            } else {
                (if (ledgerColors.isDark) 0.24f else 0.56f)
            }
            tint.copy(alpha = tintedAlpha).compositeOver(neutral)
        } else {
            neutral
        }
    }

    val topEdge = borderTopColor ?: ledgerColors.glassBorderTop
    val bottomEdge = borderBottomColor ?: ledgerColors.glassBorderBottom
    val midEdge = remember(topEdge, bottomEdge) {
        Color(
            red = (topEdge.red + bottomEdge.red) * 0.5f,
            green = (topEdge.green + bottomEdge.green) * 0.5f,
            blue = (topEdge.blue + bottomEdge.blue) * 0.5f,
            alpha = (topEdge.alpha * 0.55f + bottomEdge.alpha * 0.45f),
        )
    }

    val bevelBorder = remember(topEdge, midEdge, bottomEdge) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to topEdge,
                    0.40f to midEdge,
                    1.0f to bottomEdge,
                ),
            ),
        )
    }

    val highlightColor = ledgerColors.glassHighlightTop
    val innerSheenModifier = Modifier.drawWithCache {
        val topBandHeight = (size.height * 0.22f).coerceAtLeast(1f)
        val topSheenBrush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to highlightColor,
                1.0f to Color.Transparent,
            ),
            startY = 0f,
            endY = topBandHeight,
        )
        val topHairlineBrush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.0f to Color.Transparent,
                0.18f to highlightColor,
                0.82f to highlightColor,
                1.0f to Color.Transparent,
            ),
        )
        onDrawBehind {
            drawRect(brush = topSheenBrush, size = Size(size.width, topBandHeight))
            drawLine(
                brush = topHairlineBrush,
                start = Offset(0f, 1.dp.toPx()),
                end = Offset(size.width, 1.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed) 0.97f else 1f,
            animationSpec = spring(
                dampingRatio = 0.68f,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "glassPressScale",
        )
        val animatedElevation by animateDpAsState(
            targetValue = if (isPressed) 2.dp else shadowElevation,
            animationSpec = tween(durationMillis = 120),
            label = "glassPressElevation",
        )

        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = animatedElevation,
                    shape = shape,
                    ambientColor = ledgerColors.glassShadow,
                    spotColor = ledgerColors.glassShadow,
                ),
            shape = shape,
            color = baseFill,
            border = bevelBorder,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = innerSheenModifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = ledgerColors.glassShadow,
                spotColor = ledgerColors.glassShadow,
            ),
            shape = shape,
            color = baseFill,
            border = bevelBorder,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = innerSheenModifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Higher-opacity frosted glass container designed for modals, dialogs, and sheets
 * so long-form numbers and inputs maintain crisp contrast in both light and dark modes.
 */
@Composable
fun GlassDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    shadowElevation: Dp = 18.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = shape,
        shadowElevation = shadowElevation,
        strong = true,
        contentPadding = contentPadding,
        content = content,
    )
}

@Preview(name = "GlassSurface Light", showBackground = true, widthDp = 360, heightDp = 280)
@Composable
private fun GlassSurfaceLightPreview() {
    InkLedgerTheme(darkTheme = false) {
        AmbientGlassBackground {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(
                        text = "COLLECTIBLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "₱42,500.00",
                        style = MonoFigureLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSurface(
                        shape = CircleShape,
                        tint = LocalLedgerColors.current.activeBg,
                        borderTopColor = LocalLedgerColors.current.activeInk.copy(alpha = 0.55f),
                        shadowElevation = 3.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalLedgerColors.current.activeInk,
                        )
                    }
                    GlassSurface(
                        shape = CircleShape,
                        tint = LocalLedgerColors.current.sealedBg,
                        borderTopColor = LocalLedgerColors.current.sealedInk.copy(alpha = 0.55f),
                        shadowElevation = 3.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Sealed",
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalLedgerColors.current.sealedInk,
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "GlassSurface Dark", showBackground = true, widthDp = 360, heightDp = 280)
@Composable
private fun GlassSurfaceDarkPreview() {
    InkLedgerTheme(darkTheme = true) {
        AmbientGlassBackground {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp),
                ) {
                    Text(
                        text = "COLLECTIBLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "₱42,500.00",
                        style = MonoFigureLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSurface(
                        shape = CircleShape,
                        tint = LocalLedgerColors.current.activeBg,
                        borderTopColor = LocalLedgerColors.current.activeInk.copy(alpha = 0.55f),
                        shadowElevation = 3.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalLedgerColors.current.activeInk,
                        )
                    }
                    GlassSurface(
                        shape = CircleShape,
                        tint = LocalLedgerColors.current.sealedBg,
                        borderTopColor = LocalLedgerColors.current.sealedInk.copy(alpha = 0.55f),
                        shadowElevation = 3.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Sealed",
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalLedgerColors.current.sealedInk,
                        )
                    }
                }
            }
        }
    }
}
