package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import kotlin.math.cos
import kotlin.math.min

private fun projectStops(stops: List<PlacePoint>, size: IntSize): List<Offset> {
    if (stops.isEmpty() || size.width <= 0 || size.height <= 0) return emptyList()
    val south = stops.minOf { it.lat }
    val north = stops.maxOf { it.lat }
    val west = stops.minOf { it.lon }
    val east = stops.maxOf { it.lon }
    val latSpan = (north - south).coerceAtLeast(1e-7)
    val lonScale = cos(Math.toRadians((north + south) / 2)).coerceAtLeast(0.01)
    val lonSpan = ((east - west) * lonScale).coerceAtLeast(1e-7)
    val isSingleSpot = (north - south) < 1e-6 && (east - west) < 1e-6
    val factor = if (isSingleSpot) 1.0 else 0.70 * min(size.width / lonSpan, size.height / latSpan)
    val midLat = (north + south) / 2
    val midLon = (east + west) / 2
    return stops.map { stop ->
        Offset(
            x = (size.width / 2.0 + (stop.lon - midLon) * lonScale * factor).toFloat(),
            y = (size.height / 2.0 - (stop.lat - midLat) * factor).toFloat()
        )
    }
}

/**
 * Compact straight-line preview card shown before road calculation (or for
 * manual distance imports without polyline geometry). Zero tile fetches.
 */
@Composable
internal fun RouteStopPreviewBanner(
    stops: List<PlacePoint>,
    turn: Int?,
    modifier: Modifier = Modifier,
    clippedTopOnly: Boolean = false,
    onOpenMap: () -> Unit
) {
    if (stops.size < 2) return
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val land = if (dark) Color(0xFF1F2730) else Color(0xFFEAF0F6)
    val grid = if (dark) Color(0xFF334150).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.85f)
    val shape = if (clippedTopOnly) {
        RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    } else {
        RouteCardShape
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val points = remember(stops, size) { projectStops(stops, size) }
    val roundTurn = turn?.takeIf { it in 1 until stops.lastIndex }
    val isRoundTrip = roundTurn != null && stops.first().at(stops.last())
    val splitIndex = roundTurn ?: stops.lastIndex

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(144.dp)
            .clip(shape)
            .background(land)
            .clickable(onClick = onOpenMap)
            .onSizeChanged { size = it }
            .semantics {
                contentDescription = "Stop preview for ${stops.size} stops using straight lines. Tap to open full map."
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            for (i in 1..7) drawLine(grid, Offset(w * i / 8f, 0f), Offset(w * i / 8f, h), strokeWidth = 1.dp.toPx())
            for (i in 1..3) drawLine(grid, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), strokeWidth = 1.dp.toPx())

            if (points.size >= 2) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 7.dp.toPx()), 0f)
                val outPath = Path().apply {
                    for (i in 0..splitIndex.coerceAtMost(points.lastIndex)) {
                        val pt = points[i]
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                drawPath(
                    path = outPath,
                    color = colors.surface.copy(alpha = 0.85f),
                    style = Stroke(5.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = outPath,
                    color = colors.primary,
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash)
                )

                if (isRoundTrip && splitIndex < points.lastIndex) {
                    val backDash = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 8.dp.toPx()), 6.dp.toPx())
                    val backPath = Path().apply {
                        for (i in splitIndex..points.lastIndex) {
                            val pt = points[i]
                            if (i == splitIndex) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                        }
                    }
                    drawPath(
                        path = backPath,
                        color = iOSOrange.copy(alpha = 0.9f),
                        style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = backDash)
                    )
                }

                // Intermediate & turnaround markers first so start/end ring remains legible on top.
                for (i in 1 until points.lastIndex) {
                    val radius = if (i == roundTurn) 7.dp.toPx() else 5.dp.toPx()
                    drawCircle(colors.surface, radius + 2.5.dp.toPx(), points[i])
                    drawCircle(iOSOrange, radius, points[i])
                }
                if (isRoundTrip) {
                    drawCircle(colors.surface, 10.dp.toPx(), points.first())
                    drawCircle(iOSRed, 8.dp.toPx(), points.first(), style = Stroke(2.dp.toPx()))
                    drawCircle(iOSGreen, 5.dp.toPx(), points.first())
                } else {
                    drawCircle(colors.surface, 8.5.dp.toPx(), points.first())
                    drawCircle(iOSGreen, 6.dp.toPx(), points.first())
                    drawCircle(colors.surface, 8.5.dp.toPx(), points.last())
                    drawCircle(iOSRed, 6.dp.toPx(), points.last())
                }
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            shape = RoutePillShape,
            color = colors.surface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
        ) {
            Text(
                text = "Preview · straight-line",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        Surface(
            onClick = onOpenMap,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            shape = CircleShape,
            color = colors.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Outlined.Map, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                Text("Full map", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}
