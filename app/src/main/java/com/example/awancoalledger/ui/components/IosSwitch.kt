package com.example.awancoalledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.awancoalledger.ui.components.backdrop.backdrops.layerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.rememberBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.example.awancoalledger.ui.components.backdrop.drawBackdrop
import com.example.awancoalledger.ui.components.backdrop.effects.blur
import com.example.awancoalledger.ui.components.backdrop.effects.lens
import com.example.awancoalledger.ui.components.backdrop.highlight.Highlight
import com.example.awancoalledger.ui.components.backdrop.shadow.InnerShadow
import com.example.awancoalledger.ui.components.backdrop.shadow.Shadow

@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") colors: SwitchColors? = null,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    val glassOk = isGlassSupported() && LocalLiquidGlassEnabled.current

    val accent = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val trackOff = if (dark) Color(0xFF787880).copy(alpha = 0.36f) else Color(0xFF787878).copy(alpha = 0.2f)
    val dragWidthPx = with(density) { (TrackWidth - ThumbWidth - ThumbPadding * 2).toPx() }

    var didDrag by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    val anim = remember(scope, dragWidthPx, rtl) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = if (checked) 1f else 0f,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.5f,
            consumeDown = true,
            onDragStarted = {
                didDrag = false
                dragFraction = requestedValue
            },
            onDrag = { _, dragAmount ->
                didDrag = true
                val step = (if (rtl) -dragAmount.x else dragAmount.x) / dragWidthPx
                dragFraction = (dragFraction + step).coerceIn(0f, 1f)
                updateValue(dragFraction)
            },
            onDragStopped = {
                if (didDrag) {
                    val target = dragFraction >= 0.5f
                    updateValue(if (target) 1f else 0f)
                    if (target != currentChecked) currentOnChange?.invoke(target)
                } else {
                    animateToValue(if (currentChecked) 0f else 1f)
                    currentOnChange?.invoke(!currentChecked)
                }
                didDrag = false
            },
            onDragCancelled = {
                didDrag = false
                updateValue(if (currentChecked) 1f else 0f)
            },
        )
    }

    val haptics = LocalHapticFeedback.current
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked, anim) {
        val target = if (checked) 1f else 0f
        if (settled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (anim.requestedValue != target) anim.animateToValue(target)
        settled = true
    }

    val trackBackdrop = rememberLayerBackdrop()
    val capsule = remember { RoundedCornerShape(percent = 50) }
    val glass = glassOk && anim.isActive

    Box(
        modifier = modifier
            .let { if (enabled) it else it }
            .then(
                if (onCheckedChange != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .semantics {
                            role = Role.Switch
                            toggleableState = ToggleableState(checked)
                            if (enabled) onClick {
                                currentOnChange?.invoke(!currentChecked)
                                true
                            }
                        }
                        .then(if (enabled) anim.modifier else Modifier)
                } else {
                    Modifier
                },
            )
            .size(TrackWidth, TrackHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .then(if (glass) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .clip(CircleShape)
                .drawBehind {
                    val c = lerp(trackOff, accent, anim.value.coerceIn(0f, 1f))
                    drawRect(if (enabled) c else c.copy(alpha = c.alpha * 0.45f))
                }
                .size(TrackWidth, TrackHeight),
        )

        if (glass) {
            val thumbBackdrop = rememberBackdrop(trackBackdrop) { drawTrack ->
                val p = anim.pressProgress
                scale(lerp(2f / 3f, 0.75f, p), lerp(0f, 0.75f, p)) {
                    drawTrack()
                }
            }
            Box(
                Modifier
                    .then(
                        Modifier.drawBackdrop(
                            backdrop = thumbBackdrop,
                            shape = { capsule },
                            effects = {
                                val p = anim.pressProgress
                                blur(8f.dp.toPx() * (1f - p))
                                lens(
                                    5f.dp.toPx() * p,
                                    10f.dp.toPx() * p,
                                    chromaticAberration = true,
                                )
                            },
                            highlight = {
                                val p = anim.pressProgress
                                Highlight.Ambient.copy(
                                    width = Highlight.Ambient.width / 1.5f,
                                    blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                    alpha = p,
                                )
                            },
                            shadow = {
                                Shadow(
                                    radius = 4f.dp,
                                    color = Color.Black.copy(alpha = 0.05f),
                                )
                            },
                            innerShadow = {
                                val p = anim.pressProgress
                                InnerShadow(
                                    radius = 4f.dp * p,
                                    alpha = p,
                                )
                            },
                            layerBlock = {
                                switchThumbX(anim.value, dragWidthPx, rtl)
                                dampedThumbScale(anim, 50f)
                            },
                            onDrawSurface = {
                                drawRect(Color.White.copy(alpha = (1f - anim.pressProgress).coerceIn(0f, 1f)))
                            },
                        )
                    )
                    .size(ThumbWidth, ThumbHeight),
            )
        } else {
            RestingThumb(
                Modifier
                    .graphicsLayer {
                        switchThumbX(anim.value, dragWidthPx, rtl)
                        dampedThumbScale(anim, 50f)
                    }
                    .size(ThumbWidth, ThumbHeight),
            )
        }
    }
}

@Composable
internal fun RestingThumb(modifier: Modifier = Modifier) {
    Box(modifier.shadow(2.dp, CircleShape).background(Color.White, CircleShape))
}

private fun GraphicsLayerScope.switchThumbX(fraction: Float, dragPx: Float, rtl: Boolean) {
    val padding = ThumbPadding.toPx()
    val f = fraction.coerceIn(0f, 1f)
    translationX =
        if (rtl) lerp(-padding, -(padding + dragPx), f)
        else lerp(padding, padding + dragPx, f)
}

private val TrackWidth = 64.dp
private val TrackHeight = 28.dp
private val ThumbWidth = 40.dp
private val ThumbHeight = 24.dp
private val ThumbPadding = 2.dp
