package com.example.awancoalledger.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import com.example.awancoalledger.ui.components.backdrop.Backdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.example.awancoalledger.ui.components.backdrop.drawBackdrop
import com.example.awancoalledger.ui.components.backdrop.effects.blur
import com.example.awancoalledger.ui.components.backdrop.effects.colorControls
import com.example.awancoalledger.ui.components.backdrop.effects.lens
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

@Immutable
data class IosMenuColors(
    val dark: Boolean,
    val fill: Color,
    val rim: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    val pressed: Color,
)

private val DarkMenu = IosMenuColors(
    dark = true,
    fill = Color(0xFF1C1C1E),
    rim = Color.White.copy(alpha = 0.10f),
    label = Color.White,
    secondaryLabel = Color.White.copy(alpha = 0.70f),
    separator = Color.White.copy(alpha = 0.10f),
    pressed = Color.White.copy(alpha = 0.10f),
)

private val LightMenu = IosMenuColors(
    dark = false,
    fill = Color(0xFFF6F6F7),
    rim = Color.Black.copy(alpha = 0.06f),
    label = Color(0xFF1A1A1A),
    secondaryLabel = Color(0xFF1A1A1A).copy(alpha = 0.55f),
    separator = Color.Black.copy(alpha = 0.09f),
    pressed = Color.Black.copy(alpha = 0.07f),
)

@Composable
fun iosMenuColors(): IosMenuColors =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkMenu else LightMenu

val IosMenuShape: Shape = RoundedCornerShape(30.dp).continuous()
private val IosMenuShadowShape: Shape = RoundedCornerShape(30.dp)
val IosMenuWidth = 256.dp

@Composable
fun Modifier.iosMenuPanel(
    colors: IosMenuColors = iosMenuColors(),
    translucent: Boolean = false,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    fillOverride: Color? = null,
    rimOverride: Color? = null,
    castsShadow: Boolean = true,
    frostAlpha: Float? = null,
    glassRim: Boolean = true,
): Modifier {
    val glassOn = LocalLiquidGlassEnabled.current
    val blurs = translucent && glassOn
    val stillMissing = backdrop is SnapshotBackdrop && !backdrop.hasStill
    val backdropFrost = blurs && backdrop != null && isGlassSupported() && !stillMissing
    val hazeFrost = blurs && !backdropFrost && hazeState != null
    val fill = fillOverride ?: if (backdropFrost || hazeFrost) {
        colors.fill.copy(alpha = frostAlpha ?: if (colors.dark) 0.66f else 0.58f)
    } else {
        colors.fill
    }
    val shadowed = if (castsShadow) iosMenuShadow() else this
    val surface = if (hazeFrost) {
        shadowed.clip(IosMenuShape).hazeChild(
            state = hazeState!!,
            style = HazeStyle(
                backgroundColor = Color.Transparent,
                blurRadius = MENU_BLUR,
                tint = HazeTint(fill),
            ),
        )
    } else if (backdropFrost) {
        shadowed.menuBackdropFrost(backdrop!!, IosMenuShape, fill)
    } else {
        shadowed.clip(IosMenuShape).background(fill)
    }
    val clipped = surface.clip(IosMenuShape)
    val rimmed = if (glassRim) {
        clipped.liquidGlassRim(RoundedCornerShape(30.dp).continuous())
    } else {
        clipped
    }
    return rimmed.border(0.5.dp, rimOverride ?: colors.rim, IosMenuShape)
}

fun Modifier.iosMenuShadow(shape: Shape = IosMenuShape): Modifier = shadow(
    elevation = 24.dp,
    shape = shape,
    ambientColor = Color.Black.copy(alpha = 0.30f),
    spotColor = Color.Black.copy(alpha = 0.30f),
)

fun Modifier.menuBackdropFrost(backdrop: Backdrop, shape: Shape, fill: Color): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        colorControls(saturation = 1.8f)
        blur(MENU_BLUR.toPx() * MENU_BACKDROP_SCALE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lens(
                refractionHeight = MENU_LENS_HEIGHT.toPx() * MENU_BACKDROP_SCALE,
                refractionAmount = MENU_LENS_AMOUNT.toPx() * MENU_BACKDROP_SCALE,
                depthEffect = true,
                chromaticAberration = false,
            )
        }
    },
    highlight = null,
    shadow = null,
    onDrawSurface = { drawRect(fill) },
    backdropScale = MENU_BACKDROP_SCALE,
)

private val MENU_BLUR = 18.dp
private val MENU_LENS_HEIGHT = 18.dp
private val MENU_LENS_AMOUNT = 22.dp
private const val MENU_BACKDROP_SCALE = 0.45f
private const val STILL_WAIT_MS = 150L

enum class IosMenuPlacement {
    Auto,
    AboveStart,
    BelowStart,
    BelowEnd,
}

@Composable
fun IosMenuSeparator(colors: IosMenuColors = iosMenuColors()) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.separator),
        )
    }
}

@Composable
fun IosMenuRow(
    label: String,
    icon: ImageVector?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    valueColor: Color? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = iosMenuColors()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: colors.label
    val touch = LocalIosMenuTouch.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .iosMenuTouchTarget(enabled, 14.dp, onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed && touch == null) colors.pressed else Color.Transparent)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .heightIn(min = if (compact) 36.dp else 44.dp)
            .padding(
                start = 12.dp,
                end = 14.dp,
                top = if (compact) 7.dp else 11.dp,
                bottom = if (compact) 7.dp else 11.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = (iconTint ?: foreground).copy(alpha = alpha),
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = foreground.copy(alpha = alpha),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    color = colors.secondaryLabel.copy(alpha = colors.secondaryLabel.alpha * alpha),
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = (valueColor ?: colors.secondaryLabel).copy(alpha = alpha),
                fontSize = 15.sp,
                maxLines = 1,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun <T : Any> IosMenuPopover(
    item: T?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    backdrop: Backdrop? = LocalMenuBackdrop.current ?: LocalPageBackdrop.current ?: LocalAppBackdrop.current,
    hazeState: HazeState? = null,
    placement: IosMenuPlacement = IosMenuPlacement.Auto,
    dimBackground: Boolean = true,
    glassRim: Boolean = true,
    frostAlpha: Float? = null,
    startOffset: Dp = 0.dp,
    morphAlphaRamp: Float? = null,
    compact: Boolean = false,
    inDialogWindow: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<Pair<T, Rect?>?>(null) }
    val requested = item?.let { it to anchor }
    if (requested != null && requested.first != last?.first) {
        SideEffect { last = requested }
    }
    val shown = requested ?: last ?: return
    val (menuItem, menuAnchor) = shown
    val open = item != null

    val reduceMotion = rememberReduceMotion()
    val glassOn = LocalLiquidGlassEnabled.current
    val progress = remember { Animatable(0f) }
    val morphSpec = remember(morphAlphaRamp) {
        if (morphAlphaRamp == null) MacOSPopupSpec() else MacOSPopupSpec(alphaRamp = morphAlphaRamp)
    }

    LaunchedEffect(open) {
        if (open) {
            if (progress.value == 0f) {
                withFrameNanos { }
                withFrameNanos { }
                (backdrop as? SnapshotBackdrop)?.takeIf {
                    isGlassSupported() && glassOn
                }?.let { still ->
                    still.capture()
                    withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { still.hasStill }.first { it } }
                }
            }
            progress.animateTo(
                1f,
                if (reduceMotion) tween(durationMillis = 120, easing = LinearEasing)
                else morphSpec.openSpring,
            )
        } else {
            if (reduceMotion) {
                progress.animateTo(0f, tween(durationMillis = 100, easing = FastOutSlowInEasing))
            } else {
                progress.animateTo(0f, morphSpec.closeSpring)
            }
            last = null
        }
    }

    val body: @Composable () -> Unit = {
        BackHandler(enabled = open, onBack = onDismiss)

        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val scrim = Color.Black.copy(alpha = if (dark) 0.30f else 0.14f)
        val touch = rememberIosMenuTouch(reduceMotion)
        val pressedColor = iosMenuColors().pressed
        val insets = WindowInsets.safeDrawing
        var overlayOffset by remember { mutableStateOf(Offset.Zero) }

        Layout(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { overlayOffset = it.positionInWindow() },
            content = {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                        .background(if (dimBackground) scrim else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = open,
                            onClick = onDismiss,
                        ),
                )
                Box(Modifier.iosMenuShadow(IosMenuShadowShape))
                Box(
                    Modifier
                        .pointerInput(Unit) {}
                        .iosMenuPanel(
                            translucent = true,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            castsShadow = false,
                            frostAlpha = frostAlpha,
                            glassRim = glassRim,
                        )
                        .touchGlow(),
                    propagateMinConstraints = true,
                ) {
                    Column(
                        Modifier
                            .animateContentSize(
                                animationSpec = if (reduceMotion) {
                                    tween(durationMillis = 0)
                                } else {
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                },
                            )
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                                if (!reduceMotion) {
                                    val span = (morphSpec.contentFadeEnd - morphSpec.contentFadeStart).coerceAtLeast(0.01f)
                                    alpha = ((progress.value - morphSpec.contentFadeStart) / span).coerceIn(0f, 1f)
                                }
                            }
                            .iosMenuTouchHost(touch, pressedColor)
                            .padding(vertical = if (compact) 5.dp else 8.dp),
                    ) {
                        IosMenuScrollEnvironment(touch) {
                            CompositionLocalProvider(LocalMenuBackdrop provides backdrop) {
                                content(menuItem)
                            }
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val margin = 14.dp.roundToPx()
            val top = insets.getTop(this) + 8.dp.roundToPx()
            val bottom = height - insets.getBottom(this) - 12.dp.roundToPx()

            val scrimPlaceable = measurables[0].measure(Constraints.fixed(width, height))
            val panelWidth = IosMenuWidth.roundToPx().coerceAtMost(width - margin * 2)
            val panel = measurables[2].measure(
                Constraints(minWidth = panelWidth, maxWidth = panelWidth, maxHeight = (bottom - top).coerceAtLeast(0)),
            )
            val shadowPlate = measurables[1].measure(Constraints.fixed(panel.width, panel.height))
            val anchorBounds = menuAnchor?.translate(-overlayOffset)
            val above = placement == IosMenuPlacement.AboveStart && anchorBounds != null
            val below = (placement == IosMenuPlacement.BelowStart || placement == IosMenuPlacement.BelowEnd) &&
                anchorBounds != null
            val right = anchorBounds?.right?.roundToInt() ?: (width - margin)
            val startX = when {
                above && anchorBounds != null -> anchorBounds.left.roundToInt() + startOffset.roundToPx()
                below && placement == IosMenuPlacement.BelowStart -> anchorBounds!!.left.roundToInt()
                else -> right - panel.width
            }
            val minX = if (above || below) margin - overlayOffset.x.roundToInt() else margin
            val panelX = startX.coerceIn(minX, (width - margin - panel.width).coerceAtLeast(minX))
            val lowest = (bottom - panel.height).coerceAtLeast(top)
            val hangsDown = !above && !below && anchorBounds != null && anchorBounds.center.y < height / 2f
            val panelY = when {
                above && anchorBounds != null ->
                    (anchorBounds.top.roundToInt() - 10.dp.roundToPx() - panel.height).coerceIn(top, lowest)
                below -> (anchorBounds!!.bottom.roundToInt() + 10.dp.roundToPx()).coerceIn(top, lowest)
                hangsDown -> anchorBounds!!.top.roundToInt().coerceIn(top, lowest)
                else -> lowest
            }

            val cardRect = Rect(
                panelX.toFloat(),
                panelY.toFloat(),
                (panelX + panel.width).toFloat(),
                (panelY + panel.height).toFloat(),
            )
            val originRect = anchorBounds ?: Rect(
                cardRect.right - 44.dp.toPx(),
                cardRect.bottom - 44.dp.toPx(),
                cardRect.right,
                cardRect.bottom,
            )
            val growth: GraphicsLayerScope.(Boolean) -> Unit = { clipToMorph ->
                val p = progress.value
                if (reduceMotion) {
                    alpha = (p * 2.5f).coerceIn(0f, 1f)
                } else {
                    applyMacOSMorph(morphSpec, p, originRect, cardRect, 30.dp.toPx(), clipToMorph)
                    applyIosMenuJelly(touch, 1f, 0.5f, 0.5f)
                }
            }
            layout(width, height) {
                scrimPlaceable.place(0, 0)
                shadowPlate.placeWithLayer(panelX, panelY) { growth(false) }
                panel.placeWithLayer(panelX, panelY) {
                    growth(true)
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }
        }
    }

    if (inDialogWindow) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect { window?.setDimAmount(0f) }
            body()
        }
    } else {
        body()
    }
}
