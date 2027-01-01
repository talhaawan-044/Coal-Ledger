package com.example.awancoalledger.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.awancoalledger.R
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.*

// Web Mercator coordinates in fractions of the globe. Keep doubles until subtracting
// the camera centre so that zooming in on a depot does not move its marker.
internal data class WorldPoint(val x: Double, val y: Double) {
    fun geo() = GeoPoint(Math.toDegrees(atan(sinh(PI * (1 - 2 * y)))), 360 * x - 180)
}

internal fun world(lat: Double, lon: Double) = WorldPoint(
    (lon + 180) / 360, (1 - asinh(tan(Math.toRadians(lat.coerceIn(-85.0511, 85.0511)))) / PI) / 2
)

internal data class MapCamera(val center: WorldPoint, val zoom: Double) {
    fun scale(tilePixels: Float) = tilePixels * 2.0.pow(zoom)

    fun transform(anchor: Offset, pan: Offset, factor: Float, tilePixels: Float): MapCamera {
        val next = copy(zoom = (zoom + log2(factor.toDouble())).coerceIn(3.0, 18.0))
        val oldScale = scale(tilePixels)
        val newScale = next.scale(tilePixels)
        fun axis(c: Double, a: Float, p: Float) = (c + a / oldScale - (a + p) / newScale).coerceIn(0.0, 1.0)
        return next.copy(center = WorldPoint(axis(center.x, anchor.x, pan.x), axis(center.y, anchor.y, pan.y)))
    }
}

internal fun fitTrip(points: List<WorldPoint>, size: IntSize, tilePixels: Float): MapCamera {
    if (points.isEmpty()) return MapCamera(world(30.4, 69.4), 4.5)
    val left = points.minOf { it.x }
    val right = points.maxOf { it.x }
    val top = points.minOf { it.y }
    val bottom = points.maxOf { it.y }
    val scale = min(size.width / max(right - left, 1e-8), size.height / max(bottom - top, 1e-8))
    return MapCamera(WorldPoint((left + right) / 2, (top + bottom) / 2),
        log2(0.74 * scale / tilePixels).coerceIn(3.0, 15.0))
}

internal fun <K, V> retainVisibleTiles(loaded: MutableMap<K, V>, failed: MutableMap<K, Boolean>, visible: Set<K>) {
    // Only the bounded LRU should keep bitmaps outside the current viewport.
    loaded.keys.retainAll(visible)
    failed.keys.retainAll(visible)
}

private data class Tile(val z: Int, val x: Int, val y: Int)
private object MapTiles {
    private val permits = Semaphore(2)
    private val memoryCache = LruCache<Tile, ImageBitmap>(128)
    private var client: OkHttpClient? = null

    @Synchronized
    private fun client(context: Context) = client ?: OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "osm-tiles"), 96L * 1024 * 1024))
        .callTimeout(10, TimeUnit.SECONDS)
        .build().also { client = it }

    fun cached(tile: Tile): ImageBitmap? = memoryCache.get(tile)

    suspend fun load(context: Context, tile: Tile): ImageBitmap? {
        memoryCache.get(tile)?.let { return it }
        return permits.withPermit {
            memoryCache.get(tile)?.let { return@withPermit it }
            val request = Request.Builder()
                .url("https://tile.openstreetmap.org/${tile.z}/${tile.x}/${tile.y}.png")
                .header("User-Agent", TRIP_USER_AGENT)
                .build()
            val bytes = suspendCancellableCoroutine<ByteArray?> { cont ->
                val call = client(context).newCall(request)
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val data = try {
                            response.use { res -> if (res.isSuccessful) res.body?.bytes() else null }
                        } catch (_: IOException) {
                            null
                        }
                        if (cont.isActive) cont.resume(data)
                    }
                })
            } ?: return@withPermit null
            withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }?.also { memoryCache.put(tile, it) }
        }
    }
}

@Composable
private fun TileLayer(camera: MapCamera, size: IntSize, tilePixels: Float) {
    val context = LocalContext.current.applicationContext
    val zoom = floor(camera.zoom).toInt()
    val count = 1 shl zoom
    val side = camera.scale(tilePixels) / count
    val x0 = camera.center.x * count - size.width / (2 * side)
    val y0 = camera.center.y * count - size.height / (2 * side)
    val minX = max(0, floor(x0).toInt())
    val maxX = min(count, ceil(x0 + size.width / side).toInt())
    val minY = max(0, floor(y0).toInt())
    val maxY = min(count, ceil(y0 + size.height / side).toInt())
    val visible = remember(zoom, minX, maxX, minY, maxY) {
        buildList {
            for (x in minX until maxX) {
                for (y in minY until maxY) {
                    add(Tile(zoom, x, y))
                }
            }
        }
    }
    var retry by remember { mutableIntStateOf(0) }
    val loaded = remember { mutableStateMapOf<Tile, ImageBitmap>() }
    val failed = remember { mutableStateMapOf<Tile, Boolean>() }

    LaunchedEffect(visible, retry) {
        retainVisibleTiles(loaded, failed, visible.toSet())
        val missing = visible.filter { tile ->
            MapTiles.cached(tile)?.let {
                loaded[tile] = it
                failed.remove(tile)
                return@filter false
            }
            !loaded.containsKey(tile) || failed[tile] == true
        }
        if (missing.isEmpty()) return@LaunchedEffect
        delay(120) // Skip tiles that leave the viewport during a fast pan/zoom gesture.
        missing.forEach { tile ->
            launch {
                failed.remove(tile)
                val bitmap = MapTiles.load(context, tile)
                if (bitmap != null) {
                    loaded[tile] = bitmap
                } else {
                    failed[tile] = true
                }
            }
        }
    }

    val hasFailure = visible.any { failed[it] == true && !loaded.containsKey(it) }
    Canvas(Modifier.fillMaxSize()) {
        visible.forEach { tile ->
            val bitmap = loaded[tile] ?: MapTiles.cached(tile) ?: return@forEach
            val left = (tile.x - x0) * side
            val top = (tile.y - y0) * side
            drawImage(
                bitmap,
                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(
                    (left + side).roundToInt() - left.roundToInt(),
                    (top + side).roundToInt() - top.roundToInt()
                )
            )
        }
    }
    if (hasFailure) {
        Surface(
            onClick = { retry++ },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.padding(10.dp)
        ) {
            Text(
                "Map tiles unavailable · Retry",
                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun TripMap(
    draft: TripDraft,
    onDismiss: () -> Unit,
    onSaveFavorite: ((PlacePoint) -> Unit)? = null,
    previewStops: List<PlacePoint> = emptyList(),
    previewTurn: Int? = null
) {
    val parentComposition = rememberCompositionContext()
    val currentDraft by rememberUpdatedState(draft)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnSaveFavorite by rememberUpdatedState(onSaveFavorite)
    val currentPreviewStops by rememberUpdatedState(previewStops)
    val currentPreviewTurn by rememberUpdatedState(previewTurn)
    val hostContext = LocalContext.current
    val hostView = LocalView.current

    // Use a non-floating ComponentDialog (windowIsFloating=false) so Android never offsets
    // the dialog below the status bar and clips the bottom pin card off-screen.
    DisposableEffect(hostContext, hostView, parentComposition) {
        val dialog = ComponentDialog(hostContext, R.style.Theme_AwanCoalLedger_FullScreenDialog).apply {
            setCancelable(true)
            setCanceledOnTouchOutside(false)
            setOnDismissListener { currentOnDismiss() }
            window?.let { win ->
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                win.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    win.attributes = win.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                WindowCompat.setDecorFitsSystemWindows(win, false)
            }
            val composeView = ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setParentCompositionContext(parentComposition)
                setContent {
                    val isLightBg = MaterialTheme.colorScheme.background.luminance() > 0.5f
                    SideEffect {
                        window?.let { win ->
                            WindowCompat.getInsetsController(win, win.decorView).apply {
                                isAppearanceLightStatusBars = isLightBg
                                isAppearanceLightNavigationBars = isLightBg
                            }
                        }
                    }
                    TripMapContent(
                        draft = currentDraft,
                        onDismiss = { dismiss() },
                        onSaveFavorite = currentOnSaveFavorite,
                        previewStops = currentPreviewStops,
                        previewTurn = currentPreviewTurn
                    )
                }
            }
            setContentView(
                composeView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        dialog.show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}

@Composable
private fun TripMapContent(
    draft: TripDraft,
    onDismiss: () -> Unit,
    onSaveFavorite: ((PlacePoint) -> Unit)? = null,
    previewStops: List<PlacePoint> = emptyList(),
    previewTurn: Int? = null
) {
    val routes = draft.availableRoutes
    val lines = remember(routes) { routes.map { route -> route.geometry.map { world(it.lat, it.lon) } } }
    val start = draft.origin?.let { world(it.lat, it.lon) }
    val via = draft.viaPoint?.let { world(it.lat, it.lon) }
    val end = draft.destination?.let { world(it.lat, it.lon) }
    val previewWorld = remember(previewStops) { previewStops.map { world(it.lat, it.lon) } }
    val hasPreview = lines.isEmpty() && previewWorld.size >= 2
    val selected = draft.selectedRouteIndex
    var pin by remember { mutableStateOf<PlacePoint?>(null) }
    val links = LocalUriHandler.current
    val linksContext = LocalContext.current
    val haptics = LocalHapticFeedback.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .imePadding()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Trip map",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onDismiss) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }
            var size by remember { mutableStateOf(IntSize.Zero) }
            val tilePixels = with(androidx.compose.ui.platform.LocalDensity.current) { 256.dp.toPx() }
            val intermediate = draft.imported?.itinerary?.intermediate.orEmpty().map { world(it.lat, it.lon) }
            val fit = remember(lines, start, via, end, intermediate, previewWorld, size, tilePixels) {
                fitTrip(lines.flatten() + intermediate + previewWorld + listOfNotNull(start, via, end), size, tilePixels)
            }
            var camera by remember(fit) { mutableStateOf(fit) }
            val center = Offset(size.width / 2f, size.height / 2f)
            fun pixel(point: WorldPoint) = center + Offset(
                ((point.x - camera.center.x) * camera.scale(tilePixels)).toFloat(),
                ((point.y - camera.center.y) * camera.scale(tilePixels)).toFloat()
            )
            fun adjust(anchor: Offset, factor: Float, pan: Offset = Offset.Zero) {
                camera = camera.transform(anchor - center, pan, factor, tilePixels)
            }
            val colors = MaterialTheme.colorScheme
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(colors.surfaceVariant)
                .onSizeChanged { size = it }
                .pointerInput(fit) { detectTransformGestures { anchor, pan, zoom, _ -> adjust(anchor, zoom, pan) } }
                .pointerInput(fit, lines) {
                    detectTapGestures(
                        onDoubleTap = { adjust(it, 2f) },
                        onLongPress = if (draft.imported != null || previewStops.isNotEmpty()) null else { tap ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val p = camera.transform(Offset.Zero, center - tap, 1f, tilePixels).center.geo()
                            val label = String.format(Locale.US, "%.6f, %.6f", p.lat, p.lon)
                            pin = coordinatePlace(label)
                            if (pin == null) android.widget.Toast.makeText(
                                linksContext, "Choose a point in Pakistan", android.widget.Toast.LENGTH_SHORT
                            ).show()
                        },
                        onTap = { tap ->
                            var best = 18.dp.toPx()
                            var nearest: Int? = null
                            lines.forEachIndexed { index, line ->
                                for (j in 1 until line.size) {
                                    val distance = distanceToLine(tap, pixel(line[j - 1]), pixel(line[j]))
                                    if (distance < best) { best = distance; nearest = index }
                                }
                            }
                            nearest?.let {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                draft.selectRouteOption(it)
                            }
                        })
                }) {
                if (size.width > 0 && size.height > 0) TileLayer(camera, size, tilePixels)
                val activeLineColor = colors.primary
                val inactiveLineColor = colors.onSurfaceVariant.copy(alpha = 0.78f)
                Canvas(Modifier.fillMaxSize()) {
                    for (index in lines.indices.sortedBy { it == selected }) {
                        val path = Path()
                        lines[index].forEachIndexed { j, point ->
                            val pos = pixel(point)
                            if (j == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
                        }
                        val width = if (index == selected) 5.dp else 3.dp
                        drawPath(path, Color.White, style = Stroke((width + 2.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(
                            path,
                            if (index == selected) activeLineColor else inactiveLineColor,
                            style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    fun marker(point: WorldPoint?, color: Color) {
                        if (point == null) return
                        drawCircle(Color.White, 9.dp.toPx(), pixel(point))
                        drawCircle(color, 6.dp.toPx(), pixel(point))
                    }
                    if (hasPreview) {
                        val roundTurn = previewTurn?.takeIf { it in 1 until previewWorld.lastIndex }
                        val isRoundPreview = roundTurn != null && previewStops.first().at(previewStops.last())
                        val splitIndex = roundTurn ?: previewWorld.lastIndex
                        val outDash = PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 8.dp.toPx()), 0f)
                        val outPath = Path().apply {
                            for (j in 0..splitIndex.coerceAtMost(previewWorld.lastIndex)) {
                                val pos = pixel(previewWorld[j])
                                if (j == 0) moveTo(pos.x, pos.y) else lineTo(pos.x, pos.y)
                            }
                        }
                        drawPath(outPath, Color.White, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(outPath, activeLineColor, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = outDash))
                        if (isRoundPreview && splitIndex < previewWorld.lastIndex) {
                            val backDash = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 9.dp.toPx()), 6.dp.toPx())
                            val backPath = Path().apply {
                                for (j in splitIndex..previewWorld.lastIndex) {
                                    val pos = pixel(previewWorld[j])
                                    if (j == splitIndex) moveTo(pos.x, pos.y) else lineTo(pos.x, pos.y)
                                }
                            }
                            drawPath(backPath, iOSOrange, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = backDash))
                        }
                        for (j in 1 until previewWorld.lastIndex) {
                            marker(previewWorld[j], iOSOrange)
                        }
                        if (isRoundPreview) {
                            val pos = pixel(previewWorld.first())
                            drawCircle(Color.White, 10.dp.toPx(), pos)
                            drawCircle(iOSRed, 8.dp.toPx(), pos, style = Stroke(2.dp.toPx()))
                            drawCircle(iOSGreen, 5.dp.toPx(), pos)
                        } else {
                            marker(previewWorld.first(), iOSGreen)
                            marker(previewWorld.last(), iOSRed)
                        }
                    } else {
                        marker(start, iOSGreen)
                        marker(end, iOSRed)
                        marker(via, iOSOrange)
                        intermediate.forEach { marker(it, iOSOrange) }
                    }
                    marker(pin?.let { world(it.lat, it.lon) }, activeLineColor)
                }
                Column(
                    Modifier.align(Alignment.CenterEnd).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val controlColor = colors.surface.copy(alpha = 0.94f)
                    val controlBorder = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
                    Surface(
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); adjust(center, 2f) },
                        shape = CircleShape,
                        color = controlColor,
                        border = controlBorder
                    ) { Icon(Icons.Outlined.Add, "Zoom in", Modifier.padding(10.dp).size(20.dp), tint = colors.onSurface) }
                    Surface(
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); adjust(center, 0.5f) },
                        shape = CircleShape,
                        color = controlColor,
                        border = controlBorder
                    ) { Icon(Icons.Outlined.Remove, "Zoom out", Modifier.padding(10.dp).size(20.dp), tint = colors.onSurface) }
                    Surface(
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); camera = fit },
                        shape = CircleShape,
                        color = controlColor,
                        border = controlBorder
                    ) { Icon(Icons.Outlined.CenterFocusStrong, "Fit route", Modifier.padding(10.dp).size(20.dp), tint = colors.primary) }
                }

                // Bottom overlay keeps attribution + pin/route controls strictly inside the safe viewport
                // without shrinking or re-centering the map when a pin is dropped.
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 10.dp),
                        color = colors.surface.copy(alpha = 0.9f)
                    ) {
                        Text(
                            "© OpenStreetMap contributors",
                            Modifier.clickable {
                                links.openUri("https://www.openstreetmap.org/copyright")
                            }.padding(horizontal = 8.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }

                    val point = pin
                    if (point != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = colors.surface.copy(alpha = 0.98f),
                            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Pin · ${point.title}",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (onSaveFavorite != null) {
                                        TextButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSaveFavorite(point)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Icon(Icons.Outlined.StarOutline, null, Modifier.size(16.dp), tint = iOSOrange)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save", color = iOSOrange, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val actionMod = Modifier.weight(1f)
                                    TextButton(
                                        onClick = { draft.selectOrigin(point); pin = null },
                                        modifier = actionMod,
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) { Text("From", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                                    TextButton(
                                        onClick = { draft.showVia = true; draft.selectVia(point); pin = null },
                                        modifier = actionMod,
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) { Text("Stop", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                                    TextButton(
                                        onClick = { draft.selectDestination(point); pin = null },
                                        modifier = actionMod,
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) { Text("To", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                                    TextButton(
                                        onClick = { pin = null },
                                        modifier = actionMod,
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) { Text("Cancel", maxLines = 1) }
                                }
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.background
                        ) {
                            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                                Text(
                                    when {
                                        draft.request != null -> "Finding routes…"
                                        hasPreview -> "Stop preview · straight lines only (not road distance)"
                                        else -> "Long press to set a place · Tap a line to select"
                                    },
                                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (routes.isNotEmpty()) Row(
                                    Modifier.horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    routes.forEachIndexed { i, route ->
                                        val km = route.totalKm(draft.isRoundTrip)
                                        CategoryFilterChip(
                                            "${route.viaLabel.ifBlank { "Route ${i + 1}" }} · ${formatTripKm(km)} km",
                                            i == selected
                                        ) { draft.selectRouteOption(i) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
