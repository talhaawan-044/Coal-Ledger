package com.example.awancoalledger.ui.components

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.ui.components.backdrop.Backdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.LayerBackdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.emptyBackdrop
import com.example.awancoalledger.ui.components.backdrop.drawBackdrop
import com.example.awancoalledger.ui.components.backdrop.effects.blur
import com.example.awancoalledger.ui.components.backdrop.effects.colorControls
import com.example.awancoalledger.ui.components.backdrop.effects.lens
import com.example.awancoalledger.ui.components.backdrop.highlight.Highlight
import com.example.awancoalledger.ui.components.backdrop.highlight.HighlightElement
import com.example.awancoalledger.ui.components.backdrop.internal.ShapeProvider
import com.example.awancoalledger.ui.components.backdrop.shadow.InnerShadow
import com.example.awancoalledger.ui.components.backdrop.shadow.Shadow

val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }
val LocalNavBarGlass = staticCompositionLocalOf { true }
val LocalGlassIntensity = compositionLocalOf { 65 }
val LocalAppBackdrop = compositionLocalOf<Backdrop> { emptyBackdrop() }
internal val LocalPageBackdrop = compositionLocalOf<Backdrop?> { null }
internal val LocalMenuBackdrop = compositionLocalOf<Backdrop?> { null }
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

@Composable
internal fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

private const val BLUR_RADIUS_DP = 10f
private const val LENS_HEIGHT = 0.5f
private const val LENS_AMOUNT = 0.5f
private const val LENS_MAX_DP = 48f
private const val SURFACE_OPACITY = 0.30f

internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

internal data class GlassTuning(
    val resolutionScale: Float,
    val blurScale: Float,
    val tintAlpha: Float,
    val saturation: Float,
    val lensHeightScale: Float,
    val lensAmountScale: Float,
    val rimAlpha: Float,
    val shadowScale: Float,
)

internal fun glassTuningFor(intensity: Int, isLightTheme: Boolean): GlassTuning {
    val t = (intensity / 100f).coerceIn(0f, 1f)
    // Tuned around Zenith's DEFAULT preset at 65% intensity.
    val factor = 0.55f + 0.70f * t
    return if (isLightTheme) {
        GlassTuning(
            resolutionScale = (0.68f - 0.28f * t).coerceIn(0.28f, 0.75f),
            blurScale = 0.25f * factor,
            tintAlpha = (0.28f * factor).coerceIn(0.12f, 0.55f),
            saturation = 1.42f + 0.12f * t,
            lensHeightScale = 0.36f * factor,
            lensAmountScale = 0.78f * factor,
            rimAlpha = 1f,
            shadowScale = 1f,
        )
    } else {
        GlassTuning(
            resolutionScale = (0.68f - 0.28f * t).coerceIn(0.28f, 0.75f),
            blurScale = 0.25f * factor,
            tintAlpha = (0.38f * factor).coerceIn(0.16f, 0.65f),
            saturation = 2.0f + 0.35f * t,
            lensHeightScale = 0.36f * factor,
            lensAmountScale = 0.78f * factor,
            rimAlpha = 0.55f,
            shadowScale = 1.1f,
        )
    }
}

@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.White.copy(alpha = 0.65f)
    } else {
        Color.Black.copy(alpha = 0.30f)
    }

@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val useGlass = LocalLiquidGlassEnabled.current && isGlassSupported()
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val glassTint = if (isLight) Color(0xFFFAFAFA) else Color(0xFF121212)
    val shapeProvider = remember(shape) { ShapeProvider { shape } }
    val highlightSpec = remember { Highlight.Default }

    return clip(shape)
        .background(
            color = if (useGlass) glassTint.copy(alpha = SURFACE_OPACITY) else fallbackColor,
            shape = shape,
        )
        .then(
            if (useGlass) {
                HighlightElement(shapeProvider = shapeProvider, highlight = { highlightSpec })
            } else {
                Modifier
            },
        )
        .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
}

@Composable
fun Modifier.liquidGlassRim(shape: CornerBasedShape): Modifier {
    if (!LocalLiquidGlassEnabled.current || !isGlassSupported()) return this
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val rimAlpha = if (isLight) 1f else 0.6f
    val shapeProvider = remember(shape) { ShapeProvider { shape } }
    val highlightSpec = remember(rimAlpha) { Highlight.Default.copy(alpha = rimAlpha) }
    return then(
        HighlightElement(
            shapeProvider = shapeProvider,
            highlight = { highlightSpec },
        ),
    )
}

@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    surfaceTint: Color? = null,
    refract: Boolean = true,
    source: Backdrop? = null,
    edgeDepth: Float = 1.7f,
): Modifier {
    if (!isGlassSupported()) return this
    val backdrop = source ?: LocalAppBackdrop.current
    val exportedBackdrop = if (source == null) LocalGlassExport.current else null
    val density = LocalDensity.current
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val intensity = LocalGlassIntensity.current
    val tuning = remember(intensity, isLightTheme) { glassTuningFor(intensity, isLightTheme) }

    val resolution = tuning.resolutionScale
    val blurPx = with(density) { BLUR_RADIUS_DP.dp.toPx() } * resolution * tuning.blurScale
    val edgeBoost = edgeDepth.coerceAtLeast(1f)
    val lensHeightPx = with(density) { (LENS_HEIGHT * LENS_MAX_DP).dp.toPx() } * resolution *
        tuning.lensHeightScale * edgeBoost
    val lensAmountPx = with(density) { (LENS_AMOUNT * LENS_MAX_DP).dp.toPx() } * resolution *
        tuning.lensAmountScale * (1f + (edgeBoost - 1f) * 0.5f)

    val highlightSpec = remember(tuning.rimAlpha, edgeBoost) {
        val rimWidth = 0.6.dp * (1f + (edgeBoost - 1f) * 0.4f)
        Highlight.Default.copy(width = rimWidth, blurRadius = rimWidth / 2f, alpha = tuning.rimAlpha)
    }
    val innerGlow = remember(edgeBoost, isLightTheme) {
        val glowAlpha = ((if (isLightTheme) 0.30f else 0.16f) * (0.85f + 0.15f * edgeBoost))
            .coerceIn(0f, 1f)
        InnerShadow(
            radius = 5.dp,
            offset = DpOffset(2.dp, 2.dp),
            color = Color.White.copy(alpha = glowAlpha),
        )
    }
    val shadowSpec = remember(tuning.shadowScale, isLightTheme) {
        val base = if (isLightTheme) 0.18f else 0.12f
        Shadow.Default.copy(color = Color.Black.copy(alpha = (base * tuning.shadowScale).coerceIn(0f, 1f)))
    }
    val themeTint = if (isLightTheme) {
        Color(0xFFF2F2F7)
    } else {
        lerp(MaterialTheme.colorScheme.surface, Color.White, 0.16f)
    }
    val surfaceTintColor = surfaceTint ?: themeTint.copy(
        alpha = if (isLightTheme) maxOf(tuning.tintAlpha, 0.55f) else (tuning.tintAlpha + 0.10f).coerceIn(0f, 1f),
    )
    val rimBrush = remember(isLightTheme) {
        val peak = if (isLightTheme) 0.9f else 0.55f
        Brush.linearGradient(
            0.00f to Color.White.copy(alpha = peak),
            0.20f to Color.White.copy(alpha = 0f),
            0.80f to Color.White.copy(alpha = 0f),
            1.00f to Color.White.copy(alpha = peak * 0.7f),
        )
    }
    val sheenBrush = remember(isLightTheme) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isLightTheme) 0.16f else 0.07f),
                Color.White.copy(alpha = 0f),
            ),
        )
    }

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = tuning.saturation)
            blur(blurPx)
            if (refract && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = true,
                    chromaticAberration = false,
                    chromaticStrength = 0f,
                )
            }
        },
        highlight = { highlightSpec },
        shadow = { shadowSpec },
        innerShadow = { innerGlow },
        onDrawSurface = {
            drawRect(color = surfaceTintColor, size = size)
            drawRect(brush = sheenBrush, size = size)
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resolution,
    ).border(0.6.dp, rimBrush, shape)
}
