package com.example.awancoalledger.ui.screens

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal data class PlacePoint(
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double
)

internal data class RouteEstimate(
    val oneWayKm: Double,
    val durationMinutes: Int?,
    val viaCode: String = "",
    val viaLabel: String = "",
    val isMotorway: Boolean = false,
    val isApproximate: Boolean = false
)

internal fun isMotorwayCode(code: String): Boolean {
    val clean = code.trim().uppercase(Locale.US)
    return Regex("(^|[·,;\\s(])M[- ]?\\d+(\\b|$)").containsMatchIn(clean)
}

internal fun friendlyHighwayName(rawCode: String, fallbackSummary: String = ""): String {
    val normalized = rawCode.trim().uppercase(Locale.US).replace(" ", "-")
    return when (normalized) {
        "M-1" -> "M-1 Motorway"
        "M-2" -> "M-2 Motorway"
        "M-3" -> "M-3 Motorway"
        "M-4" -> "M-4 Motorway"
        "M-5" -> "M-5 Motorway"
        "M-6" -> "M-6 Motorway"
        "M-9" -> "M-9 Motorway"
        "M-11" -> "M-11 Motorway"
        "M-14" -> "M-14 Motorway"
        "M-15" -> "M-15 Motorway (Hazara)"
        "M-16" -> "M-16 Motorway (Swat)"
        "N-5" -> "GT Road (N-5)"
        "N-10" -> "Makran Coastal Hwy (N-10)"
        "N-25" -> "RCD Highway (N-25)"
        "N-35" -> "Karakoram Highway (N-35)"
        "N-40" -> "Quetta–Taftan Hwy (N-40)"
        "N-45" -> "Nowshera–Chitral Rd (N-45)"
        "N-50" -> "Kuchlak–DI Khan Hwy (N-50)"
        "N-55" -> "Indus Highway (N-55)"
        "N-65" -> "Sukkur–Quetta Hwy (N-65)"
        "N-70" -> "Multan–Qila Saifullah (N-70)"
        "E-75" -> "Murree Expressway (E-75)"
        "E-35" -> "Hazara Expressway (E-35)"
        else -> when {
            rawCode.isNotBlank() -> rawCode.trim()
            fallbackSummary.isNotBlank() -> fallbackSummary.trim()
            else -> ""
        }
    }
}

internal fun haversineKm(a: PlacePoint, b: PlacePoint): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val lat1 = Math.toRadians(a.lat)
    val lat2 = Math.toRadians(b.lat)
    val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
    return 2 * earthRadiusKm * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

internal fun roughRoadEstimate(
    start: PlacePoint,
    end: PlacePoint,
    via: PlacePoint?,
    avoidMotorways: Boolean
): RouteEstimate {
    val rawKm = if (via != null) {
        haversineKm(start, via) + haversineKm(via, end)
    } else {
        haversineKm(start, end)
    }
    val factor = if (avoidMotorways) 1.32 else 1.25
    return RouteEstimate(
        oneWayKm = rawKm * factor,
        durationMinutes = null,
        viaCode = "",
        viaLabel = if (avoidMotorways) "Rough non-motorway estimate" else "Rough road estimate",
        isMotorway = false,
        isApproximate = true
    )
}

private val routeMutex = Mutex()
private val routeCache = object : LinkedHashMap<String, List<RouteEstimate>>(40, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<RouteEstimate>>?): Boolean = size > 50
}

private fun routeCacheKey(
    start: PlacePoint,
    end: PlacePoint,
    via: PlacePoint?,
    vehicleType: String,
    avoidMotorways: Boolean
): String {
    fun r(v: Double) = (v * 1000).roundToInt()
    val a = "${r(start.lat)},${r(start.lon)}"
    val b = "${r(end.lat)},${r(end.lon)}"
    val m = via?.let { "${r(it.lat)},${r(it.lon)}" }.orEmpty()
    return "$vehicleType|$avoidMotorways|$a|$m|$b"
}

private fun openGetConnection(urlStr: String, timeoutMs: Int = 8000): HttpURLConnection {
    return (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("User-Agent", "AwanCoalLedger/2.4.5 (Android; com.example.awancoalledger)")
        setRequestProperty("Accept", "application/json")
    }
}

private fun openPostConnection(urlStr: String, timeoutMs: Int = 9000): HttpURLConnection {
    return (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("User-Agent", "AwanCoalLedger/2.4.5 (Android; com.example.awancoalledger)")
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Accept", "application/json")
    }
}

private fun extractOsrmVia(routeJson: JSONObject): Pair<String, Boolean> {
    val legs = routeJson.optJSONArray("legs") ?: return "" to false
    val refDistances = mutableMapOf<String, Double>()
    var fallbackSummary = ""
    for (legIdx in 0 until legs.length()) {
        val leg = legs.getJSONObject(legIdx)
        if (fallbackSummary.isBlank()) {
            fallbackSummary = leg.optString("summary").substringBefore(',').trim()
        }
        val steps = leg.optJSONArray("steps") ?: continue
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            val rawRef = step.optString("ref").trim()
                .split(';', ',')
                .firstOrNull()
                ?.trim()
                .orEmpty()
            val d = step.optDouble("distance", 0.0)
            if (rawRef.isNotBlank() && d.isFinite() && d > 0) {
                refDistances[rawRef] = (refDistances[rawRef] ?: 0.0) + d
            }
        }
    }
    val topRef = refDistances.maxByOrNull { it.value }?.key.orEmpty()
    val hasMotorway = refDistances.entries.any { (code, dist) ->
        isMotorwayCode(code) && dist >= 15_000.0
    }
    val label = friendlyHighwayName(topRef, fallbackSummary)
    return (topRef.ifBlank { label }) to hasMotorway
}

private fun extractValhallaVia(tripJson: JSONObject): Pair<String, Boolean> {
    val legs = tripJson.optJSONArray("legs") ?: return "" to false
    val nameDistances = mutableMapOf<String, Double>()
    for (legIdx in 0 until legs.length()) {
        val maneuvers = legs.getJSONObject(legIdx).optJSONArray("maneuvers") ?: continue
        for (i in 0 until maneuvers.length()) {
            val m = maneuvers.getJSONObject(i)
            val len = m.optDouble("length", 0.0)
            if (!len.isFinite() || len <= 0) continue
            val names = m.optJSONArray("street_names") ?: continue
            val primary = names.optString(0).trim()
            if (primary.isNotBlank()) {
                nameDistances[primary] = (nameDistances[primary] ?: 0.0) + len
            }
        }
    }
    val topName = nameDistances.maxByOrNull { it.value }?.key.orEmpty()
    val hasMotorway = nameDistances.entries.any { (name, dist) ->
        isMotorwayCode(name) && dist >= 15.0
    }
    return topName to hasMotorway
}

private fun fetchOsrmRoutes(points: List<PlacePoint>): List<RouteEstimate> {
    val coords = points.joinToString(";") { "${it.lon},${it.lat}" }
    val endpoints = listOf(
        "https://router.project-osrm.org/route/v1/driving/$coords?alternatives=3&overview=false&steps=true",
        "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coords?alternatives=3&overview=false&steps=true"
    )
    for (endpoint in endpoints) {
        val connection = openGetConnection(endpoint)
        try {
            if (connection.responseCode !in 200..299) continue
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val routes = JSONObject(body).optJSONArray("routes") ?: continue
            val parsed = mutableListOf<RouteEstimate>()
            for (i in 0 until routes.length()) {
                val route = routes.getJSONObject(i)
                val meters = route.optDouble("distance", Double.NaN)
                if (!meters.isFinite() || meters <= 0) continue
                val seconds = route.optDouble("duration", Double.NaN)
                val mins = if (seconds.isFinite() && seconds > 0) (seconds / 60.0).roundToInt().coerceAtLeast(1) else null
                val (code, motorway) = extractOsrmVia(route)
                parsed.add(
                    RouteEstimate(
                        oneWayKm = meters / 1000.0,
                        durationMinutes = mins,
                        viaCode = code,
                        viaLabel = friendlyHighwayName(code),
                        isMotorway = motorway,
                        isApproximate = false
                    )
                )
            }
            if (parsed.isNotEmpty()) return parsed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Try next endpoint
        } finally {
            connection.disconnect()
        }
    }
    return emptyList()
}

private fun fetchValhallaRoutes(
    points: List<PlacePoint>,
    vehicleType: String,
    avoidHighways: Boolean
): List<RouteEstimate> {
    val costing = when (vehicleType) {
        "TRUCK" -> "truck"
        "BIKE" -> "motorcycle"
        else -> "auto"
    }
    val payload = JSONObject().apply {
        put(
            "locations",
            JSONArray().apply {
                points.forEach { pt ->
                    put(JSONObject().apply {
                        put("lat", pt.lat)
                        put("lon", pt.lon)
                    })
                }
            }
        )
        put("costing", costing)
        put("alternates", 2)
        put("units", "kilometers")
        if (avoidHighways) {
            put(
                "costing_options",
                JSONObject().apply {
                    put(
                        costing,
                        JSONObject().apply {
                            put("use_highways", 0.0)
                            put("use_tolls", 0.0)
                        }
                    )
                }
            )
        }
    }
    val connection = openPostConnection("https://valhalla1.openstreetmap.de/route")
    return try {
        connection.outputStream.bufferedWriter().use { it.write(payload.toString()) }
        if (connection.responseCode !in 200..299) return emptyList()
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val rawTrips = mutableListOf<JSONObject>()
        json.optJSONObject("trip")?.let { rawTrips.add(it) }
        json.optJSONArray("alternates")?.let { alts ->
            for (i in 0 until alts.length()) {
                alts.getJSONObject(i).optJSONObject("trip")?.let { rawTrips.add(it) }
            }
        }
        rawTrips.mapNotNull { trip ->
            val summary = trip.optJSONObject("summary") ?: return@mapNotNull null
            val km = summary.optDouble("length", Double.NaN)
            if (!km.isFinite() || km <= 0) return@mapNotNull null
            val seconds = summary.optDouble("time", Double.NaN)
            val mins = if (seconds.isFinite() && seconds > 0) (seconds / 60.0).roundToInt().coerceAtLeast(1) else null
            val (code, motorway) = extractValhallaVia(trip)
            RouteEstimate(
                oneWayKm = km,
                durationMinutes = mins,
                viaCode = code,
                viaLabel = friendlyHighwayName(code),
                isMotorway = motorway,
                isApproximate = false
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    } finally {
        connection.disconnect()
    }
}

private fun deduplicateRoutes(routes: List<RouteEstimate>): List<RouteEstimate> {
    val result = mutableListOf<RouteEstimate>()
    for (candidate in routes) {
        val duplicate = result.any { existing ->
            abs(existing.oneWayKm - candidate.oneWayKm) < 4.0 &&
                existing.isMotorway == candidate.isMotorway
        }
        if (!duplicate) result.add(candidate)
    }
    return result.sortedBy { it.oneWayKm }
}

internal suspend fun fetchDrivingEstimates(
    start: PlacePoint,
    end: PlacePoint,
    via: PlacePoint? = null,
    vehicleType: String = "TRUCK",
    avoidMotorways: Boolean = false
): List<RouteEstimate> = withContext(Dispatchers.IO) {
    val key = routeCacheKey(start, end, via, vehicleType, avoidMotorways)
    synchronized(routeCache) {
        routeCache[key]?.let { return@withContext it }
    }
    routeMutex.withLock {
        synchronized(routeCache) {
            routeCache[key]?.let { return@withLock it }
        }
        val points = listOfNotNull(start, via, end)
        val combined = mutableListOf<RouteEstimate>()

        // Fetch OSRM alternates (great GT Road / N-5 + M-2 coverage in Pakistan)
        combined.addAll(fetchOsrmRoutes(points))
        currentCoroutineContext().ensureActive()

        // Also fetch Valhalla alternates (vehicle-aware: truck / motorcycle / auto)
        combined.addAll(fetchValhallaRoutes(points, vehicleType, avoidHighways = false))
        currentCoroutineContext().ensureActive()

        var finalRoutes = deduplicateRoutes(combined)

        if (avoidMotorways) {
            val nonMotorway = finalRoutes.filter { !it.isMotorway }
            if (nonMotorway.isNotEmpty()) {
                finalRoutes = nonMotorway
            } else {
                // Only motorway routes came back — explicitly request highway/toll-free Valhalla route
                val avoidFallback = deduplicateRoutes(
                    fetchValhallaRoutes(points, vehicleType, avoidHighways = true)
                )
                if (avoidFallback.isNotEmpty()) {
                    finalRoutes = avoidFallback
                }
            }
        }

        if (finalRoutes.isEmpty()) {
            throw IllegalStateException("No route found")
        }
        synchronized(routeCache) { routeCache[key] = finalRoutes }
        finalRoutes
    }
}

@Suppress("DEPRECATION")
internal suspend fun searchPakistanPlaces(context: Context, rawQuery: String): List<PlacePoint> =
    withContext(Dispatchers.IO) {
        val cleaned = rawQuery.trim().removeSuffix("Pakistan").trimEnd(' ', ',')
        if (cleaned.length < 3) return@withContext emptyList()

        // 1) Try Android Geocoder first (fast when Play Services geocoder is available)
        if (Geocoder.isPresent()) {
            try {
                val results = Geocoder(context, Locale.ENGLISH)
                    .getFromLocationName("$cleaned, Pakistan", 5)
                    .orEmpty()
                    .filter { it.countryCode == "PK" && it.hasLatitude() && it.hasLongitude() }
                    .map { addr ->
                        val title = addr.locality
                            ?: addr.subLocality
                            ?: addr.featureName
                            ?: addr.getAddressLine(0)?.substringBefore(',')
                            ?: cleaned
                        val subtitleParts = listOfNotNull(
                            addr.subAdminArea,
                            addr.adminArea,
                            "Pakistan"
                        ).filter { !it.equals(title, ignoreCase = true) }.distinct()
                        PlacePoint(
                            title = title.trim(),
                            subtitle = subtitleParts.joinToString(", "),
                            lat = addr.latitude,
                            lon = addr.longitude
                        )
                    }
                    .distinctBy { "${it.title.lowercase()}|${it.subtitle.lowercase()}" }
                if (results.isNotEmpty()) return@withContext results
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall through to Nominatim
            }
        }

        currentCoroutineContext().ensureActive()

        // 2) Fallback: OpenStreetMap Nominatim (works without Google Play Services)
        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&countrycodes=pk&limit=5&addressdetails=1&q=$encoded"
        val connection = openGetConnection(url, timeoutMs = 8000)
        try {
            if (connection.responseCode !in 200..299) return@withContext emptyList()
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            val points = mutableListOf<PlacePoint>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val name = obj.optString("name").takeIf { it.isNotBlank() }
                    ?: obj.optString("display_name").substringBefore(',').trim()
                val display = obj.optString("display_name")
                val subtitle = display.substringAfter(',', "").trim()
                if (name.isNotBlank()) {
                    points.add(PlacePoint(name, subtitle, lat, lon))
                }
            }
            points.distinctBy { "${it.title.lowercase()}|${it.subtitle.lowercase()}" }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        } finally {
            connection.disconnect()
        }
    }
