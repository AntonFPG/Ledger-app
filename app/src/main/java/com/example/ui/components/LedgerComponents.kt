package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.FundingSource
import com.example.data.VerdictType
import com.example.domain.CurrencyFormatter
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoFigureMedium
import com.example.ui.theme.MonoFigureSmall
import com.example.ui.viewmodel.CelebrationTrigger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

enum class StampTone {
    NEUTRAL,
    ACTIVE,
    OVERDUE,
    PENDING,
    SEALED,
}

@Composable
fun fundingSourceColor(source: FundingSource): Color {
    val colors = LocalLedgerColors.current
    return when (source) {
        FundingSource.SHOPEE_SPAYLATER -> colors.sourceShopee
        FundingSource.BILLEASE -> colors.sourceBillEase
        FundingSource.SHOPEE_SLOAN -> colors.sourceSLoan
        FundingSource.MY_WALLET -> colors.sourceMyWallet
        FundingSource.MY_SAVINGS -> colors.sourceMySavings
        FundingSource.OTHERS -> colors.sourceOthers
    }
}

@Composable
fun FundingSourceTag(
    source: FundingSource,
    label: String,
    modifier: Modifier = Modifier,
) {
    val tint = fundingSourceColor(source)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SledgerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalLedgerColors.current.hairline,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val bevelBorder = remember(borderColor, ledgerColors) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to if (borderColor == ledgerColors.hairline) ledgerColors.rimHighlight else borderColor.copy(alpha = 0.72f),
                    0.35f to borderColor,
                    1.0f to if (borderColor == ledgerColors.hairline) ledgerColors.rimShadow else borderColor.copy(alpha = 0.35f),
                ),
            ),
        )
    }
    val matteSheen = remember(ledgerColors) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to ledgerColors.surfaceTopSheen,
                0.42f to Color.Transparent,
                1.0f to ledgerColors.surfaceBottomShade,
            ),
        )
    }

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed) 0.980f else 1f,
            animationSpec = spring(
                dampingRatio = 0.65f,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "sledgerCardPressScale",
        )
        val pressElevation by animateDpAsState(
            targetValue = if (isPressed) 1.dp else 5.dp,
            animationSpec = tween(durationMillis = 120),
            label = "sledgerCardElevation",
        )
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = pressElevation,
                    shape = shape,
                    ambientColor = ledgerColors.cardShadow,
                    spotColor = ledgerColors.cardShadow,
                ),
            shape = shape,
            color = containerColor,
            border = bevelBorder,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .background(matteSheen)
                    .padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 4.dp,
                    shape = shape,
                    ambientColor = ledgerColors.cardShadow,
                    spotColor = ledgerColors.cardShadow,
                ),
            shape = shape,
            color = containerColor,
            border = bevelBorder,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .background(matteSheen)
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

@Composable
fun SledgerScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = actions,
        )
    }
}

@Composable
fun SledgerTonalIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    tint: Color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    containerColor: Color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
) {
    val ledgerColors = LocalLedgerColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedBg by animateColorAsState(containerColor, tween(180), label = "tonalBtnBg")
    val animatedTint by animateColorAsState(tint, tween(180), label = "tonalBtnTint")
    val targetBorder = if (active) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.44f)
    } else {
        ledgerColors.hairline
    }
    val animatedBorder by animateColorAsState(targetBorder, tween(180), label = "tonalBtnBorder")
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "tonalBtnScale",
    )
    val pressElevation by animateDpAsState(
        targetValue = if (isPressed) 0.5.dp else 3.dp,
        animationSpec = tween(durationMillis = 100),
        label = "tonalBtnElevation",
    )
    val buttonShape = RoundedCornerShape(13.dp)
    val bevelBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.60f) else ledgerColors.rimHighlight,
            0.45f to animatedBorder,
            1.0f to ledgerColors.rimShadow,
        ),
    )
    val topSheen = Brush.verticalGradient(
        listOf(ledgerColors.surfaceTopSheen, Color.Transparent, ledgerColors.surfaceBottomShade),
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = pressElevation,
                    shape = buttonShape,
                    ambientColor = ledgerColors.cardShadow,
                    spotColor = ledgerColors.cardShadow,
                )
                .clip(buttonShape)
                .background(animatedBg)
                .background(topSheen)
                .border(1.dp, bevelBrush, buttonShape)
                .indication(interactionSource, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animatedTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun SledgerSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun SledgerFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        animationSpec = tween(180),
        label = "pillBg_$label",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.55f) else LocalLedgerColors.current.hairline,
        animationSpec = tween(180),
        label = "pillBorder_$label",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "pillText_$label",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = 0.6f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pillScale_$label",
    )

    val ledgerColors = LocalLedgerColors.current
    val pillElevation by animateDpAsState(
        targetValue = if (isPressed) 0.dp else if (selected) 3.dp else 2.dp,
        animationSpec = tween(100),
        label = "pillElevation_$label",
    )
    val pillBorderBrush = Brush.verticalGradient(
        listOf(
            if (selected) accentColor.copy(alpha = 0.65f) else ledgerColors.rimHighlight,
            borderColor,
            ledgerColors.rimShadow,
        ),
    )

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.shadow(
                elevation = pillElevation,
                shape = CircleShape,
                ambientColor = ledgerColors.cardShadow,
                spotColor = ledgerColors.cardShadow,
            ),
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(1.dp, pillBorderBrush),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = textColor,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun SledgerEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null,
) {
    SledgerCard(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 36.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier),
                ) {
                    if (actionIcon != null) {
                        Icon(actionIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun LedgerHairlineCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalLedgerColors.current.hairline,
    content: @Composable ColumnScope.() -> Unit,
) {
    SledgerCard(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        containerColor = containerColor,
        borderColor = borderColor,
        contentPadding = PaddingValues(0.dp),
        content = content,
    )
}

@Composable
fun LedgerStatusStamp(
    label: String,
    tone: StampTone,
    modifier: Modifier = Modifier,
    showDot: Boolean = true,
) {
    val ledgerColors = LocalLedgerColors.current
    val (targetText, targetBg) = when (tone) {
        StampTone.OVERDUE -> ledgerColors.overdueInk to ledgerColors.overdueBg
        StampTone.PENDING -> ledgerColors.pendingInk to ledgerColors.pendingBg
        StampTone.SEALED -> ledgerColors.sealedInk to ledgerColors.sealedBg
        StampTone.ACTIVE -> ledgerColors.activeInk to ledgerColors.activeBg
        StampTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor by animateColorAsState(targetText, tween(220), label = "stampText")
    val bgColor by animateColorAsState(targetBg, tween(220), label = "stampBg")

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(textColor),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
            )
        }
    }
}

@Composable
fun PulsingStatusDot(
    color: Color,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val ringScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseRingScale",
    )
    val ringAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseRingAlpha",
    )

    Box(
        modifier = modifier.size(size * 2),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .scale(ringScale)
                .clip(CircleShape)
                .background(color.copy(alpha = ringAlpha)),
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
fun AnimatedProgressTrack(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 5.dp,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "animatedProgressFill",
    )
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(260),
        label = "animatedProgressColor",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress)
                .height(height)
                .clip(CircleShape)
                .background(animatedColor),
        )
    }
}

@Composable
fun DualLayerProgressTrack(
    currentProgress: Float,
    projectedProgress: Float,
    currentColor: Color,
    previewColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 7.dp,
) {
    val animatedCurrent by animateFloatAsState(
        targetValue = currentProgress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dualTrackCurrent",
    )
    val animatedProjected by animateFloatAsState(
        targetValue = projectedProgress.coerceIn(animatedCurrent, 1f),
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dualTrackProjected",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (animatedProjected > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProjected)
                    .height(height)
                    .clip(CircleShape)
                    .background(previewColor.copy(alpha = 0.48f)),
            )
        }
        if (animatedCurrent > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedCurrent)
                    .height(height)
                    .clip(CircleShape)
                    .background(currentColor),
            )
        }
    }
}

@Composable
fun StaggeredReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val staggerMs = (index.coerceIn(0, 6) * 32).toLong()
        if (staggerMs > 0L) delay(staggerMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    Box(
        modifier = modifier.graphicsLayer {
            val t = progress.value.coerceIn(0f, 1f)
            alpha = 0.15f + (0.85f * t)
            translationY = (1f - t) * 14.dp.toPx()
        },
    ) {
        content()
    }
}

@Composable
fun PaymentCelebrationBurst(
    trigger: CelebrationTrigger?,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    val progress = remember { Animatable(0f) }
    val activeTrigger = remember(trigger?.id) { trigger }

    LaunchedEffect(trigger?.id) {
        if (trigger != null) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            )
            onFinished()
        }
    }

    if (activeTrigger != null && progress.value in 0.001f..0.999f) {
        val t = progress.value
        val isFull = activeTrigger.isFullLoanComplete
        val emerald = ledgerColors.sealedInk
        val cobalt = ledgerColors.activeInk
        val gold = ledgerColors.pendingInk

        Canvas(modifier = modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.42f)
            val maxRadius = size.minDimension * (if (isFull) 0.72f else 0.58f)

            // Outer expanding halo ring
            val ringAlpha = ((1f - t) * 0.55f).coerceIn(0f, 1f)
            drawCircle(
                color = emerald.copy(alpha = ringAlpha),
                radius = maxRadius * (0.22f + 0.78f * t),
                center = center,
                style = Stroke(width = (3.5.dp.toPx() * (1f - t * 0.65f)).coerceAtLeast(1f)),
            )

            // Secondary ring on full loan completion
            if (isFull && t > 0.12f) {
                val t2 = ((t - 0.12f) / 0.88f).coerceIn(0f, 1f)
                drawCircle(
                    color = gold.copy(alpha = ((1f - t2) * 0.45f).coerceIn(0f, 1f)),
                    radius = maxRadius * (0.14f + 0.68f * t2),
                    center = center,
                    style = Stroke(width = (2.5.dp.toPx() * (1f - t2 * 0.5f)).coerceAtLeast(1f)),
                )
            }

            // Radial spark particles
            val particleCount = if (isFull) 16 else 12
            val particleAlpha = ((1f - t) * 1.15f).coerceIn(0f, 1f)
            val travelEase = 1f - (1f - t) * (1f - t)
            for (i in 0 until particleCount) {
                val angle = (2.0 * PI * i / particleCount) - (PI / 2.0)
                val radialMultiplier = if (i % 2 == 0) 1.0f else 0.72f
                val dist = maxRadius * radialMultiplier * (0.18f + 0.82f * travelEase)
                val px = center.x + (cos(angle) * dist).toFloat()
                val py = center.y + (sin(angle) * dist).toFloat()
                val dotRadius = (if (i % 2 == 0) 4.2.dp else 3.0.dp).toPx() * (1f - t * 0.45f)
                val particleColor = when {
                    isFull && i % 3 == 1 -> gold
                    isFull && i % 3 == 2 -> cobalt
                    !isFull && i % 2 == 1 -> cobalt
                    else -> emerald
                }
                drawCircle(
                    color = particleColor.copy(alpha = particleAlpha),
                    radius = dotRadius.coerceAtLeast(1.2f),
                    center = Offset(px, py),
                )
            }
        }
    }
}

@Composable
fun AnimatedPhpAmount(
    amountCents: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animatedFloat by animateFloatAsState(
        targetValue = amountCents.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "animatedPhpAmount",
    )
    val displayedCents = if (kotlin.math.abs(animatedFloat - amountCents.toFloat()) < 1f) {
        amountCents
    } else {
        animatedFloat.roundToLong()
    }
    Text(
        text = CurrencyFormatter.formatPhp(displayedCents),
        style = style,
        color = color,
        modifier = modifier,
    )
}

fun formatTimestampShort(millis: Long?): String {
    if (millis == null || millis <= 0L) return "—"
    val fmt = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
    return fmt.format(Date(millis))
}

@Composable
fun MasterPasscodeSetupDialog(
    title: String,
    subtitle: String,
    isBusy: Boolean,
    errorMessage: String?,
    onDismiss: (() -> Unit)? = null,
    onPasscodeConfirmed: (String) -> Unit,
) {
    var step by remember { mutableStateOf(1) }
    var firstEntry by remember { mutableStateOf("") }
    var currentInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isBusy && onDismiss != null) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy && onDismiss != null,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalLedgerColors.current.hairline),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (step == 1) title else "Confirm Passcode",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (step == 1) subtitle else "Re-enter your 6-digit PIN to confirm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(22.dp))

                PasscodeDotRow(
                    enteredCount = currentInput.length,
                    errorTrigger = localError ?: errorMessage,
                )

                val shownError = localError ?: errorMessage
                if (!shownError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = shownError,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalLedgerColors.current.overdueInk,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Saving passcode…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    NumericPasscodeKeypad(
                        onDigit = { d ->
                            localError = null
                            if (currentInput.length < 6) {
                                val next = currentInput + d
                                currentInput = next
                                if (next.length == 6) {
                                    if (step == 1) {
                                        firstEntry = next
                                        currentInput = ""
                                        step = 2
                                    } else {
                                        if (next == firstEntry) {
                                            onPasscodeConfirmed(next)
                                        } else {
                                            localError = "Passcodes did not match."
                                            firstEntry = ""
                                            currentInput = ""
                                            step = 1
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = {
                            if (currentInput.isNotEmpty()) {
                                currentInput = currentInput.dropLast(1)
                            }
                        },
                    )
                }

                if (onDismiss != null && !isBusy) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("passcode_setup_cancel_button"),
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

@Composable
fun VerdictSignOffModal(
    borrowerName: String,
    verdictType: VerdictType,
    finalSettlementCents: Long,
    verdictNote: String,
    isBusy: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitPasscode: (String) -> Unit,
) {
    var passcode by remember { mutableStateOf("") }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            passcode = ""
        }
    }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalLedgerColors.current.hairline),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = LocalLedgerColors.current.sealedInk,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Seal Loan Verdict",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = LocalLedgerColors.current.hairline)
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Borrower", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(borrowerName, style = MaterialTheme.typography.titleSmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Verdict", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(verdictType.displayLabel, style = MaterialTheme.typography.titleSmall, color = LocalLedgerColors.current.sealedInk)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Settlement", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = CurrencyFormatter.formatPhp(finalSettlementCents),
                            style = MonoFigureSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (verdictNote.isNotBlank()) {
                        Text(
                            text = verdictNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = LocalLedgerColors.current.hairline)
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Enter your 6-digit PIN to seal and lock this loan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(16.dp))
                PasscodeDotRow(
                    enteredCount = passcode.length,
                    errorTrigger = errorMessage,
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalLedgerColors.current.overdueInk,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    NumericPasscodeKeypad(
                        onDigit = { digit ->
                            if (passcode.length < 6) {
                                val next = passcode + digit
                                passcode = next
                                if (next.length == 6) {
                                    onSubmitPasscode(next)
                                }
                            }
                        },
                        onBackspace = {
                            if (passcode.isNotEmpty()) {
                                passcode = passcode.dropLast(1)
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("verdict_modal_cancel_button"),
                ) {
                    Text("Keep Pending")
                }
            }
        }
    }
}

@Composable
fun PasscodeDotRow(
    enteredCount: Int,
    errorTrigger: String?,
) {
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger) {
        if (!errorTrigger.isNullOrBlank()) {
            repeat(3) {
                shakeOffset.animateTo(12f, animationSpec = tween(45))
                shakeOffset.animateTo(-12f, animationSpec = tween(45))
            }
            shakeOffset.animateTo(0f, animationSpec = tween(45))
        }
    }

    Row(
        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(6) { index ->
            val filled = index < enteredCount
            val dotScale by animateFloatAsState(
                targetValue = if (filled) 1.15f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "passcodeDotScale_$index",
            )
            val fillColor by animateColorAsState(
                targetValue = if (filled) MaterialTheme.colorScheme.primary else Color.Transparent,
                animationSpec = tween(140),
                label = "passcodeDotColor_$index",
            )
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(
                        width = 1.5.dp,
                        color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = CircleShape,
                    )
            )
        }
    }
}

@Composable
fun NumericPasscodeKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    var lastPressedKey by remember { mutableStateOf<String?>(null) }
    var lastPressedNanos by remember { mutableStateOf(0L) }

    val handleKeyPress: (String, () -> Unit) -> Unit = { key, action ->
        if (enabled) {
            val nowNanos = System.nanoTime()
            val elapsedMs = (nowNanos - lastPressedNanos) / 1_000_000L
            val isDuplicateBounce = (key == lastPressedKey && elapsedMs in 0L..260L)
            if (!isDuplicateBounce) {
                lastPressedKey = key
                lastPressedNanos = nowNanos
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                action()
            }
        }
    }

    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "DEL"),
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { key ->
                    when (key) {
                        "" -> Spacer(modifier = Modifier.size(64.dp))
                        "DEL" -> {
                            Surface(
                                onClick = { handleKeyPress("DEL", onBackspace) },
                                enabled = enabled,
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag("keypad_backspace"),
                                shape = CircleShape,
                                color = Color.Transparent,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = stringResource(R.string.cd_delete_digit),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                        else -> {
                            Surface(
                                onClick = { handleKeyPress(key) { onDigit(key) } },
                                enabled = enabled,
                                modifier = Modifier
                                    .size(64.dp)
                                    .testTag("keypad_digit_$key"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MonoFigureMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
