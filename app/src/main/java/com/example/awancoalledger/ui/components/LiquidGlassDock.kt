package com.example.awancoalledger.ui.components

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.components.backdrop.backdrops.LayerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.layerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.rememberLayerBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class DockTabItem(
    val title: String,
    val route: String,
    val icon: ImageVector
)

@Stable
internal class DockBackdrop(val layerBackdrop: LayerBackdrop)

@Composable
internal fun rememberDockBackdrop(): DockBackdrop {
    val backdrop = rememberLayerBackdrop()
    return remember(backdrop) { DockBackdrop(backdrop) }
}

internal fun Modifier.recordDockBackdrop(backdrop: DockBackdrop): Modifier =
    layerBackdrop(backdrop.layerBackdrop)

internal val LocalTabPillMask = compositionLocalOf<TabPillMask?> { null }
internal val LocalTabPillGeometry = compositionLocalOf<() -> Offset> { { Offset.Unspecified } }

private val GlassSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 320f)
private const val MIN_LIFT_HOLD_MS = 260L
private const val TAP_SELECT_GRACE_MS = 140L

@Composable
internal fun LiquidGlassBottomBar(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    liquidGlassEnabled: Boolean,
    glassIntensity: Int,
    dockBackdrop: DockBackdrop?,
    hazeState: HazeState,
    onTabSelected: (DockTabItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return
    val safeSelectedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)

    if (!liquidGlassEnabled) {
        SolidIosBottomBar(
            tabs = tabs,
            selectedIndex = safeSelectedIndex,
            onTabSelected = onTabSelected,
            modifier = modifier
        )
        return
    }

    val reduceAnimation = rememberReduceMotion()
    val glassOn = isGlassSupported() && dockBackdrop != null
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val colors = MaterialTheme.colorScheme
    val contentColor = glassContentColor()
    val isDarkGlass = glassOn && contentColor == Color.White
    val selectedColor = if (isDarkGlass) {
        lerp(colors.primary, Color.White, 0.06f)
    } else {
        colors.primary
    }
    val unselectedColor = contentColor.copy(alpha = 0.64f)
    val indicatorColor = if (!glassOn) {
        colors.primary.copy(alpha = 0.14f)
    } else if (isDarkGlass) {
        Color.Black.copy(alpha = 0.30f)
    } else {
        glassIndicatorColor()
    }

    val barGlass = rememberLayerBackdrop()
    val tabRow = rememberLayerBackdrop()
    val scope = rememberCoroutineScope()
    val pill = remember { GlassPillMotion(scope, safeSelectedIndex) }
    pill.reduceMotion = reduceAnimation
    pill.squashScale = 0.39f

    val selectionSpec: AnimationSpec<Float> = if (reduceAnimation) snap() else GlassSpring
    val density = LocalDensity.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl

    val currentTabs by rememberUpdatedState(tabs)
    val currentSelectedIndex by rememberUpdatedState(safeSelectedIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    var lastHapticTab by remember { mutableIntStateOf(safeSelectedIndex) }
    val tabCount = tabs.size
    val tabSpacingPx = 0f
    val tabWidthPx = if (rowSize.width > 0 && tabCount > 0) {
        (rowSize.width - tabSpacingPx * (tabCount - 1)) / tabCount
    } else 0f
    val tabStepPx = if (rowSize.width > 0 && tabCount > 0) {
        (rowSize.width + tabSpacingPx) / tabCount
    } else 0f

    val currentTabStepPx by rememberUpdatedState(tabStepPx)
    val currentTabWidthPx by rememberUpdatedState(tabWidthPx)
    val currentIsRtl by rememberUpdatedState(isRtl)
    val pressedTab = remember { IntArray(1) { -1 } }

    val pillInset = 4.5.dp
    val padLeftPx = with(density) { pillInset.toPx() }
    val padTopPx = with(density) { pillInset.toPx() }
    val padBottomPx = with(density) { pillInset.toPx() }
    val rowHeightPx = rowSize.height.toFloat()
    val restSize = Size(tabWidthPx, rowHeightPx)
    val liftedHeightPx = rowHeightPx + padTopPx + padBottomPx + with(density) { PILL_GROW_HEIGHT.toPx() * 0.79f }
    val liftedSize = if (rowHeightPx > 0f) {
        Size(liftedHeightPx * tabWidthPx / rowHeightPx, liftedHeightPx)
    } else {
        restSize
    }

    val pillCenterInRow: (Float) -> Offset = { position ->
        val x = position * tabStepPx + tabWidthPx / 2f
        Offset(if (isRtl) rowSize.width - x else x, rowHeightPx / 2f)
    }
    val overShiftPx: () -> Float = {
        (if (isRtl) -1f else 1f) * pill.over * (tabWidthPx * 0.3f + tabStepPx * 0.1f)
    }

    val pillMask = remember { TabPillMask() }
    pillMask.rect = {
        if (currentSelectedIndex < 0 || tabWidthPx <= 0f) {
            Rect.Zero
        } else {
            val glassShown = glassOn && !pill.isFlat
            val s = if (glassShown) {
                pill.liveSize(restSize, liftedSize)
            } else {
                pill.flatSize(restSize, liftedSize)
            }
            val base = pillCenterInRow(pill.position)
            val c = if (glassShown) Offset(base.x + overShiftPx(), base.y) else base
            Rect(
                c.x - s.width / 2f,
                c.y - s.height / 2f,
                c.x + s.width / 2f,
                c.y + s.height / 2f,
            )
        }
    }

    LaunchedEffect(safeSelectedIndex) {
        pill.animateTo(safeSelectedIndex)
        lastHapticTab = safeSelectedIndex
    }

    val barSurfaceFactory: @Composable () -> Modifier = {
        if (glassOn) {
            Modifier.liquidGlass(
                shape = pillShape,
                edgeDepth = 1.7f,
            )
        } else {
            val strength = (glassIntensity / 100f).coerceIn(0f, 1f)
            val isDark = colors.surface.luminance() < 0.5f
            val containerColor = if (isDark) {
                Color(0xFF141416).copy(alpha = 0.60f - 0.30f * strength)
            } else {
                Color(0xFFFAFAFA).copy(alpha = 0.56f - 0.30f * strength)
            }
            Modifier
                .clip(pillShape)
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.Transparent,
                        blurRadius = (8f + strength * 14f).dp,
                        tint = HazeTint(containerColor),
                    ),
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.28f else 0.72f),
                            Color.White.copy(alpha = if (isDark) 0.08f else 0.18f),
                        ),
                    ),
                    shape = pillShape,
                )
        }
    }

    val floatingInsets = WindowInsets.navigationBars.union(WindowInsets(bottom = 15.dp))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(floatingInsets)
            .padding(horizontal = 18.dp)
            .padding(bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Swell whole bar gently when the selection pill lifts.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val swell = if (reduceAnimation) 0f else pill.liftY.coerceAtLeast(0f)
                    scaleX = 1f + 0.03f * swell
                    scaleY = 1f + 0.06f * swell
                },
        ) {
            val showPill = safeSelectedIndex >= 0 && tabWidthPx > 0f
            CompositionLocalProvider(LocalGlassExport provides barGlass) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(barSurfaceFactory())
                        .padding(PaddingValues(pillInset)),
                ) {
                    if (showPill && (!glassOn || pill.isFlat || pill.flatVisible)) {
                        FlatSelectionPill(
                            color = indicatorColor,
                            barGlass = barGlass,
                            modifier = Modifier
                                .matchParentSize()
                                .pillPlacement(
                                    center = { pillCenterInRow(pill.position) },
                                    size = { pill.flatSize(restSize, liftedSize) },
                                ),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { rowSize = it }
                            .onGloballyPositioned { pillMask.rowCoordinates = it }
                            .layerBackdrop(tabRow)
                            .selectableGroup()
                            .pointerInput(Unit) {
                                val slop = viewConfiguration.touchSlop
                                var pending: Job? = null
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    if (currentSelectedIndex < 0 || currentTabStepPx <= 0f) return@awaitEachGesture
                                    pending?.cancel()
                                    val pressedAt = SystemClock.uptimeMillis()
                                    val x = if (currentIsRtl) size.width - down.position.x else down.position.x
                                    val tapped = (x / currentTabStepPx).toInt().coerceIn(0, currentTabs.lastIndex)
                                    pressedTab[0] = tapped
                                    if (tapped != currentSelectedIndex) {
                                        if (pill.isHeld) pill.release(currentSelectedIndex)
                                        return@awaitEachGesture
                                    }
                                    pill.startDrag()
                                    var dragged = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        if (abs(change.position.x - down.position.x) > slop) dragged = true
                                    }
                                    val wait = if (!dragged && tapped == currentSelectedIndex) {
                                        (MIN_LIFT_HOLD_MS - (SystemClock.uptimeMillis() - pressedAt)).coerceAtLeast(0L)
                                    } else {
                                        TAP_SELECT_GRACE_MS
                                    }
                                    pending = scope.launch {
                                        if (wait > 0L) delay(wait)
                                        if (pill.isHeld) pill.release(currentSelectedIndex)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                var totalDrag = 0f
                                var dragStartIndex = currentSelectedIndex
                                var direction = 1f
                                var step = 0f
                                var holding = false
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        step = currentTabStepPx
                                        holding = currentSelectedIndex >= 0 && step > 0f &&
                                            pressedTab[0] == currentSelectedIndex
                                        if (!holding) return@detectHorizontalDragGestures
                                        direction = if (currentIsRtl) -1f else 1f
                                        totalDrag = 0f
                                        dragStartIndex = currentSelectedIndex
                                        pill.startDrag()
                                    },
                                    onDragCancel = {
                                        if (holding) pill.release(currentSelectedIndex)
                                        holding = false
                                    },
                                    onDragEnd = {
                                        if (!holding) return@detectHorizontalDragGestures
                                        holding = false
                                        val maxIdx = currentTabs.lastIndex.toFloat()
                                        val absoluteIndexFloat = (dragStartIndex + totalDrag / step).coerceIn(0f, maxIdx)
                                        val newIndex = absoluteIndexFloat.roundToInt().coerceIn(0, currentTabs.lastIndex)
                                        pill.release(newIndex)
                                        if (newIndex != currentSelectedIndex) {
                                            currentOnTabSelected(currentTabs[newIndex])
                                        }
                                    },
                                    onHorizontalDrag = { _, delta ->
                                        if (!holding) return@detectHorizontalDragGestures
                                        totalDrag += delta * direction
                                        val maxIdx = currentTabs.lastIndex.toFloat()
                                        val rawIndex = dragStartIndex + totalDrag / step
                                        val absoluteIndexFloat = rawIndex.coerceIn(0f, maxIdx)
                                        pill.pullOver(rubberOvershoot(rawIndex - absoluteIndexFloat))
                                        pill.dragTo(absoluteIndexFloat)
                                        val approx = absoluteIndexFloat.roundToInt()
                                        if (approx != lastHapticTab) {
                                            performSelectionTick(view)
                                            lastHapticTab = approx
                                        }
                                    },
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            val isSelected = index == safeSelectedIndex
                            val tabPillGeometry = remember(index) {
                                {
                                    if (currentSelectedIndex < 0) {
                                        Offset(1_000_000f, 0f)
                                    } else {
                                        val dx = (pill.position - index) * currentTabStepPx
                                        Offset(if (currentIsRtl) -dx else dx, currentTabWidthPx)
                                    }
                                }
                            }
                            val tabInteraction = remember { MutableInteractionSource() }
                            val isPressed by tabInteraction.collectIsPressedAsState()
                            val iconScale by animateFloatAsState(
                                targetValue = when {
                                    isPressed -> 0.92f
                                    isSelected -> 1.08f
                                    else -> 1f
                                },
                                animationSpec = selectionSpec,
                                label = "glassTabScale",
                            )
                            CompositionLocalProvider(
                                LocalTabPillGeometry provides tabPillGeometry,
                                LocalTabPillMask provides pillMask,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(pillShape)
                                        .semantics {
                                            role = Role.Tab
                                            selected = isSelected
                                            contentDescription = tab.title
                                        }
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null,
                                        ) {
                                            if (!isSelected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            currentOnTabSelected(tab)
                                        }
                                        .padding(vertical = 4.dp),
                                ) {
                                    PillTinted(isSelected, selectedColor, unselectedColor) { tint ->
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier
                                                .size(23.5.dp)
                                                .graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                },
                                        )
                                    }
                                    Spacer(Modifier.height(1.5.dp))
                                    PillTinted(isSelected, selectedColor, unselectedColor) { tint ->
                                        Text(
                                            text = tab.title,
                                            color = tint,
                                            fontSize = 10.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (glassOn && showPill && !pill.isFlat) {
                GlassSelectionPill(
                    motion = pill,
                    fillColor = indicatorColor,
                    barGlass = barGlass,
                    tabRow = tabRow,
                    iconTint = selectedColor,
                    modifier = Modifier
                        .matchParentSize()
                        .pillPlacement(
                            center = { pillCenterInRow(pill.position) + Offset(padLeftPx + overShiftPx(), padTopPx) },
                            size = { pill.liveSize(restSize, liftedSize) },
                        ),
                )
            }
        }
    }
}

@Composable
private fun PillTinted(
    isSelected: Boolean,
    selected: Color,
    unselected: Color,
    content: @Composable (Color) -> Unit,
) {
    val geometry = LocalTabPillGeometry.current
    val mask = LocalTabPillMask.current
    val hasPill by remember(geometry) { derivedStateOf { !geometry().isUnspecified } }
    if (!hasPill) {
        content(if (isSelected) selected else unselected)
        return
    }
    val selfCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Box(Modifier.onGloballyPositioned { selfCoords[0] = it }) {
        content(unselected)
        Box(
            Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    val rowCoords = mask?.rowCoordinates
                    val me = selfCoords[0]
                    if (mask != null && rowCoords != null && me != null &&
                        rowCoords.isAttached && me.isAttached
                    ) {
                        val r = mask.rect()
                        if (r.width <= 0f || r.height <= 0f) return@drawWithContent
                        val tl = me.localPositionOf(rowCoords, r.topLeft)
                        val br = me.localPositionOf(rowCoords, r.bottomRight)
                        val pw = br.x - tl.x
                        val ph = br.y - tl.y
                        if (pw <= 0f || ph <= 0f || br.x <= 0f || tl.x >= size.width ||
                            br.y <= 0f || tl.y >= size.height
                        ) {
                            return@drawWithContent
                        }
                        val pillClip = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = tl.x,
                                    top = tl.y,
                                    right = tl.x + pw,
                                    bottom = tl.y + ph,
                                    cornerRadius = CornerRadius(minOf(pw, ph) / 2f),
                                ),
                            )
                        }
                        clipPath(pillClip) { this@drawWithContent.drawContent() }
                    }
                },
        ) {
            content(selected)
        }
    }
}

private fun rubberOvershoot(excess: Float): Float {
    val a = abs(excess)
    if (a <= 0f) return 0f
    val damped = a / (1f + a * 2.2f)
    return if (excess > 0f) damped else -damped
}

@Composable
private fun SolidIosBottomBar(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    onTabSelected: (DockTabItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val reduceMotion = rememberReduceMotion()
    val selectionSpec: AnimationSpec<Float> = if (reduceMotion) snap() else GlassSpring
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val pillAnim = remember { Animatable(selectedIndex.toFloat()) }
    var lastHapticTab by remember { mutableIntStateOf(selectedIndex) }
    var isDragging by remember { mutableStateOf(false) }

    val currentTabs by rememberUpdatedState(tabs)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentIsRtl by rememberUpdatedState(isRtl)

    LaunchedEffect(selectedIndex) {
        if (!isDragging) {
            if (reduceMotion) {
                pillAnim.snapTo(selectedIndex.toFloat())
            } else {
                pillAnim.animateTo(selectedIndex.toFloat(), GlassSpring)
            }
            lastHapticTab = selectedIndex
        }
    }

    val pillColor = if (isDark) {
        colors.primary.copy(alpha = 0.16f)
    } else {
        colors.primary.copy(alpha = 0.12f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.outline.copy(alpha = if (isDark) 0.35f else 0.45f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .height(56.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val count = tabs.size.coerceAtLeast(1)
                            val tabW = size.width / count
                            val visualVal = if (isRtl) (count - 1) - pillAnim.value else pillAnim.value
                            val inset = 4.dp.toPx()
                            val pillHeight = size.height - 4.dp.toPx()
                            drawRoundRect(
                                color = pillColor,
                                topLeft = Offset(visualVal * tabW + inset, 2.dp.toPx()),
                                size = Size((tabW - inset * 2f).coerceAtLeast(0f), pillHeight),
                                cornerRadius = CornerRadius(pillHeight / 2f)
                            )
                        }
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .selectableGroup()
                        .pointerInput(Unit) {
                            var startPos = 0f
                            var totalDelta = 0f
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    startPos = pillAnim.value
                                    totalDelta = 0f
                                    lastHapticTab = currentSelectedIndex
                                },
                                onDragCancel = {
                                    isDragging = false
                                    scope.launch {
                                        if (reduceMotion) pillAnim.snapTo(currentSelectedIndex.toFloat())
                                        else pillAnim.animateTo(currentSelectedIndex.toFloat(), GlassSpring)
                                    }
                                },
                                onDragEnd = {
                                    isDragging = false
                                    val count = currentTabs.size
                                    if (count == 0) return@detectHorizontalDragGestures
                                    val targetIdx = pillAnim.value.roundToInt().coerceIn(0, count - 1)
                                    scope.launch {
                                        if (reduceMotion) pillAnim.snapTo(targetIdx.toFloat())
                                        else pillAnim.animateTo(targetIdx.toFloat(), GlassSpring)
                                    }
                                    if (targetIdx != currentSelectedIndex) {
                                        currentOnTabSelected(currentTabs[targetIdx])
                                    }
                                },
                                onHorizontalDrag = { _, delta ->
                                    val count = currentTabs.size
                                    if (count <= 1 || size.width <= 0) return@detectHorizontalDragGestures
                                    val tabW = size.width.toFloat() / count
                                    val dir = if (currentIsRtl) -1f else 1f
                                    totalDelta += delta * dir
                                    val target = (startPos + totalDelta / tabW).coerceIn(0f, (count - 1).toFloat())
                                    scope.launch { pillAnim.snapTo(target) }
                                    val approx = target.roundToInt().coerceIn(0, count - 1)
                                    if (approx != lastHapticTab) {
                                        performSelectionTick(view)
                                        lastHapticTab = approx
                                    }
                                }
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val isSelected = index == selectedIndex
                        val interaction = remember { MutableInteractionSource() }
                        val isPressed by interaction.collectIsPressedAsState()
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.72f),
                            label = "SolidTabTint"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = when {
                                isPressed -> 0.92f
                                isSelected -> 1.07f
                                else -> 1f
                            },
                            animationSpec = selectionSpec,
                            label = "SolidTabScale"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(percent = 50))
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                    contentDescription = tab.title
                                }
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null
                                ) {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onTabSelected(tab)
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier
                                    .size(23.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.title,
                                color = tint,
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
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
