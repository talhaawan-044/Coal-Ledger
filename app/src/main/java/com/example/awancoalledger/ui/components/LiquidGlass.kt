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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.ui.components.backdrop.Backdrop
import com.example.awancoalledger.ui.components.backdrop.backdrops.emptyBackdrop
import com.example.awancoalledger.ui.components.backdrop.highlight.Highlight
import com.example.awancoalledger.ui.components.backdrop.highlight.HighlightElement
import com.example.awancoalledger.ui.components.backdrop.internal.ShapeProvider

val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }
val LocalAppBackdrop = compositionLocalOf<Backdrop> { emptyBackdrop() }
internal val LocalPageBackdrop = compositionLocalOf<Backdrop?> { null }
internal val LocalMenuBackdrop = compositionLocalOf<Backdrop?> { null }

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

private const val SURFACE_OPACITY = 0.30f

internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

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
