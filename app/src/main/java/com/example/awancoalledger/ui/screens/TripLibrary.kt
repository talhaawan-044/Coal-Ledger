package com.example.awancoalledger.ui.screens

import android.util.AtomicFile
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.components.LiquidSegmentedControl
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

private fun sameCoordinates(a: PlacePoint, b: PlacePoint, toleranceDeg: Double = 1e-3): Boolean =
    abs(a.lat - b.lat) <= toleranceDeg && abs(a.lon - b.lon) <= toleranceDeg

private fun sameOptionalCoordinates(a: PlacePoint?, b: PlacePoint?): Boolean = when {
    a == null && b == null -> true
    a != null && b != null -> sameCoordinates(a, b)
    else -> false
}

internal data class OfflineRoute(
    val start: PlacePoint, val end: PlacePoint, val via: PlacePoint?,
    val vehicleType: String, val avoid: Boolean, val roundTrip: Boolean,
    val route: RouteEstimate, val savedAt: Long = System.currentTimeMillis(),
    val itinerary: Itinerary? = null
) {
    val totalKm get() = route.totalKm(roundTrip)

    fun samePath(other: OfflineRoute) = if (itinerary != null || other.itinerary != null)
        savedRouteSyncId(this) == savedRouteSyncId(other)
    else
        sameCoordinates(start, other.start) && sameCoordinates(end, other.end) &&
            sameOptionalCoordinates(via, other.via) && vehicleType == other.vehicleType &&
            avoid == other.avoid && roundTrip == other.roundTrip && route.sameAlternative(other.route)

    fun exactCoordinates(request: RouteRequest) =
        sameCoordinates(start, request.start, 0.0) && sameCoordinates(end, request.end, 0.0) &&
            (if (via == null || request.via == null) via == request.via else sameCoordinates(via, request.via, 0.0))

    fun matches(request: RouteRequest, type: String) =
        itinerary == null && vehicleType == type && sameCoordinates(start, request.start) &&
            sameCoordinates(end, request.end) && sameOptionalCoordinates(via, request.via) &&
            avoid == request.avoidMotorways && !(avoid && route.isMotorway == true)
}

internal data class TripLibrary(
    val places: List<PlacePoint> = emptyList(),
    val routes: List<OfflineRoute> = emptyList(),
    val placeUpdated: Map<String, Long>? = null,
    val routeUpdated: Map<String, Long>? = null,
    val deletedPlaces: Map<String, Long>? = null,
    val deletedRoutes: Map<String, Long>? = null
) {
    fun fallback(request: RouteRequest, type: String): OfflineRoute? {
        val candidates = routes.filter { it.matches(request, type) }
        return candidates.firstOrNull { it.exactCoordinates(request) } ?: candidates.firstOrNull()
    }

    fun isFavorite(point: PlacePoint): Boolean =
        places.any { abs(it.lat - point.lat) <= 1e-4 && abs(it.lon - point.lon) <= 1e-4 }

    fun withRoute(route: OfflineRoute) = copy(routes = listOf(route) + routes.filterNot { it.samePath(route) })

    fun withoutRoute(route: OfflineRoute) = copy(routes = routes.filterNot { it.samePath(route) })

    fun withPlace(place: PlacePoint) = copy(places = listOf(place) +
        places.filterNot { abs(it.lat - place.lat) <= 1e-5 && abs(it.lon - place.lon) <= 1e-5 })

    fun withoutPlace(place: PlacePoint) = copy(places = places.filterNot {
        abs(it.lat - place.lat) <= 1e-4 && abs(it.lon - place.lon) <= 1e-4
    })

    fun matches(query: String): List<PlacePoint> {
        val q = query.trim()
        val combined = dedupePlaces(places + routes.flatMap { it.itinerary?.points ?: listOfNotNull(it.start, it.via, it.end) }, 1e-4)
        if (q.isEmpty()) return combined.take(6)
        return combined.mapNotNull { place ->
            placeMatchScore(q, place.title, place.subtitle)?.let { score ->
                // Prefer explicit favorites over endpoints derived from saved routes.
                val favBoost = if (isFavorite(place)) 0 else 1
                Triple(score, favBoost, place)
            }
        }
            .sortedWith(compareBy({ it.first }, { it.second }, { it.third.title.length }))
            .map { it.third }
            .take(5)
    }
}

internal fun tripLibraryStore(
    context: android.content.Context,
    ownerOverride: String? = null
): TripLibraryStore {
    val appContext = context.applicationContext
    val owner = ownerOverride ?: FirebaseAuth.getInstance().currentUser?.uid ?: "local"
    val name = android.net.Uri.encode(owner)
    val shouldSync = owner != "local"
    return TripLibraryStore(
        file = AtomicFile(File(appContext.noBackupFilesDir, "trip-library-$name.json")),
        onLocalChange = if (shouldSync) {
            { collection, syncId -> enqueueTripLibrarySync(appContext, owner, collection, syncId) }
        } else {
            { _, _ -> }
        }
    )
}

internal suspend fun saveSharedFavoritePlace(context: android.content.Context, place: PlacePoint) {
    tripLibraryStore(context).access { it.withPlace(place) }
}

// Offline locations are account-scoped, excluded from Android backups, and synced per-item to Firestore when signed in.
internal class TripLibraryStore(
    private val file: AtomicFile,
    private val onLocalChange: (collection: String, syncId: String) -> Unit = { _, _ -> }
) {
    private val gson = Gson()
    companion object {
        private val lock = Mutex()
        private val _version = MutableStateFlow(0L)
        val version: StateFlow<Long> = _version.asStateFlow()
    }

    private fun readUnsafe(): TripLibrary = try {
        file.openRead().bufferedReader().use { gson.fromJson(it, TripLibrary::class.java) }
            ?: TripLibrary()
    } catch (_: FileNotFoundException) { TripLibrary() }

    private fun writeUnsafe(updated: TripLibrary) {
        val stream = file.startWrite()
        try {
            stream.write(gson.toJson(updated).toByteArray())
            file.finishWrite(stream)
        } catch (err: Exception) {
            file.failWrite(stream)
            throw err
        }
        _version.value += 1L
    }

    suspend fun access(change: ((TripLibrary) -> TripLibrary)? = null): TripLibrary = withContext(Dispatchers.IO) {
        val diff = lock.withLock {
            val old = readUnsafe()
            if (change == null) return@withContext old
            val next = change(old)
            val computed = recordTripLibraryDiff(old, next, System.currentTimeMillis())
            writeUnsafe(computed.updated)
            computed
        }
        diff.changedPlaceIds.forEach { onLocalChange(SAVED_PLACES_COLLECTION, it) }
        diff.changedRouteIds.forEach { onLocalChange(SAVED_ROUTES_COLLECTION, it) }
        diff.updated
    }

    /** Applies a remote Firestore change without re-enqueuing an upload. */
    suspend fun applyRemote(transform: (TripLibrary) -> TripLibrary?): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val old = readUnsafe()
            val updated = transform(old) ?: return@withLock false
            writeUnsafe(updated)
            true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripPlacesCard(
    draft: TripDraft,
    vehicleType: String,
    average: Double,
    price: Double?,
    onLibrary: (TripLibrary) -> Unit,
    onPicked: () -> Unit,
    saveFavoriteRequest: PlacePoint? = null,
    onSaveFavoriteHandled: () -> Unit = {},
    editImportedRequest: Boolean = false,
    onEditImportedHandled: () -> Unit = {},
    onPastTrips: (() -> Unit)?,
    places: @Composable () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val owner = FirebaseAuth.getInstance().currentUser?.uid ?: "local"
    val store = remember(context, owner) { tripLibraryStore(context, owner) }
    val draftStore = remember(context, owner) { RouteImportStore(context, owner) }
    val storeVersion by TripLibraryStore.version.collectAsState()
    val draftVersion by RouteImportStore.version.collectAsState()
    var library by remember(store) { mutableStateOf(TripLibrary()) }
    var draftCount by remember(draftStore) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf<ImportDraft?>(null) }
    fun importRoute() {
        open = false
        onPicked()
        importing = ImportDraft(vehicle = vehicleType, avoid = draft.avoidMotorways, budget = draft.budget())
    }
    fun editImportedRoute() {
        val imported = draft.imported ?: return
        open = false
        onPicked()
        importing = ImportDraft(
            stops = imported.itinerary!!.points.map(ImportStop::from),
            turn = imported.itinerary.turn.takeIf { imported.roundTrip },
            vehicle = vehicleType,
            avoid = imported.avoid,
            estimate = imported.route,
            budget = draft.budget()
        )
    }
    LaunchedEffect(draftStore, draftVersion, importing) {
        draftCount = try {
            draftStore.access().size
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }
    LaunchedEffect(editImportedRequest) {
        if (editImportedRequest) {
            editImportedRoute()
            onEditImportedHandled()
        }
    }
    importing?.let { incoming ->
        RouteImportDialog(incoming, { importing = null }, vehicleType, { route ->
            draft.acceptImport(route, vehicleType)
            importing = null
        }, average, price)
    }
    var map by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<PlacePoint?>(null) }
    var name by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) } // 0 = Places, 1 = Routes

    suspend fun update(toast: String? = null, change: ((TripLibrary) -> TripLibrary)? = null) {
        try {
            library = store.access(change)
            onLibrary(library)
            if (change != null && toast != null) {
                Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toast.makeText(context, "Could not access the offline library", Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(store, storeVersion) { update() }

    LaunchedEffect(saveFavoriteRequest) {
        if (saveFavoriteRequest != null) {
            adding = saveFavoriteRequest
            name = saveFavoriteRequest.title.takeUnless { it.matches(Regex("""^-?\d+\.\d+,\s*-?\d+\.\d+$""")) }.orEmpty()
            onSaveFavoriteHandled()
        }
    }

    val current = remember(draft.availableRoutes, draft.selectedRouteIndex, draft.isRoundTrip, draft.imported, vehicleType) {
        draft.offlineRoute(vehicleType)
    }
    val totalSaved = library.places.size + library.routes.size
    val colors = MaterialTheme.colorScheme

    Surface(shape = RoundedCornerShape(24.dp), color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            TripMapBanner(draft) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPicked()
                map = true
            }
            val imported = draft.imported
            if (imported == null) places() else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        imported.itinerary!!.points.joinToString(" → ") { it.title },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = ::editImportedRoute,
                            shape = RoutePillShape,
                            color = colors.primary.copy(alpha = 0.12f),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Outlined.Edit, null, Modifier.size(15.dp), tint = colors.primary)
                                Text(
                                    "Edit imported stops",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary
                                )
                            }
                        }
                        Surface(
                            onClick = { draft.clearImported() },
                            shape = RoutePillShape,
                            color = colors.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            IosFormDivider(16.dp)
            ImportRouteActionRow(
                draftCount = draftCount,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    importRoute()
                },
                wrappedInCard = false
            )
            IosFormDivider(0.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!draft.showVia && imported == null) {
                    TripShortcut(Icons.Outlined.AddCircleOutline, "Add stop") {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPicked()
                        draft.showVia = true
                    }
                }
                TripShortcut(Icons.Outlined.StarOutline, if (totalSaved == 0) "Saved" else "Saved ($totalSaved)") {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPicked()
                    search = ""
                    tab = if (library.places.isEmpty() && library.routes.isNotEmpty()) 1 else 0
                    open = true
                }
                if (onPastTrips != null) TripShortcut(Icons.Outlined.History, "Past trips", onPastTrips)
            }
            if (current != null) {
                val saved = library.routes.any { it.samePath(current) }
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val route = current.copy(savedAt = System.currentTimeMillis())
                        scope.launch {
                            update(if (saved) "Offline route updated" else "Saved for offline use") {
                                it.withRoute(route)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (saved) iOSGreen.copy(alpha = 0.12f) else colors.primary.copy(alpha = 0.11f)
                ) {
                    Row(
                        Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            if (saved) Icons.Outlined.CheckCircle else Icons.Outlined.Download,
                            null,
                            Modifier.size(16.dp),
                            tint = if (saved) iOSGreen else colors.primary
                        )
                        Text(
                            if (saved) "Saved offline" else "Save offline",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (saved) iOSGreen else colors.primary
                        )
                    }
                }
            }
        }
    }

    if (map) {
        TripMap(
            draft = draft,
            onDismiss = { map = false },
            onSaveFavorite = { pin ->
                adding = pin
                name = ""
            }
        )
    }

    if (open) {
        ModalBottomSheet(
            onDismissRequest = { open = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.background
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (tab == 1) {
                    ImportRouteActionRow(
                        draftCount = draftCount,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            importRoute()
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Saved places & routes",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        onClick = { open = false },
                        shape = CircleShape,
                        color = colors.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Close, "Close", Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                }

                LiquidSegmentedControl(
                    options = listOf(
                        "Places (${library.places.size})",
                        "Offline routes (${library.routes.size})"
                    ),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    height = 40.dp
                )

                // Clean iOS search pill
                Surface(shape = RoundedCornerShape(14.dp), color = colors.surface) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (search.isEmpty()) {
                                Text(
                                    if (tab == 0) "Search saved places" else "Search offline routes",
                                    fontSize = 15.sp,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                            BasicTextField(
                                value = search,
                                onValueChange = { search = it },
                                singleLine = true,
                                textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
                                cursorBrush = SolidColor(colors.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }, modifier = Modifier.size(22.dp)) {
                                Icon(Icons.Outlined.Close, "Clear search", Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                }

                val filteredPlaces = remember(library.places, search) {
                    if (search.isBlank()) library.places
                    else library.places.filter { placeMatchScore(search, it.title, it.subtitle) != null }
                }
                val filteredRoutes = remember(library.routes, search) {
                    if (search.isBlank()) library.routes
                    else library.routes.filter {
                        listOfNotNull(it.start.title, it.end.title, it.via?.title, it.route.viaLabel, it.itinerary?.points?.joinToString { p -> p.title })
                            .any { label -> label.contains(search.trim(), true) }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).nestedScroll(BlockSheetDismissScroll),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    if (tab == 0) {
                        if (filteredPlaces.isEmpty()) {
                            item {
                                Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IosIconBadge(Icons.Outlined.StarOutline, iOSOrange)
                                        Text(
                                            if (library.places.isEmpty()) "No favorite places yet" else "No matching places",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Tap the star on any From/To place, or drop a pin on the map to save a depot or gate.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant
                                        )
                                        TextButton(onClick = { open = false; map = true }) {
                                            Icon(Icons.Outlined.Map, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Open Map")
                                        }
                                    }
                                }
                            }
                        } else {
                            item {
                                Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                                    Column(Modifier.fillMaxWidth()) {
                                        filteredPlaces.forEachIndexed { idx, place ->
                                            Column(
                                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IosIconBadge(Icons.Outlined.Star, iOSOrange)
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            place.title,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (place.subtitle.isNotBlank()) {
                                                            Text(
                                                                place.subtitle,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = colors.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                    IconButton(
                                                        onClick = { adding = place; name = place.title },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(Icons.Outlined.Edit, "Rename favorite", Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch { update("Favorite removed") { it.withoutPlace(place) } }
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(Icons.Outlined.DeleteOutline, "Remove favorite", Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                                                    }
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    fun assign(action: () -> Unit) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        action()
                                                        onPicked()
                                                        open = false
                                                    }
                                                    LibraryActionPill("Use as From") { assign { draft.selectOrigin(place) } }
                                                    LibraryActionPill("Stop") { assign { draft.showVia = true; draft.selectVia(place) } }
                                                    LibraryActionPill("To") { assign { draft.selectDestination(place) } }
                                                }
                                            }
                                            if (idx < filteredPlaces.lastIndex) IosFormDivider()
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (filteredRoutes.isEmpty()) {
                            item {
                                Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IosIconBadge(Icons.Outlined.Download, colors.primary)
                                        Text(
                                            if (library.routes.isEmpty()) "No offline routes saved" else "No matching routes",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Pick a road route, then tap Save offline to reuse its line and km without internet.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredRoutes) { saved ->
                                val arrow = if (saved.roundTrip) "⇄" else "→"
                                val km = saved.totalKm
                                val matchesVehicle = saved.vehicleType == vehicleType
                                Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IosIconBadge(Icons.Outlined.Route, if (matchesVehicle) colors.primary else colors.onSurfaceVariant)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    "${saved.start.title} $arrow ${saved.end.title}",
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    listOfNotNull(
                                                        saved.itinerary?.points?.joinToString(" → ") { it.title } ?: saved.via?.title,
                                                        saved.route.viaLabel.takeIf(String::isNotBlank),
                                                        "${formatTripKm(km)} km",
                                                        saved.vehicleType,
                                                        DateFormat.getDateInstance().format(Date(saved.savedAt))
                                                    ).joinToString(" · "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch { update("Offline route deleted") { it.copy(routes = it.routes - saved) } }
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Outlined.DeleteOutline, "Delete offline route", Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LibraryActionPill(
                                                label = if (matchesVehicle) "Use route" else "Other vehicle (${saved.vehicleType})",
                                                highlighted = matchesVehicle,
                                                enabled = matchesVehicle
                                            ) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                draft.useOffline(saved, vehicleType)
                                                onPicked()
                                                open = false
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            "Available offline on this device and synced to your account when signed in. Background map tiles load from cache or internet.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }

    adding?.let { point ->
        AlertDialog(
            onDismissRequest = { adding = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = colors.surface,
            title = { Text("Name this favorite", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text("e.g. Main Yard, Mine Gate 2") },
                        label = { Text("Favorite name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (point.subtitle.isNotBlank()) {
                        Text(
                            point.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val place = point.copy(title = name.trim())
                        scope.launch { update("Saved to favorites") { it.withPlace(place) } }
                        adding = null
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton({ adding = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LibraryActionPill(
    label: String,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = when {
            !enabled -> colors.surfaceVariant.copy(alpha = 0.5f)
            highlighted -> colors.primary.copy(alpha = 0.12f)
            else -> colors.background
        }
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                highlighted -> colors.primary
                else -> colors.onSurface
            }
        )
    }
}
