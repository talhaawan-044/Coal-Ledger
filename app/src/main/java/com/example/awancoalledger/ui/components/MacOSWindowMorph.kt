package com.example.awancoalledger.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

internal val ALERT_CORNER = 26.dp

internal data class MacOSPopupSpec(
    val minScale: Float = 0.08f,
    val uniformity: Float = 0.45f,
    val heightLag: Float = 1.35f,
    val foldTilt: Float = 7f,
    val alphaRamp: Float = 8f,
    val contentFadeStart: Float = 0.22f,
    val contentFadeEnd: Float = 0.72f,
    val tapOriginSize: Dp = 44.dp,
    val openSpring: SpringSpec<Float> = spring(
        dampingRatio = 0.84f,
        stiffness = 320f,
        visibilityThreshold = 0.001f,
    ),
    val closeSpring: SpringSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = 480f,
        visibilityThreshold = 0.004f,
    ),
    val scrimColor: Color = Color.Black.copy(alpha = 0.32f),
)

@Stable
internal class PopupAnchor {
    internal var bounds by mutableStateOf<Rect?>(null)
}

internal object PopupTapOrigin {
    private const val FRESH_MS = 1500L
    private var x = 0f
    private var y = 0f
    private var at = Long.MIN_VALUE

    fun record(rawX: Float, rawY: Float) {
        x = rawX
        y = rawY
        at = SystemClock.uptimeMillis()
    }

    fun take(): Offset? =
        if (at != Long.MIN_VALUE && SystemClock.uptimeMillis() - at <= FRESH_MS) Offset(x, y) else null
}

@Composable
internal fun PopupTapOriginTracker() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val window = context.popupActivity()?.window
        val base = window?.callback
        if (window == null || base == null) return@DisposableEffect onDispose { }
        val tracking = object : Window.Callback by base {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                    event.actionMasked == MotionEvent.ACTION_UP
                ) {
                    PopupTapOrigin.record(event.rawX, event.rawY)
                }
                return base.dispatchTouchEvent(event)
            }
        }
        window.callback = tracking
        onDispose { if (window.callback === tracking) window.callback = base }
    }
}

private fun Context.popupActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Stable
internal class MacOSPopupState internal constructor(
    private val scope: CoroutineScope,
    initialProgress: Float,
    private val tapOrigin: Offset?,
) {
    internal var spec: MacOSPopupSpec = MacOSPopupSpec()
    internal var animated: Boolean = true
    internal var onClosed: () -> Unit = {}
    internal var anchor: PopupAnchor? = null

    val progress = Animatable(initialProgress)

    var closing by mutableStateOf(false)
        private set

    internal var bounds by mutableStateOf(Rect.Zero)

    internal fun originRect(card: Rect, d: Density): Rect {
        anchor?.bounds?.let { return it }
        tapOrigin?.let { t ->
            val h = with(d) { spec.tapOriginSize.toPx() } / 2f
            return Rect(t.x - h, t.y - h, t.x + h, t.y + h)
        }
        val c = card.center
        return Rect(
            c.x - card.width * 0.3f,
            c.y - card.height * 0.3f,
            c.x + card.width * 0.3f,
            c.y + card.height * 0.3f,
        )
    }

    internal suspend fun open() {
        if (animated) progress.animateTo(1f, spec.openSpring) else progress.snapTo(1f)
    }

    fun requestClose() {
        if (closing) return
        closing = true
        scope.launch {
            if (animated) progress.animateTo(0f, spec.closeSpring) else progress.snapTo(0f)
            onClosed()
            withFrameNanos { }
            withFrameNanos { }
            if (closing) {
                closing = false
                progress.animateTo(1f, spec.openSpring)
            }
        }
    }

    internal fun reopen() {
        if (!closing) return
        closing = false
        scope.launch { progress.animateTo(1f, spec.openSpring) }
    }
}

@Composable
internal fun rememberMacOSPopupState(
    spec: MacOSPopupSpec = MacOSPopupSpec(),
    anchor: PopupAnchor? = null,
    onClosed: () -> Unit,
): MacOSPopupState {
    val reduce = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val state = remember { MacOSPopupState(scope, if (reduce) 1f else 0f, PopupTapOrigin.take()) }
    state.spec = spec
    state.animated = !reduce
    state.anchor = anchor
    state.onClosed = onClosed
    LaunchedEffect(state) { state.open() }
    return state
}

private val LegacyMorph = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

private class MorphRoundedShape(private val rx: Float, private val ry: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val x = rx.coerceIn(0f, size.width / 2f)
        val y = ry.coerceIn(0f, size.height / 2f)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(x, y)))
    }
}

internal fun Modifier.macOSPopupMotion(
    state: MacOSPopupState,
    cornerRadius: Dp = ALERT_CORNER,
): Modifier = this
    .onGloballyPositioned { c ->
        if (c.isAttached) state.bounds = Rect(c.localToScreen(Offset.Zero), c.size.toSize())
    }
    .graphicsLayer {
        val spec = state.spec
        val b = state.bounds
        if (b.width <= 0f || b.height <= 0f) {
            alpha = 0f
            return@graphicsLayer
        }
        val p = state.progress.value
        val o = state.originRect(b, this)

        val pw = p.coerceAtLeast(0f)
        val ph = pw.pow(spec.heightLag)

        val rawX = (o.width / b.width).coerceIn(spec.minScale, 1f)
        val rawY = (o.height / b.height).coerceIn(spec.minScale, 1f)
        val uniform = sqrt(rawX * rawY)
        val sx = lerp(lerp(rawX, uniform, spec.uniformity), 1f, pw)
        val sy = lerp(lerp(rawY, uniform, spec.uniformity), 1f, ph)
        scaleX = sx
        scaleY = sy

        val rest = (1f - p).coerceAtLeast(0f)
        val dx = o.center.x - b.center.x
        val dy = o.center.y - b.center.y
        translationX = dx * rest
        translationY = dy * rest

        alpha = (p * spec.alphaRamp).coerceIn(0f, 1f)

        val apparent = lerp(min(o.width, o.height) / 2f, cornerRadius.toPx(), p.coerceIn(0f, 1f))
        if (!LegacyMorph) {
            clip = p < 1f
            shape = MorphRoundedShape(apparent / sx, apparent / sy)
            cameraDistance = 16f * density
            rotationX = spec.foldTilt * rest * (dy / (abs(dy) + b.height * 0.5f))
        }
    }

internal fun Modifier.macOSPopupContent(state: MacOSPopupState): Modifier = graphicsLayer {
    val spec = state.spec
    val span = (spec.contentFadeEnd - spec.contentFadeStart).coerceAtLeast(0.01f)
    alpha = ((state.progress.value - spec.contentFadeStart) / span).coerceIn(0f, 1f)
}

internal fun GraphicsLayerScope.applyMacOSMorph(
    spec: MacOSPopupSpec,
    p: Float,
    origin: Rect,
    card: Rect,
    cornerRadius: Float,
    clipToShape: Boolean,
) {
    if (card.width <= 0f || card.height <= 0f) return
    val pw = p.coerceAtLeast(0f)
    val ph = pw.pow(spec.heightLag)

    val rawX = (origin.width / card.width).coerceIn(spec.minScale, 1f)
    val rawY = (origin.height / card.height).coerceIn(spec.minScale, 1f)
    val uniform = sqrt(rawX * rawY)
    val sx = lerp(lerp(rawX, uniform, spec.uniformity), 1f, pw)
    val sy = lerp(lerp(rawY, uniform, spec.uniformity), 1f, ph)
    scaleX = sx
    scaleY = sy

    val rest = (1f - p).coerceAtLeast(0f)
    val dx = origin.center.x - card.center.x
    val dy = origin.center.y - card.center.y
    translationX = dx * rest
    translationY = dy * rest

    alpha = (p * spec.alphaRamp).coerceIn(0f, 1f)

    if (clipToShape && !LegacyMorph) {
        val apparent = lerp(min(origin.width, origin.height) / 2f, cornerRadius, p.coerceIn(0f, 1f))
        clip = p < 1f
        shape = MorphRoundedShape(apparent / sx, apparent / sy)
    }

    if (!LegacyMorph) {
        cameraDistance = 16f * density
        rotationX = spec.foldTilt * rest * (dy / (abs(dy) + card.height * 0.5f))
    }
}

internal fun Modifier.macOSPopupScrim(state: MacOSPopupState, color: Color? = null): Modifier =
    drawBehind {
        drawRect(color ?: state.spec.scrimColor, alpha = state.progress.value.coerceIn(0f, 1f))
    }
