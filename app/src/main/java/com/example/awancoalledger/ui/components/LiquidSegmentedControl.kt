package com.example.awancoalledger.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.components.backdrop.backdrops.emptyBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.layerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.example.awancoalledger.ui.components.backdrop.drawBackdrop
import com.example.awancoalledger.ui.components.backdrop.effects.colorControls
import com.example.awancoalledger.ui.components.backdrop.effects.lens
import com.example.awancoalledger.ui.components.backdrop.highlight.Highlight
import com.example.awancoalledger.ui.components.backdrop.shadow.InnerShadow
import com.example.awancoalledger.ui.components.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun LiquidSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val count = options.size
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val currentSelected by rememberUpdatedState(safeSelected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val reduceAnimation = rememberReduceMotion()
    val glassOn = isGlassSupported() && LocalLiquidGlassEnabled.current
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val labelColor = glassContentColor()
    val dimColor = labelColor.copy(alpha = 0.55f)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val shape = remember { RoundedCornerShape(percent = 50) }
    val trackBackdrop = rememberLayerBackdrop()

    val position = remember { Animatable(safeSelected.toFloat()) }
    LaunchedEffect(safeSelected, reduceAnimation) {
        val target = safeSelected.toFloat()
        if (reduceAnimation) {
            position.snapTo(target)
        } else {
            position.animateTo(
                target,
                spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
    }

    val scope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(safeSelected) { dragIndex = -1 }

    val sources = remember(count) { List(count) { MutableInteractionSource() } }
    val pressedStates = sources.map { it.collectIsPressedAsState() }
    val anyPressed = pressedStates.any { it.value }
    val pressProgress = animateFloatAsState(
        targetValue = if ((anyPressed || isDragging) && !reduceAnimation) 1f else 0f,
        animationSpec = if (reduceAnimation) snap() else spring(0.7f, 500f),
        label = "segPillPress",
    )
    val energy = {
        max(pressProgress.value, (abs(position.velocity) / 6f).coerceIn(0f, 1f))
    }

    val trackBrush = Brush.verticalGradient(
        listOf(
            TRACK_FILL.copy(alpha = if (light) 0.20f else 0.34f),
            TRACK_FILL.copy(alpha = if (light) 0.09f else 0.18f),
        ),
    )
    val pillTint = Color.White
    val pillRestAlpha = if (light) 0.72f else 0.18f

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val slot = (maxWidth - SELECTOR_INSET * 2) / count
        val slotPx = with(density) { slot.toPx() }

        // 1) Track + labels recorded to trackBackdrop, with hole punched on screen pass.
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .then(
                    if (glassOn) {
                        Modifier.drawWithContent {
                            val r = liquidPillRect(
                                size = size,
                                slotPx = slotPx,
                                insetPx = SELECTOR_INSET.toPx(),
                                position = position.value,
                                velocity = position.velocity,
                                press = pressProgress.value,
                                isLtr = isLtr,
                            )
                            val hole = Path().apply {
                                addRoundRect(RoundRect(r, CornerRadius(r.height / 2f)))
                            }
                            clipPath(hole, ClipOp.Difference) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .then(if (glassOn) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .background(trackBrush)
                .then(
                    if (glassOn) {
                        Modifier.drawBehind {
                            val r = liquidPillRect(
                                size = size,
                                slotPx = slotPx,
                                insetPx = SELECTOR_INSET.toPx(),
                                position = position.value,
                                velocity = position.velocity,
                                press = pressProgress.value,
                                isLtr = isLtr,
                            )
                            val e = energy()
                            drawRoundRect(
                                color = pillTint.copy(alpha = pillRestAlpha * (1f - 0.85f * e)),
                                topLeft = r.topLeft,
                                size = r.size,
                                cornerRadius = CornerRadius(r.height / 2f),
                            )
                        }
                    } else {
                        Modifier.drawBehind {
                            val r = liquidPillRect(
                                size = size,
                                slotPx = slotPx,
                                insetPx = SELECTOR_INSET.toPx(),
                                position = position.value,
                                velocity = position.velocity,
                                press = pressProgress.value,
                                isLtr = isLtr,
                            )
                            drawRoundRect(
                                color = if (light) Color.White else FALLBACK_DARK_PILL,
                                topLeft = r.topLeft,
                                size = r.size,
                                cornerRadius = CornerRadius(r.height / 2f),
                            )
                        }
                    },
                )
                .padding(SELECTOR_INSET),
        ) {
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                options.forEachIndexed { index, label ->
                    val near = (1f - abs(position.value - index)).coerceIn(0f, 1f)
                    val trackColor = lerp(dimColor, labelColor, near)
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (near > 0.5f) FontWeight.Bold else FontWeight.SemiBold,
                            color = trackColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 2) Travelling glass pill lens
        val pillBase = Modifier
            .align(Alignment.CenterStart)
            .padding(start = SELECTOR_INSET)
            .graphicsLayer {
                translationX = (if (isLtr) 1f else -1f) * position.value * slotPx
            }

        val pill = if (glassOn) {
            pillBase.drawBackdrop(
                backdrop = trackBackdrop,
                shape = { shape },
                effects = {
                    val e = energy()
                    val g = max(e, REST_GLASS)
                    colorControls(saturation = 1f + 0.35f * g)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && e > 0.02f) {
                        lens(
                            refractionHeight = 12.dp.toPx() * e,
                            refractionAmount = 14.dp.toPx() * e,
                            depthEffect = true,
                            chromaticAberration = e > 0.5f,
                        )
                    }
                },
                highlight = { Highlight.Ambient.copy(alpha = 0.55f + 0.45f * energy()) },
                shadow = {
                    Shadow(
                        radius = 8.dp,
                        offset = DpOffset(0.dp, 2.dp),
                        color = Color.Black.copy(alpha = if (light) 0.12f else 0.30f),
                    )
                },
                innerShadow = {
                    InnerShadow(
                        radius = 4.dp,
                        offset = DpOffset(0.dp, 1.dp),
                        color = Color.Black.copy(alpha = if (light) 0.10f else 0.25f),
                        alpha = 0.6f,
                    )
                },
                layerBlock = {
                    val stretch = (abs(position.velocity) / 8f).coerceIn(0f, 1f)
                    val pop = 1f + 0.05f * pressProgress.value
                    scaleX = pop * (1f + 0.16f * stretch)
                    scaleY = pop * (1f - 0.07f * stretch)
                },
                onDrawSurface = {
                    val e = energy()
                    val w = 1.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.45f * e),
                        topLeft = Offset(w / 2f, w / 2f),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = CornerRadius(size.height / 2f),
                        style = Stroke(w),
                    )
                },
            )
        } else {
            pillBase
        }

        // 3) Track rim
        SegmentedRim(Modifier.matchParentSize(), shape, light, glassOn)

        Box(pill.size(slot, height - SELECTOR_INSET * 2))

        // 4) Invisible interactive + semantics overlay
        Row(
            Modifier
                .matchParentSize()
                .pointerInput(slotPx, isLtr, reduceAnimation, enabled) {
                    if (!enabled) return@pointerInput
                    val dir = if (isLtr) 1f else -1f
                    val maxIndex = (count - 1).toFloat()
                    val tracker = VelocityTracker()
                    var origin = 0f
                    var travelled = 0f
                    var lastIndex = 0

                    fun applyTarget() {
                        val target = rubberBand(origin + travelled, maxIndex)
                        val idx = target.roundToInt().coerceIn(0, count - 1)
                        if (idx != lastIndex) {
                            lastIndex = idx
                            dragIndex = idx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        scope.launch {
                            if (reduceAnimation) {
                                position.snapTo(target)
                            } else {
                                position.animateTo(
                                    target,
                                    spring(
                                        dampingRatio = 0.9f,
                                        stiffness = 1000f,
                                        visibilityThreshold = 0.001f,
                                    ),
                                )
                            }
                        }
                    }

                    fun settleTo(idx: Int) {
                        scope.launch {
                            if (reduceAnimation) {
                                position.snapTo(idx.toFloat())
                            } else {
                                position.animateTo(
                                    idx.toFloat(),
                                    spring(
                                        dampingRatio = 0.62f,
                                        stiffness = Spring.StiffnessMediumLow,
                                        visibilityThreshold = 0.001f,
                                    ),
                                )
                            }
                        }
                    }

                    detectPillDragGestures(
                        startAllowed = { true },
                        onDragStart = {
                            tracker.resetTracking()
                            origin = position.value
                            travelled = 0f
                            lastIndex = position.value.roundToInt().coerceIn(0, count - 1)
                            dragIndex = lastIndex
                            isDragging = true
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            travelled += dragAmount * dir / slotPx
                            applyTarget()
                        },
                        onDragEnd = {
                            val v = tracker.calculateVelocity().x * dir / slotPx
                            val idx = (position.value + v * 0.12f)
                                .roundToInt()
                                .coerceIn(0, count - 1)
                            isDragging = false
                            if (idx != currentSelected) {
                                dragIndex = idx
                                currentOnSelect(idx)
                            } else {
                                dragIndex = -1
                            }
                            settleTo(idx)
                        },
                        onDragCancel = {
                            isDragging = false
                            dragIndex = -1
                            settleTo(currentSelected)
                        },
                    )
                }
                .padding(SELECTOR_INSET)
                .graphicsLayer { alpha = 0f },
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == (if (dragIndex >= 0) dragIndex else safeSelected)
                val color by animateColorAsState(
                    targetValue = if (selected) labelColor else labelColor.copy(alpha = 0f),
                    animationSpec = if (reduceAnimation) snap() else tween(180),
                    label = "segLabelColor",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .selectable(
                            selected = selected,
                            enabled = enabled,
                            interactionSource = sources[index],
                            indication = null,
                            role = Role.RadioButton,
                            onClick = {
                                if (index != currentSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(index)
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = color, fontSize = 13.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SegmentedRim(
    modifier: Modifier,
    shape: RoundedCornerShape,
    light: Boolean,
    glassOn: Boolean,
) {
    if (glassOn) {
        Box(
            modifier.drawBackdrop(
                backdrop = emptyBackdrop(),
                shape = { shape },
                effects = {},
                highlight = { Highlight.Ambient },
                shadow = {
                    Shadow(
                        radius = 10.dp,
                        color = Color.Black.copy(alpha = if (light) 0.06f else 0.25f),
                    )
                },
                innerShadow = {
                    InnerShadow(
                        radius = 6.dp,
                        offset = DpOffset(0.dp, 2.dp),
                        color = Color.Black.copy(alpha = if (light) 0.14f else 0.35f),
                        alpha = 0.6f,
                    )
                },
                onDrawFront = {
                    val w = 0.75f.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = if (light) 0.55f else 0.16f),
                        topLeft = Offset(w / 2f, w / 2f),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = CornerRadius((size.height - w) / 2f),
                        style = Stroke(w),
                    )
                },
            ),
        )
    } else {
        Box(modifier.border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape))
    }
}

private suspend fun PointerInputScope.detectPillDragGestures(
    startAllowed: (Offset) -> Boolean,
    onDragStart: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onHorizontalDrag: (change: PointerInputChange, dragAmount: Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!startAllowed(down.position)) return@awaitEachGesture
        var overSlop = 0f
        val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            overSlop = over
        } ?: return@awaitEachGesture
        onDragStart(first.position)
        onHorizontalDrag(first, overSlop)
        val completed = horizontalDrag(first.id) { change ->
            onHorizontalDrag(change, change.positionChange().x)
            change.consume()
        }
        if (completed) onDragEnd() else onDragCancel()
    }
}

private fun rubberBand(x: Float, maxIndex: Float): Float {
    val over = when {
        x < 0f -> -x
        x > maxIndex -> x - maxIndex
        else -> return x
    }
    val eased = over * 0.25f / (1f + 2f * over)
    return if (x < 0f) -eased else maxIndex + eased
}

private fun liquidPillRect(
    size: Size,
    slotPx: Float,
    insetPx: Float,
    position: Float,
    velocity: Float,
    press: Float,
    isLtr: Boolean,
): Rect {
    val stretch = (abs(velocity) / 8f).coerceIn(0f, 1f)
    val pop = 1f + 0.05f * press
    val w = slotPx * pop * (1f + 0.16f * stretch)
    val h = (size.height - insetPx * 2f) * pop * (1f - 0.07f * stretch)
    val left = if (isLtr) {
        insetPx + position * slotPx
    } else {
        size.width - insetPx - (position + 1f) * slotPx
    }
    val cx = left + slotPx / 2f
    val cy = size.height / 2f
    return Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
}

private val SELECTOR_INSET = 4.dp
private val TRACK_FILL = Color(0xFF767680)
private val FALLBACK_DARK_PILL = Color(0xFF636366)
private const val REST_GLASS = 0.35f
