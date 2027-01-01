package com.example.awancoalledger.ui.screens

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl

internal const val MAX_IMPORT_STOPS = 20

internal data class ImportStop(val coordinates: String, val name: String = "", val hint: String = "") {
    fun point(): PlacePoint? {
        val pair = coordinates.split(',')
        if (pair.size != 2 || !pair.all { DECIMAL.matches(it.trim()) }) return null
        val lat = pair[0].trim().toDoubleOrNull() ?: return null
        val lon = pair[1].trim().toDoubleOrNull() ?: return null
        if (!isPakistanCoord(lat, lon)) return null
        return PlacePoint(name.trim().ifBlank { "$lat, $lon" }, hint, lat, lon)
    }
    companion object {
        private val DECIMAL = Regex("""-?\d+(?:\.\d+)?""")
        fun from(p: PlacePoint) = ImportStop("${p.lat},${p.lon}", p.title, p.subtitle)
    }
}

internal data class Directions(val stops: List<ImportStop>, val error: String? = null)

internal fun HttpUrl.isDirections() = pathSegments.take(2) == listOf("maps", "dir")

// Segments are decoded once by HttpUrl. Metadata and camera coordinates never identify a stop.
internal fun parseDirections(url: HttpUrl): Directions? {
    if (!url.isDirections()) return null
    fun invalid(reason: String) = Directions(emptyList(), reason)
    if (mapsFetchUrl(url.toString()) == null || url.host in setOf("maps.app.goo.gl", "goo.gl"))
        return invalid("Use a secure Google Maps directions link.")
    if (url.toString().length > 16384) return invalid("This directions link is too long.")
    val segments = url.pathSegments.drop(2)
    val path = segments.takeWhile { !it.startsWith("@") && !it.startsWith("data=") }
    if (segments.drop(path.size).any { it.isNotEmpty() && !it.startsWith("@") && !it.startsWith("data=") })
        return invalid("Unexpected stop after map metadata. Share the directions again.")
    val keys = listOf("origin", "destination", "waypoints")
    val parts = if (keys.any { it in url.queryParameterNames }) {
        if (path.any { it.isNotEmpty() } || keys.any { url.queryParameterValues(it).size > 1 })
            return invalid("This link has conflicting directions. Share it again.")
        listOf(url.queryParameter("origin").orEmpty()) +
            url.queryParameter("waypoints")?.split('|').orEmpty() +
            url.queryParameter("destination").orEmpty()
    } else if (path.lastOrNull() == "") path.dropLast(1) else path
    if (parts.size !in 2..MAX_IMPORT_STOPS) return invalid("Share a route with 2 to $MAX_IMPORT_STOPS stops.")
    val stops = parts.map {
        val value = it.replace('+', ' ').trim()
        val candidate = ImportStop(value)
        if (candidate.point() != null || ',' in value && value.firstOrNull()?.isDigit() == true) candidate
        else ImportStop("", value.take(120))
    }
    return Directions(stops)
}

internal fun PlacePoint.at(other: PlacePoint) = lat == other.lat && lon == other.lon

internal fun inferTurn(stops: List<ImportStop>): Int? {
    val points = stops.map { it.point() ?: return null }
    if (points.size < 3 || !points.first().at(points.last())) return null
    // A mirrored trip exported by the planner repeats all intermediate stops.
    return if (points.size % 2 == 1 && points.indices.all { points[it].at(points[points.lastIndex - it]) })
        points.size / 2 else points.lastIndex - 1
}

internal data class Itinerary(val points: List<PlacePoint>, val turn: Int) {
    val round get() = turn < points.lastIndex
    val outbound get() = points.take(turn + 1)
    val returning get() = points.drop(turn)
    val intermediate get() = points.filterIndexed { i, _ -> i != 0 && i != turn && i != points.lastIndex }
    fun valid() = points.size in 2..MAX_IMPORT_STOPS && turn in 1..points.lastIndex &&
        points.all { isPakistanCoord(it.lat, it.lon) && it.title.isNotBlank() && it.title.length <= 200 && it.subtitle.length <= 500 } &&
        points.zipWithNext().none { (a,b) -> a.at(b) } &&
        round == points.first().at(points.last()) && !points.first().at(points[turn])
    fun key() = "$turn|" + points.joinToString("|") { "${it.lat},${it.lon}" }
}

internal fun RouteEstimate.totalKm(round: Boolean) = oneWayKm + if (round) returnKm ?: oneWayKm else 0.0

private fun combinedFlag(a: Boolean?, b: Boolean?) = when {
    a == true || b == true -> true
    a == false && b == false -> false
    else -> null
}

internal fun combineJourney(out: RouteEstimate, back: RouteEstimate) = out.copy(
    returnKm = back.oneWayKm,
    durationMinutes = out.durationMinutes?.let { a -> back.durationMinutes?.let { a + it } },
    viaCode = listOf(out.viaCode, back.viaCode).joinToString("/"),
    viaLabel = listOf(out.viaLabel, back.viaLabel).filter(String::isNotBlank).distinct().joinToString(" / "),
    geometry = if (out.geometry.isEmpty() || back.geometry.isEmpty()) emptyList() else out.geometry + back.geometry,
    hasTolls = combinedFlag(out.hasTolls, back.hasTolls),
    isMotorway = combinedFlag(out.isMotorway, back.isMotorway)
)

internal suspend fun calculateJourney(
    itinerary: Itinerary, vehicle: String, avoid: Boolean,
    lookup: suspend (List<PlacePoint>, String, Boolean) -> List<RouteEstimate> = { points, type, avoidRoads ->
        fetchRoadOptions(points, type, avoidRoads, false)
    }
): List<RouteEstimate> = coroutineScope {
    require(itinerary.valid())
    val back = if (itinerary.round) async { lookup(itinerary.returning, vehicle, avoid) } else null
    val out = lookup(itinerary.outbound, vehicle, avoid)
    val returns = back?.await() ?: return@coroutineScope out
    out.flatMap { a -> returns.map { b -> combineJourney(a, b) } }.sortedBy { it.totalKm(true) }
}
