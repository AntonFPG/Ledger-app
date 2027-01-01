package com.example.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ActiveInkDark
import com.example.ui.theme.InkLedgerTheme
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureLarge
import com.example.ui.theme.PrimaryAccentCobalt
import com.example.ui.theme.PrimaryAccentDark
import com.example.ui.theme.SealedInkDark
import kotlin.math.abs

/**
 * Checks Android's system "Remove animations" setting (`ANIMATOR_DURATION_SCALE`).
 * When set to 0f, motion helpers snap instantly or skip infinite loops.
 */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) { isAnimatorScaleEnabled(context) }
}

private fun isAnimatorScaleEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) != 0f
    }.getOrDefault(true)
}

/**
 * Sharp, flat two-stop linear gradient brush for accents (progress bars, primary buttons, tabs).
 * Never uses blur, glow, or specular highlights.
 */
fun flatAccentGradient(start: Color, end: Color): Brush = Brush.horizontalGradient(
    colors = listOf(start, end),
)

/**
 * Deterministic accent color from Sledger's existing dark palette so every borrower
 * carries a consistent, vibrant identity color across lists and details.
 */
@Composable
fun borrowerAccentColor(key: String): Color {
    val c = LocalLedgerColors.current
    val palette = remember(c) {
        listOf(
            PrimaryAccentDark,
            c.activeInk,
            c.sealedInk,
            c.sourceShopee,
            c.sourceSLoan,
            c.sourceMyWallet,
            c.sourceSoftSageSafe(),
            c.sourceBillEase,
        )
    }
    return palette[abs(key.hashCode()) % palette.size]
}

private fun com.example.ui.theme.LedgerSemanticColors.sourceSoftSageSafe(): Color = sourceMySavings

/**
 * Maps loan repayment progress fraction [0..1] to a crisp accent pair that shifts
 * Pending (Amber) -> Active (Sky) -> Sealed (Emerald).
 */
@Composable
fun progressAccentPair(progress: Float): Pair<Color, Color> {
    val c = LocalLedgerColors.current
    val clamped = progress.coerceIn(0f, 1f)
    return when {
        clamped >= 0.99f -> c.sealedInk to Color(0xFF10B981)
        clamped >= 0.50f -> c.activeInk to c.sealedInk
        clamped >= 0.20f -> PrimaryAccentCobalt to c.activeInk
        else -> c.pendingInk to Color(0xFFF59E0B)
    }
}

/**
 * Clean flat dark dialog/sheet container with subtle hairline border and a crisp
 * spring slide-up + fade-in entrance (instant when animations are disabled).
 */
@Composable
fun FlatDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    borderColor: Color = LocalLedgerColors.current.hairline,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val entrance = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    LaunchedEffect(animationsEnabled) {
        if (animationsEnabled) {
            entrance.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        } else {
            entrance.snapTo(1f)
        }
    }

    Surface(
        modifier = modifier.graphicsLayer {
            val t = entrance.value.coerceIn(0f, 1f)
            alpha = t
            translationY = (1f - t) * 28.dp.toPx()
            scaleX = 0.96f + 0.04f * t
            scaleY = 0.96f + 0.04f * t
        },
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Gentle infinite floating icon (3.5px vertical bob) for empty states.
 * Automatically stays still when system animations are disabled.
 */
@Composable
fun FloatingEmptyIcon(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val bobOffset = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "emptyBob")
        val offset by transition.animateFloat(
            initialValue = -3.5f,
            targetValue = 3.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "emptyBobY",
        )
        offset
    } else {
        0f
    }

    Box(
        modifier = modifier
            .size(56.dp)
            .graphicsLayer { translationY = bobOffset }
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(28.dp),
        )
    }
}

/**
 * Sharp, flat two-stop gradient arc progress indicator for portfolio repayment ratio.
 * Color shifts smoothly Pending -> Active -> Sealed as it fills.
 */
@Composable
fun AnimatedArcProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    strokeWidth: Dp = 7.dp,
    centerLabel: String? = null,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val clamped = progress.coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (animationsEnabled) {
            tween(durationMillis = 780, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 0)
        },
        label = "arcProgressSweep",
    )
    val (startTarget, endTarget) = progressAccentPair(clamped)
    val startColor by animateColorAsState(startTarget, tween(280), label = "arcStartColor")
    val endColor by animateColorAsState(endTarget, tween(280), label = "arcEndColor")
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val textColor = MaterialTheme.colorScheme.onBackground

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (animatedSweep > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to startColor,
                        0.5f to endColor,
                        1.0f to startColor,
                    ),
                    startAngle = -90f,
                    sweepAngle = animatedSweep * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        if (centerLabel != null) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
            )
        }
    }
}

/**
 * Draw-on animated checkmark badge for Sealed / Payment Success confirmations.
 * Completes in ~650ms using only Canvas path measurement + scale spring.
 */
@Composable
fun AnimatedCheckmarkBadge(
    color: Color = SealedInkDark,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val drawProgress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val popScale = remember { Animatable(if (animationsEnabled) 0.72f else 1f) }

    LaunchedEffect(Unit) {
        if (animationsEnabled) {
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }
    LaunchedEffect(Unit) {
        if (animationsEnabled) {
            drawProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = LinearEasing),
            )
        }
    }

    val pathMeasure = remember { PathMeasure() }
    val checkPath = remember { Path() }
    val partialPath = remember { Path() }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            }
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.54f)) {
            checkPath.reset()
            checkPath.moveTo(this.size.width * 0.14f, this.size.height * 0.52f)
            checkPath.lineTo(this.size.width * 0.40f, this.size.height * 0.78f)
            checkPath.lineTo(this.size.width * 0.88f, this.size.height * 0.24f)

            pathMeasure.setPath(checkPath, false)
            partialPath.reset()
            pathMeasure.getSegment(0f, pathMeasure.length * drawProgress.value, partialPath, true)
            drawPath(
                path = partialPath,
                color = color,
                style = Stroke(
                    width = 3.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * Custom animated toggle switch with smooth track color cross-fade and sliding thumb.
 * Enforces a 48dp minimum interactive touch target.
 */
@Composable
fun SledgerAnimatedSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(if (animationsEnabled) 200 else 0),
        label = "switchTrackColor",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = if (animationsEnabled) {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "switchThumbOffset",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(if (animationsEnabled) 180 else 0),
        label = "switchThumbColor",
    )

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 48.dp)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(46.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

@Preview(name = "Flat Dark Components", showBackground = true, backgroundColor = 0xFF0B0D11, widthDp = 360, heightDp = 340)
@Composable
private fun FlatDarkComponentsPreview() {
    InkLedgerTheme(darkTheme = true) {
        Column(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SledgerCard(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "COLLECTIBLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "₱42,500.00",
                            style = MonoFigureLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    AnimatedArcProgress(progress = 0.68f, centerLabel = "68%")
                }
                Spacer(modifier = Modifier.height(12.dp))
                AnimatedProgressTrack(progress = 0.68f, color = ActiveInkDark, height = 6.dp)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingEmptyIcon(icon = Icons.Rounded.AccountBalanceWallet)
                AnimatedCheckmarkBadge(color = SealedInkDark)
                SledgerAnimatedSwitch(checked = true, onCheckedChange = {})
                SledgerAnimatedSwitch(checked = false, onCheckedChange = {})
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerStatusStamp(label = "Active", tone = StampTone.ACTIVE)
                LedgerStatusStamp(label = "Overdue", tone = StampTone.OVERDUE)
                LedgerStatusStamp(label = "Pending", tone = StampTone.PENDING)
                LedgerStatusStamp(label = "Sealed", tone = StampTone.SEALED)
            }

            // Sharp two-stop gradient button preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(flatAccentGradient(PrimaryAccentCobalt, ActiveInkDark)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "New Loan",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}
