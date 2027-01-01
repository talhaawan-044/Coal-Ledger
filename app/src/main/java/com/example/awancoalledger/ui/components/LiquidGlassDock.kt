package com.example.awancoalledger.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.roundToInt

internal data class DockTabItem(
    val title: String,
    val route: String,
    val icon: ImageVector,
    val unselectedIcon: ImageVector = icon
)

private val ExpandSpring = spring<Float>(dampingRatio = 0.84f, stiffness = 360f)
private val IconSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)
private val BAR_HEIGHT = 60.dp
private val BAR_INSET = 5.dp

@Composable
internal fun FloatingBottomBar(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    onTabSelected: (DockTabItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return
    val safeSelectedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)

    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val reduceMotion = rememberReduceMotion()
    val expandSpec: AnimationSpec<Float> = if (reduceMotion) snap() else ExpandSpring
    val iconScaleSpec: AnimationSpec<Float> = if (reduceMotion) snap() else IconSpring
    val pillShape = remember { RoundedCornerShape(percent = 50) }

    // Reference-matched soft tinted capsule with brighter elevated active pill
    val containerColor = if (isDark) {
        lerp(Color(0xFF202329), colors.primary, 0.09f)
    } else {
        lerp(Color(0xFFEAEFF6), colors.primary, 0.08f)
    }
    val containerBorderBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.04f))
            )
        }
    }
    val containerAmbient = Color.Black.copy(alpha = if (isDark) 0.42f else 0.06f)
    val containerSpot = Color.Black.copy(alpha = if (isDark) 0.55f else 0.12f)

    val activePillColor = if (isDark) {
        lerp(Color(0xFF343943), colors.primary, 0.16f)
    } else {
        lerp(Color.White, colors.primary, 0.03f)
    }
    val activePillBorderBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.14f), Color.Transparent)
            )
        } else {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.90f), Color.Black.copy(alpha = 0.04f))
            )
        }
    }
    val activePillShadow = Color.Black.copy(alpha = if (isDark) 0.34f else 0.08f)

    // Reference color contrast: accent icons when inactive, deep ink (or crisp white in dark) when active
    val inactiveColor = if (isDark) {
        lerp(colors.primary, Color.White, 0.18f)
    } else {
        lerp(colors.primary, Color.Black, 0.16f)
    }
    val activeColor = if (isDark) Color(0xFFF5F7FA) else Color(0xFF101828)

    val scrimBrush = remember(colors.background, isDark) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.40f to colors.background.copy(alpha = if (isDark) 0.72f else 0.64f),
            1.0f to colors.background.copy(alpha = if (isDark) 0.96f else 0.94f)
        )
    }

    val isCompact = tabs.size >= 6
    val iconSize = if (isCompact) 21.dp else 23.dp
    val iconLabelGap = if (isCompact) 6.dp else 8.dp
    val labelFontSize = when {
        tabs.size <= 4 -> 14.sp
        tabs.size == 5 -> 13.sp
        else -> 12.sp
    }
    val activeExtraPad = when {
        tabs.size <= 4 -> 16.dp
        tabs.size == 5 -> 12.dp
        else -> 8.dp
    }
    val minTabWidth = if (isCompact) 34.dp else 44.dp

    val baseTextStyle = LocalTextStyle.current
    val labelStyle = remember(baseTextStyle, labelFontSize) {
        baseTextStyle.copy(
            fontSize = labelFontSize,
            lineHeight = (labelFontSize.value + 2f).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.sp
        )
    }

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val measuredLabelWidthsPx = remember(tabs, labelStyle, density.density, density.fontScale, textMeasurer) {
        tabs.map { tab ->
            ceil(textMeasurer.measure(text = tab.title, style = labelStyle, maxLines = 1, softWrap = false).size.width.toFloat())
                .toInt()
        }
    }

    val gapPx = with(density) { iconLabelGap.toPx() }
    val activeExtraPadPx = with(density) { activeExtraPad.toPx() }
    val minTabWidthPx = with(density) { minTabWidth.toPx() }
    val innerHeightPx = with(density) { (BAR_HEIGHT - BAR_INSET * 2).roundToPx() }

    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Live drag preview index so dragging glides the expanding pill smoothly across tabs
    var dragPreviewIndex by remember { mutableIntStateOf(-1) }
    val displaySelectedIndex = if (dragPreviewIndex in tabs.indices) dragPreviewIndex else safeSelectedIndex

    val currentTabs by rememberUpdatedState(tabs)
    val currentSelectedIndex by rememberUpdatedState(safeSelectedIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentIsRtl by rememberUpdatedState(isRtl)

    // Store visual left..right boundaries of each tab for exact drag hit-testing
    val tabBounds = remember(tabs.size) { FloatArray(tabs.size + 1) }

    val expansions = tabs.indices.map { index ->
        animateFloatAsState(
            targetValue = if (index == displaySelectedIndex) 1f else 0f,
            animationSpec = expandSpec,
            label = "TabExpansion_$index"
        )
    }

    val floatingInsets = WindowInsets.navigationBars.union(WindowInsets(bottom = 14.dp))

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(scrimBrush)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(floatingInsets)
                .padding(top = 20.dp, start = 16.dp, end = 16.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = if (isCompact) 460.dp else 440.dp)
                    .fillMaxWidth()
                    .shadow(
                        elevation = if (isDark) 14.dp else 10.dp,
                        shape = pillShape,
                        ambientColor = containerAmbient,
                        spotColor = containerSpot
                    )
                    .clip(pillShape)
                    .background(containerColor, pillShape)
                    .border(width = 0.75.dp, brush = containerBorderBrush, shape = pillShape)
                    .padding(BAR_INSET)
            ) {
                Layout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(BAR_HEIGHT - BAR_INSET * 2)
                        .selectableGroup()
                        .pointerInput(tabs.size) {
                            var lastHit = -1
                            fun hitTab(rawX: Float): Int {
                                val count = currentTabs.size
                                if (count <= 0) return 0
                                val x = if (currentIsRtl) size.width - rawX else rawX
                                for (i in 0 until count) {
                                    if (x <= tabBounds[i + 1]) return i
                                }
                                return count - 1
                            }
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    if (currentTabs.size <= 1) return@detectHorizontalDragGestures
                                    lastHit = hitTab(startOffset.x)
                                    dragPreviewIndex = lastHit
                                    if (lastHit != currentSelectedIndex) {
                                        performSelectionTick(view)
                                    }
                                },
                                onDragCancel = {
                                    lastHit = -1
                                    dragPreviewIndex = -1
                                },
                                onDragEnd = {
                                    val target = dragPreviewIndex
                                    lastHit = -1
                                    dragPreviewIndex = -1
                                    if (target in currentTabs.indices && target != currentSelectedIndex) {
                                        currentOnTabSelected(currentTabs[target])
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    if (currentTabs.size <= 1) return@detectHorizontalDragGestures
                                    val hit = hitTab(change.position.x)
                                    if (hit != lastHit) {
                                        lastHit = hit
                                        dragPreviewIndex = hit
                                        performSelectionTick(view)
                                    }
                                }
                            )
                        },
                    content = {
                        // Child 0: single sliding, width-morphing active capsule
                        Box(
                            modifier = Modifier
                                .shadow(
                                    elevation = if (isDark) 4.dp else 3.dp,
                                    shape = pillShape,
                                    ambientColor = activePillShadow,
                                    spotColor = activePillShadow
                                )
                                .background(activePillColor, pillShape)
                                .border(width = 0.5.dp, brush = activePillBorderBrush, shape = pillShape)
                        )

                        // Children 1..N: horizontal icon + sliding label tabs
                        tabs.forEachIndexed { index, tab ->
                            val isSelected = index == displaySelectedIndex
                            val expansion = expansions[index].value.coerceIn(0f, 1f)
                            val labelAlpha = ((expansion - 0.14f) / 0.86f).coerceIn(0f, 1f)
                            val interaction = remember(tab.route) { MutableInteractionSource() }
                            val isPressed by interaction.collectIsPressedAsState()
                            val iconTint by animateColorAsState(
                                targetValue = if (isSelected) activeColor else inactiveColor,
                                label = "TabTint_$index"
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (isPressed) 0.90f else 1f,
                                animationSpec = iconScaleSpec,
                                label = "TabPressScale_$index"
                            )
                            val fullLabelW = measuredLabelWidthsPx[index]

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .height(BAR_HEIGHT - BAR_INSET * 2)
                                    .clip(pillShape)
                                    .semantics {
                                        role = Role.Tab
                                        selected = index == safeSelectedIndex
                                        if (!isSelected) contentDescription = tab.title
                                    }
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = null
                                    ) {
                                        if (index != safeSelectedIndex) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            currentOnTabSelected(tab)
                                        }
                                    }
                                    .padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.icon else tab.unselectedIcon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier
                                        .size(iconSize)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                                Box(
                                    modifier = Modifier
                                        .clipToBounds()
                                        .layout { measurable, constraints ->
                                            val targetSlotW = (gapPx + fullLabelW).roundToInt()
                                            val maxAllowed = constraints.maxWidth.coerceAtLeast(0)
                                            val slotW = ((targetSlotW * expansion).roundToInt()).coerceIn(0, maxAllowed)
                                            val maxTextW = (maxAllowed - gapPx.roundToInt()).coerceAtLeast(0)
                                            val placeable = measurable.measure(
                                                Constraints(
                                                    minWidth = 0,
                                                    maxWidth = maxTextW.coerceAtMost(fullLabelW.coerceAtLeast(0)),
                                                    minHeight = 0,
                                                    maxHeight = constraints.maxHeight
                                                )
                                            )
                                            layout(slotW, placeable.height) {
                                                // Slide horizontally out from right behind the icon
                                                val slideOffset = ((1f - expansion) * (gapPx + placeable.width)).roundToInt()
                                                val x = gapPx.roundToInt() - slideOffset
                                                placeable.placeRelative(x, 0)
                                            }
                                        }
                                ) {
                                    Text(
                                        text = tab.title,
                                        style = labelStyle,
                                        color = activeColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.graphicsLayer { alpha = labelAlpha }
                                    )
                                }
                            }
                        }
                    }
                ) { measurables, constraints ->
                    val count = tabs.size
                    val totalW = constraints.maxWidth.toFloat()
                    val rowH = if (constraints.hasFixedHeight) constraints.maxHeight else innerHeightPx

                    val maxExtraAllowed = (totalW - count * minTabWidthPx).coerceAtLeast(0f)
                    val desiredExtras = FloatArray(count) { i ->
                        (gapPx + measuredLabelWidthsPx[i] + activeExtraPadPx).coerceAtMost(maxExtraAllowed)
                    }

                    val liveExtras = FloatArray(count) { i ->
                        expansions[i].value.coerceIn(0f, 1f) * desiredExtras[i]
                    }
                    val totalExtra = liveExtras.sum()
                    val baseW = ((totalW - totalExtra).coerceAtLeast(0f)) / count
                    val widths = FloatArray(count) { i -> baseW + liveExtras[i] }

                    // Logical left..right offsets (0..totalW), mirrored when placing in RTL
                    val logicalLeft = FloatArray(count)
                    val logicalRight = FloatArray(count)
                    var cursor = 0f
                    for (i in 0 until count) {
                        logicalLeft[i] = cursor
                        tabBounds[i] = cursor
                        cursor += widths[i]
                        logicalRight[i] = cursor
                    }
                    tabBounds[count] = totalW

                    // Weighted average of live tab bounds yields one smooth sliding & morphing pill
                    var weightSum = 0f
                    var pillLeft = 0f
                    var pillRight = 0f
                    for (i in 0 until count) {
                        val w = expansions[i].value.coerceIn(0f, 1f)
                        if (w > 0f) {
                            pillLeft += w * logicalLeft[i]
                            pillRight += w * logicalRight[i]
                            weightSum += w
                        }
                    }
                    if (weightSum <= 0.0001f) {
                        pillLeft = logicalLeft[displaySelectedIndex]
                        pillRight = logicalRight[displaySelectedIndex]
                    } else {
                        pillLeft /= weightSum
                        pillRight /= weightSum
                    }

                    val pillW = (pillRight - pillLeft).roundToInt().coerceAtLeast(1)
                    val pillPlaceable = measurables[0].measure(Constraints.fixed(pillW, rowH.coerceAtLeast(1)))
                    val tabPlaceables = List(count) { i ->
                        val w = widths[i].roundToInt().coerceAtLeast(1)
                        measurables[i + 1].measure(Constraints.fixed(w, rowH.coerceAtLeast(1)))
                    }

                    layout(constraints.maxWidth, rowH) {
                        val pillX = if (isRtl) {
                            (totalW - pillRight).roundToInt()
                        } else {
                            pillLeft.roundToInt()
                        }
                        pillPlaceable.place(pillX, 0)

                        for (i in 0 until count) {
                            val x = if (isRtl) {
                                (totalW - logicalRight[i]).roundToInt()
                            } else {
                                logicalLeft[i].roundToInt()
                            }
                            tabPlaceables[i].place(x, 0)
                        }
                    }
                }
            }
        }
    }
}

private fun performSelectionTick(view: View) {
    val type = if (Build.VERSION.SDK_INT >= 34) {
        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(type)
}
