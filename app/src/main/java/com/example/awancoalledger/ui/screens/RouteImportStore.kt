package com.example.awancoalledger.ui.screens

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import java.io.File
import java.io.FileNotFoundException
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun importOwner() = FirebaseAuth.getInstance().currentUser?.uid ?: "local"

internal data class ImportDraft(
    val id: String = UUID.randomUUID().toString(),
    val link: String = "",
    val stops: List<ImportStop> = emptyList(),
    val turn: Int? = null,
    val vehicle: String = "TRUCK",
    val avoid: Boolean = false,
    val estimate: RouteEstimate? = null,
    val budget: ImportBudget? = null
) {
    fun plan(): Itinerary? {
        val points = stops.map { it.point() ?: return null }
        return Itinerary(points, turn ?: points.lastIndex).takeIf { it.valid() }
    }

    fun route(): OfflineRoute? {
        val plan = plan() ?: return null
        val result = estimate ?: return null
        if (plan.round != (result.returnKm != null) || avoid && result.isMotorway == true ||
            !result.oneWayKm.isFinite() || result.oneWayKm <= 0 ||
            result.returnKm?.let { !it.isFinite() || it <= 0 } == true) return null
        return OfflineRoute(plan.points.first(), plan.points[plan.turn], plan.intermediate.singleOrNull(),
            vehicle, avoid, plan.round, result, itinerary = plan)
    }

    fun edit(next: List<ImportStop>): ImportDraft {
        val same = next.size == stops.size && next.indices.all { next[it].coordinates == stops[it].coordinates }
        return copy(stops = next, turn = if (same) turn else inferTurn(next), estimate = estimate.takeIf { same })
    }

    fun reversedJourney(): ImportDraft {
        if (stops.size < 2) return this
        val nextStops = stops.reversed()
        val nextTurn = turn?.takeIf { it in 1 until stops.lastIndex }?.let { stops.lastIndex - it }
        return copy(stops = nextStops, turn = nextTurn, estimate = null)
    }
}

// Drafts never enter TripLibrary, Android backups or the upload queue.
internal class RouteImportStore(context: Context, val owner: String) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "route-imports-${Uri.encode(owner)}.json"))
    companion object {
        private val lock = Mutex()
        private val gson = Gson()
        private val _version = MutableStateFlow(0L)
        val version: StateFlow<Long> = _version.asStateFlow()
    }

    suspend fun access(change: ((List<ImportDraft>) -> List<ImportDraft>)? = null) = withContext(Dispatchers.IO) {
        lock.withLock {
            check(owner == importOwner())
            val drafts = try {
                file.openRead().bufferedReader().use { gson.fromJson(it, Array<ImportDraft>::class.java).toList() }
            } catch (_: FileNotFoundException) { emptyList() }
            if (change == null) return@withLock drafts
            val next = change(drafts)
            val stream = file.startWrite()
            try {
                stream.write(gson.toJson(next).toByteArray())
                file.finishWrite(stream)
                _version.value += 1L
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
            next
        }
    }

    suspend fun put(draft: ImportDraft) = access { old -> listOf(draft) + old.filterNot { it.id == draft.id } }
    suspend fun remove(id: String) = access { old -> old.filterNot { it.id == id } }
}

internal enum class StopSuggestionSource {
    Favorite,
    UrlLabel,
    ExactDb,
    Nearby
}

internal data class StopNameSuggestion(
    val place: PlacePoint,
    val source: StopSuggestionSource,
    val distanceMeters: Int
) {
    val isExact: Boolean get() = source != StopSuggestionSource.Nearby
    val badge: String
        get() = when (source) {
            StopSuggestionSource.Favorite -> "Favorite"
            StopSuggestionSource.UrlLabel -> "From link"
            StopSuggestionSource.ExactDb -> "Exact"
            StopSuggestionSource.Nearby -> formatNearbyBadge(distanceMeters)
        }
}

internal fun formatNearbyBadge(distanceMeters: Int): String = when {
    distanceMeters >= 1000 -> "~%.1f km away".format(Locale.US, distanceMeters / 1000.0)
    distanceMeters <= 0 -> "~<1 m away"
    else -> "~$distanceMeters m away"
}

internal fun formatNearbySubtitle(distanceMeters: Int): String =
    "Nearby · ${formatNearbyBadge(distanceMeters)}"

internal fun rankStopSuggestions(
    point: PlacePoint,
    favorites: List<PlacePoint>,
    seeds: List<PlacePoint>,
    dbMatches: List<PlacePoint>,
    urlLabel: String? = null
): List<StopNameSuggestion> {
    val seen = LinkedHashMap<String, StopNameSuggestion>()
    fun add(candidate: PlacePoint, source: StopSuggestionSource) {
        val cleanTitle = candidate.title.trim()
        if (cleanTitle.isEmpty()) return
        val key = cleanTitle.lowercase(Locale.US)
        if (seen.containsKey(key)) return
        val exact = source != StopSuggestionSource.Nearby
        val meters = if (exact) 0 else (1000 * haversineKm(point, candidate)).roundToInt()
        val subtitle = if (exact) candidate.subtitle else formatNearbySubtitle(meters)
        seen[key] = StopNameSuggestion(
            place = point.copy(title = cleanTitle, subtitle = subtitle),
            source = source,
            distanceMeters = meters
        )
    }
    favorites.filter { it.at(point) }.forEach { add(it, StopSuggestionSource.Favorite) }
    urlLabel?.trim()?.takeIf { it.isNotEmpty() }?.let {
        add(point.copy(title = it, subtitle = "From Google Maps link"), StopSuggestionSource.UrlLabel)
    }
    seeds.filter { it.at(point) }.forEach { add(it, StopSuggestionSource.ExactDb) }
    dbMatches.filter { it.at(point) }.forEach { add(it, StopSuggestionSource.ExactDb) }
    dbMatches.filterNot { it.at(point) }
        .sortedBy { haversineKm(point, it) }
        .forEach { add(it, StopSuggestionSource.Nearby) }
    return seen.values.toList()
}

internal suspend fun suggestRankedStops(
    context: Context,
    stops: List<ImportStop>,
    favorites: List<PlacePoint>
): List<List<StopNameSuggestion>> = withContext(Dispatchers.IO) {
    val cache = mutableMapOf<Pair<Double, Double>, List<StopNameSuggestion>>()
    stops.map { stop ->
        val p = stop.point() ?: return@map emptyList()
        val urlLabel = stop.name.trim().takeIf {
            it.isNotEmpty() && stop.hint.isBlank()
        }
        val base = cache.getOrPut(p.lat to p.lon) {
            val seeds = pakistanPlaceSeeds.filter { it.lat == p.lat && it.lon == p.lon }
                .map { PlacePoint(it.title, it.subtitle, p.lat, p.lon) }
            rankStopSuggestions(
                point = p,
                favorites = favorites,
                seeds = seeds,
                dbMatches = PakistanPlacesDb.nearby(context, p)
            )
        }
        if (urlLabel == null || base.any { it.place.title.equals(urlLabel, ignoreCase = true) }) {
            base
        } else {
            val inserted = StopNameSuggestion(
                place = p.copy(title = urlLabel, subtitle = "From Google Maps link"),
                source = StopSuggestionSource.UrlLabel,
                distanceMeters = 0
            )
            val favs = base.filter { it.source == StopSuggestionSource.Favorite }
            val rest = base.filterNot { it.source == StopSuggestionSource.Favorite }
            favs + inserted + rest
        }
    }
}

internal suspend fun suggestStops(context: Context, stops: List<ImportStop>, favorites: List<PlacePoint>) =
    suggestRankedStops(context, stops, favorites).map { list -> list.map { it.place } }

// Store editable fields, including unfinished amounts, separately from synchronized roads.
internal data class ImportBudget(
    val outward: String, val returning: String, val tonnes: String, val price: String,
    val enabled: Boolean, val actual: String, val tolls: String, val driver: String,
    val handling: String, val other: String, val revenue: String
) {
    fun applyTo(trip: TripDraft) {
        trip.fuelInputs.outward = outward
        trip.fuelInputs.returning = returning
        trip.fuelInputs.tonnes = tonnes
        with(trip.transport) {
            enabled = this@ImportBudget.enabled
            actualFuel = actual
            tolls = this@ImportBudget.tolls
            driver = this@ImportBudget.driver
            handling = this@ImportBudget.handling
            other = this@ImportBudget.other
            revenue = this@ImportBudget.revenue
            importPrice = this@ImportBudget.price
        }
    }
}

internal fun TripDraft.budget() = with(transport) {
    ImportBudget(fuelInputs.outward, fuelInputs.returning, fuelInputs.tonnes, importPrice,
        enabled, actualFuel, tolls, driver, handling, other, revenue)
}

internal fun TripDraft.acceptImport(draft: ImportDraft, vehicle: String) {
    if (draft.vehicle != vehicle) return
    val route = draft.route() ?: return
    useOffline(route, vehicle)
    draft.budget?.applyTo(this)
    enabled = true
}

internal enum class DuplicateRouteKind {
    None,
    Exact,
    SameStopsDifferentOptions
}

internal data class DuplicateRouteMatch(
    val kind: DuplicateRouteKind,
    val existing: OfflineRoute?
)

internal fun detectDuplicateRoute(
    existingRoutes: List<OfflineRoute>,
    candidate: OfflineRoute
): DuplicateRouteMatch {
    val exact = existingRoutes.firstOrNull { it.samePath(candidate) }
    if (exact != null) return DuplicateRouteMatch(DuplicateRouteKind.Exact, exact)
    val candidateKey = candidate.itinerary?.key() ?: return DuplicateRouteMatch(DuplicateRouteKind.None, null)
    val related = existingRoutes.firstOrNull { it.itinerary?.key() == candidateKey }
    return if (related != null) {
        DuplicateRouteMatch(DuplicateRouteKind.SameStopsDifferentOptions, related)
    } else {
        DuplicateRouteMatch(DuplicateRouteKind.None, null)
    }
}

internal fun summarizeRouteOption(route: OfflineRoute): String {
    val vehicleLabel = route.vehicleType.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
    val avoidLabel = if (route.avoid) "Avoid motorways" else "Motorways allowed"
    val via = route.route.viaLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    return "$vehicleLabel · $avoidLabel · ${formatTripKm(route.totalKm)} km$via"
}
