package com.example.awancoalledger.ui.screens

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val TRIP_USER_AGENT = "AwanCoalLedger/2.5.0 (Android; com.example.awancoalledger)"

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
    val isMotorway: Boolean? = null,
    val isApproximate: Boolean = false,
    val geometry: List<GeoPoint> = emptyList(),
    val hasTolls: Boolean? = null,
    // When present, duration and geometry cover the whole journey.
    val returnKm: Double? = null
)

private val highwayCode = Regex("""\b([MNEL])[- ]?(\d+)\b""", RegexOption.IGNORE_CASE)
private val nonMotorwayNameQualifier = Regex(
    """\b(link|service|chowk|colony|bazaar|bazar|plaza|near|opposite|side|overpass|underpass|road|rd|street|st|avenue|ave|housing|town|city|market|park|stop|mor|adda|addah|station|hospital|school|gate|bypass)\b""",
    RegexOption.IGNORE_CASE
)

internal fun isMotorwayCode(code: String): Boolean =
    highwayCode.findAll(code).any { it.groupValues[1].equals("M", ignoreCase = true) }

internal fun isMotorwayRoadName(name: String): Boolean =
    name.contains("motorway", ignoreCase = true) && !nonMotorwayNameQualifier.containsMatchIn(name)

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
        viaLabel = "Rough road estimate",
        isApproximate = true
    )
}

internal data class GeoPoint(val lat: Double, val lon: Double)

// Both providers return encoded polylines at six decimal places. A damaged shape
// should suppress the preview without losing an otherwise valid route estimate.
internal fun decodeShape(shape: String): List<GeoPoint> {
    var index = 0
    fun delta(): Int? {
        var value = 0
        for (shift in 0..30 step 5) {
            if (index == shape.length) return null
            val part = shape[index++].code - 63
            if (part !in 0..63) return null
            value = value or ((part and 31) shl shift)
            if (part < 32) return (value ushr 1) xor -(value and 1)
        }
        return null
    }
    var lat = 0
    var lon = 0
    val result = mutableListOf<GeoPoint>()
    while (index < shape.length) {
        lat += delta() ?: return emptyList()
        lon += delta() ?: return emptyList()
        if (lat !in -90000000..90000000 || lon !in -180000000..180000000) return emptyList()
        result.add(GeoPoint(lat / 1e6, lon / 1e6))
    }
    return result
}

// Inverse of decodeShape: encodes coordinates as a 6-decimal-place polyline string
// suitable for compact storage in Firestore documents.
internal fun encodeShape(points: List<GeoPoint>): String {
    if (points.isEmpty()) return ""
    val out = StringBuilder(points.size * 6)
    var lastLat = 0
    var lastLon = 0
    fun writeDelta(delta: Int) {
        var value = if (delta < 0) (delta shl 1).inv() else delta shl 1
        while (value >= 0x20) {
            out.append(((0x20 or (value and 0x1f)) + 63).toChar())
            value = value ushr 5
        }
        out.append((value + 63).toChar())
    }
    for (pt in points) {
        if (!pt.lat.isFinite() || !pt.lon.isFinite()) continue
        if (pt.lat !in -90.0..90.0 || pt.lon !in -180.0..180.0) continue
        val lat = Math.round(pt.lat * 1e6).toInt()
        val lon = Math.round(pt.lon * 1e6).toInt()
        writeDelta(lat - lastLat)
        writeDelta(lon - lastLon)
        lastLat = lat
        lastLon = lon
    }
    return out.toString()
}

private fun JsonObject.items(name: String) =
    get(name)?.takeIf { it.isJsonArray }?.asJsonArray?.asList().orEmpty()

private fun JsonObject.text(name: String) =
    get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

private fun JsonObject.positive(name: String) =
    text(name).toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

private class RoadSummary {
    private val distances = mutableMapOf<String, Double>()
    private var motorway = false
    private var namedKm = 0.0
    private var incomplete = false

    fun add(names: List<String>, length: Double) {
        if (names.none { it.isNotBlank() }) {
            incomplete = true
            return
        }
        namedKm += length
        val codes = names.flatMap { name ->
            highwayCode.findAll(name).map { "${it.groupValues[1].uppercase()}-${it.groupValues[2]}" }
        }.distinct()
        if (codes.any { it.startsWith("M-") } || names.any(::isMotorwayRoadName)) motorway = true
        val code = codes.firstOrNull() ?: return
        distances[code] = distances.getOrDefault(code, 0.0) + length
    }

    fun estimate(km: Double, seconds: Double?, shape: List<GeoPoint>): RouteEstimate {
        val code = distances.maxByOrNull { it.value }?.key.orEmpty()
        // Bound cached geometry and drawing work even for long cross-country trips.
        val stride = (shape.size / 1000).coerceAtLeast(1)
        val path = if (stride == 1) shape else shape.filterIndexed { i, _ -> i % stride == 0 || i == shape.lastIndex }
        // Positive evidence wins even on a short ramp. A negative needs named steps
        // covering the route, allowing a small discrepancy for provider rounding.
        val status = when {
            motorway -> true
            !incomplete && abs(namedKm - km) <= km * 0.02 -> false
            else -> null
        }
        return RouteEstimate(km, seconds?.let { (it / 60).roundToInt().coerceAtLeast(1) },
            code, friendlyHighwayName(code), status, geometry = path)
    }
}

internal fun parseOsrm(body: String): List<RouteEstimate> =
    JsonParser.parseString(body).asJsonObject.items("routes").mapNotNull { item ->
        val route = item.asJsonObject
        val meters = route.positive("distance") ?: return@mapNotNull null
        val roads = RoadSummary()
        var hasTolls = false
        for (leg in route.items("legs")) {
            for (raw in leg.asJsonObject.items("steps")) {
                val step = raw.asJsonObject
                if (step.items("intersections").any { intersection ->
                        intersection.asJsonObject.items("classes").any { it.asString == "toll" }
                    }) hasTolls = true
                roads.add(listOf(step.text("ref"), step.text("name")), (step.positive("distance") ?: continue) / 1000.0)
            }
        }
        roads.estimate(meters / 1000, route.positive("duration"), decodeShape(route.text("geometry")))
            .copy(hasTolls = hasTolls.takeIf { it })
    }

internal fun parseValhalla(body: String): List<RouteEstimate> {
    val root = JsonParser.parseString(body).asJsonObject
    return (listOf(root) + root.items("alternates")).mapNotNull { item ->
        val trip = item.asJsonObject.getAsJsonObject("trip") ?: return@mapNotNull null
        val summary = trip.getAsJsonObject("summary") ?: return@mapNotNull null
        val km = summary.positive("length") ?: return@mapNotNull null
        val roads = RoadSummary()
        val shapes = trip.items("legs").map { rawLeg ->
            val leg = rawLeg.asJsonObject
            for (raw in leg.items("maneuvers")) {
                val maneuver = raw.asJsonObject
                val names = maneuver.items("street_names").filter { it.isJsonPrimitive }.map { it.asString }
                roads.add(names, maneuver.positive("length") ?: continue)
            }
            decodeShape(leg.text("shape"))
        }
        val path = if (shapes.any { it.size < 2 }) emptyList() else shapes.flatten()
        roads.estimate(km, summary.positive("time"), path).copy(
            hasTolls = summary.text("has_toll").toBooleanStrictOrNull()
        )
    }
}

internal fun routingProfile(vehicleType: String) = when (vehicleType) {
    "TRUCK" -> "truck"
    "BIKE" -> "motorcycle"
    else -> "auto"
}

private val routingHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(14, TimeUnit.SECONDS)
        .build()
}

private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

private suspend fun fetchRoutes(
    url: String,
    payload: String? = null,
    parse: (String) -> List<RouteEstimate>
): List<RouteEstimate> {
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", TRIP_USER_AGENT)
        .header("Accept", "application/json")
        .apply {
            if (payload != null) {
                post(payload.toRequestBody(jsonMediaType))
            }
        }
        .build()
    val body = suspendCancellableCoroutine<String?> { cont ->
        val call = routingHttpClient.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val text = try {
                    response.use { res ->
                        if (res.isSuccessful) res.body?.string() else null
                    }
                } catch (_: Exception) {
                    null
                }
                if (cont.isActive) cont.resume(text)
            }
        })
    } ?: return emptyList()
    return try {
        parse(body)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

private suspend fun fetchOsrmRoutes(points: List<PlacePoint>): List<RouteEstimate> {
    val coords = points.joinToString(";") { "${it.lon},${it.lat}" }
    for (host in listOf("router.project-osrm.org", "routing.openstreetmap.de/routed-car")) {
        currentCoroutineContext().ensureActive()
        val routes = fetchRoutes(
            "https://$host/route/v1/driving/$coords?alternatives=3&overview=simplified&geometries=polyline6&steps=true",
            parse = ::parseOsrm
        )
        if (routes.isNotEmpty()) return routes
    }
    return emptyList()
}

internal fun valhallaCostingOptions(profile: String, avoid: Boolean, strictAvoid: Boolean = false): Map<String, Any>? {
    if (!avoid) return null
    val opts = mutableMapOf<String, Any>(
        "use_highways" to 0.0,
        "use_tolls" to 0.0
    )
    if (strictAvoid) {
        opts["toll_booth_penalty"] = 7200
    }
    return mapOf(profile to opts)
}

private suspend fun fetchValhallaRoutes(
    points: List<PlacePoint>,
    profile: String,
    avoid: Boolean,
    strictAvoid: Boolean = false
): List<RouteEstimate> {
    val payload = mutableMapOf<String, Any>(
        "locations" to points.map { mapOf("lat" to it.lat, "lon" to it.lon) },
        "costing" to profile, "units" to "kilometers", "shape_format" to "polyline6"
    )
    if (points.size == 2) payload["alternates"] = 2
    valhallaCostingOptions(profile, avoid, strictAvoid)?.let { payload["costing_options"] = it }
    return fetchRoutes("https://valhalla1.openstreetmap.de/route", Gson().toJson(payload), ::parseValhalla)
}

// Compare positions at equal fractions of path length. Providers simplify the
// geometry differently, so matching raw vertex indices is unreliable.
private fun List<GeoPoint>.samplePath(intervals: Int): List<GeoPoint> {
    if (size < 2) return emptyList()
    val lengths = DoubleArray(size)
    for (i in 1 until size) {
        lengths[i] = lengths[i - 1] + this[i - 1].distanceKmTo(this[i])
    }
    if (lengths.last() <= 0) return emptyList()
    var end = 1
    return List(intervals + 1) { i ->
        val target = lengths.last() * i / intervals
        while (end < lastIndex && lengths[end] < target) end++
        val part = lengths[end] - lengths[end - 1]
        val t = if (part > 0) (target - lengths[end - 1]) / part else 0.0
        val a = this[end - 1]
        val b = this[end]
        GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }
}

private fun GeoPoint.distanceKmTo(other: GeoPoint): Double {
    val x = (other.lon - lon) * cos(Math.toRadians((lat + other.lat) / 2))
    return 111.2 * kotlin.math.hypot(x, other.lat - lat)
}

internal fun RouteEstimate.sameAlternative(other: RouteEstimate): Boolean {
    if (viaCode != other.viaCode || isMotorway != other.isMotorway || hasTolls != other.hasTolls ||
        abs(oneWayKm - other.oneWayKm) >= 0.2) return false
    if (durationMinutes != other.durationMinutes) {
        val shorter = minOf(durationMinutes ?: return false, other.durationMinutes ?: return false)
        if (abs(durationMinutes - other.durationMinutes) > (shorter * 0.05).coerceIn(2.0, 10.0)) return false
    }
    if (geometry == other.geometry) return geometry.isNotEmpty() || this == other
    if (viaCode.isBlank() || geometry.size < 2 || other.geometry.size < 2) return false
    val km = minOf(oneWayKm, other.oneWayKm)
    val intervals = (km * 2).roundToInt().coerceIn(32, 1024)
    val a = geometry.samplePath(intervals)
    val b = other.geometry.samplePath(intervals)
    val toleranceKm = (km * 0.002).coerceIn(0.05, 0.3)
    return a.isNotEmpty() && a.size == b.size && a.indices.all { a[it].distanceKmTo(b[it]) <= toleranceKm }
}

internal fun chooseRoutes(routes: List<RouteEstimate>, avoid: Boolean): List<RouteEstimate> {
    val result = mutableListOf<RouteEstimate>()
    val sorted = routes.sortedWith(compareBy({ avoid && it.isMotorway == null }, { it.oneWayKm }))
    for (route in sorted) {
        if (avoid && route.isMotorway == true) continue
        if (result.none { it.sameAlternative(route) }) result.add(route)
    }
    return result
}

private data class CacheKey(val points: List<PlacePoint>, val profile: String, val avoid: Boolean)
private data class CachedRoutes(val time: Long, val routes: List<RouteEstimate>)
private val cache = object : LinkedHashMap<CacheKey, CachedRoutes>(40, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, CachedRoutes>?) = size > 50
}

internal fun allowCarRoutes(profile: String, avoid: Boolean) = profile == "auto" && !avoid

internal suspend fun fetchDrivingEstimates(request: RouteRequest, vehicleType: String): List<RouteEstimate> =
    fetchRoadOptions(listOfNotNull(request.start, request.via, request.end), vehicleType, request.avoidMotorways, request.refresh)

internal suspend fun fetchRoadOptions(
    points: List<PlacePoint>, vehicleType: String, avoid: Boolean, refresh: Boolean
): List<RouteEstimate> = withContext(Dispatchers.IO) {
        val profile = routingProfile(vehicleType)
        val key = CacheKey(points, profile, avoid)
        synchronized(cache) {
            if (refresh) cache.remove(key)
            else cache[key]?.let { hit ->
                if (System.nanoTime() - hit.time < 30L * 60 * 1_000_000_000) return@withContext hit.routes
            }
        }
        val vehicleRoutes = async { fetchValhallaRoutes(points, profile, avoid) }
        val carRoutes = if (allowCarRoutes(profile, avoid)) fetchOsrmRoutes(points) else emptyList()
        var routes = chooseRoutes(vehicleRoutes.await() + carRoutes, avoid)
        currentCoroutineContext().ensureActive()
        // Valhalla treats use_highways=0 as a preference, not a hard ban. On Pakistani corridors
        // (e.g. Munara -> Gujrat via M-2), retrying with a heavy toll-booth penalty avoids motorways cleanly.
        if (routes.isEmpty() && avoid) {
            val strictRoutes = fetchValhallaRoutes(points, profile, avoid = true, strictAvoid = true)
            currentCoroutineContext().ensureActive()
            routes = chooseRoutes(strictRoutes, avoid = true)
        }
        if (routes.isNotEmpty()) synchronized(cache) { cache[key] = CachedRoutes(System.nanoTime(), routes) }
        routes
    }

internal fun coordinatePlace(query: String): PlacePoint? = parseMapsLocation(query)

internal data class PakistanPlaceSeed(
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val aliases: List<String> = emptyList()
)

internal val pakistanPlaceSeeds = listOf(
    PakistanPlaceSeed("Islamabad", "Islamabad Capital Territory, Pakistan", 33.6844, 73.0479, listOf("isb", "isl")),
    PakistanPlaceSeed("Rawalpindi", "Punjab, Pakistan", 33.5651, 73.0169, listOf("rwp", "pindi")),
    PakistanPlaceSeed("Lahore", "Punjab, Pakistan", 31.5204, 74.3587, listOf("lhr", "lhr city")),
    PakistanPlaceSeed("Karachi", "Sindh, Pakistan", 24.8607, 67.0011, listOf("khi", "kci")),
    PakistanPlaceSeed("Faisalabad", "Punjab, Pakistan", 31.4504, 73.1350, listOf("fsd", "lyallpur")),
    PakistanPlaceSeed("Multan", "Punjab, Pakistan", 30.1575, 71.5249, listOf("mul", "mux")),
    PakistanPlaceSeed("Peshawar", "Khyber Pakhtunkhwa, Pakistan", 34.0151, 71.5249, listOf("pew", "pesh")),
    PakistanPlaceSeed("Quetta", "Balochistan, Pakistan", 30.1798, 66.9750, listOf("qta", "uet")),
    PakistanPlaceSeed("Gujranwala", "Punjab, Pakistan", 32.1877, 74.1945, listOf("guj", "gjw")),
    PakistanPlaceSeed("Sialkot", "Punjab, Pakistan", 32.4945, 74.5229, listOf("skt")),
    PakistanPlaceSeed("Gujrat", "Punjab, Pakistan", 32.5731, 74.0750, listOf("grt")),
    PakistanPlaceSeed("Sargodha", "Punjab, Pakistan", 32.0836, 72.6711, listOf("srg", "sgd")),
    PakistanPlaceSeed("Jhelum", "Punjab, Pakistan", 32.9425, 73.7257, listOf("jhl")),
    PakistanPlaceSeed("Attock", "Punjab, Pakistan", 33.7660, 72.3609, listOf("atk", "campbellpur")),
    PakistanPlaceSeed("Chakwal", "Punjab, Pakistan", 32.9328, 72.8630, listOf("ckw")),
    PakistanPlaceSeed("Kallar Kahar", "Chakwal, Punjab, Pakistan", 32.7805, 72.7056, listOf("kalar kahar", "kk")),
    PakistanPlaceSeed("Choa Saidan Shah", "Chakwal, Punjab, Pakistan", 32.7204, 72.9765, listOf("choa")),
    PakistanPlaceSeed("Dandot", "Jhelum, Punjab, Pakistan", 32.6462, 72.9574, listOf("dandot coal")),
    PakistanPlaceSeed("Khewra", "Jhelum, Punjab, Pakistan", 32.6480, 73.0108, listOf("salt mine")),
    PakistanPlaceSeed("Pind Dadan Khan", "Jhelum, Punjab, Pakistan", 32.5867, 73.0439, listOf("pdk")),
    PakistanPlaceSeed("Mianwali", "Punjab, Pakistan", 32.5839, 71.5370, listOf("mwl")),
    PakistanPlaceSeed("Makarwal", "Mianwali, Punjab, Pakistan", 32.8669, 71.1583, listOf("makerwal", "makarwal coal")),
    PakistanPlaceSeed("Khushab", "Punjab, Pakistan", 32.2967, 72.3525, listOf("ksb")),
    PakistanPlaceSeed("Quaidabad", "Khushab, Punjab, Pakistan", 32.3036, 71.8861, listOf("qdb")),
    PakistanPlaceSeed("Jauharabad", "Khushab, Punjab, Pakistan", 32.2902, 72.2818, listOf("jbd")),
    PakistanPlaceSeed("Bhakkar", "Punjab, Pakistan", 31.6253, 71.0657),
    PakistanPlaceSeed("Talagang", "Chakwal, Punjab, Pakistan", 32.9277, 72.4159),
    PakistanPlaceSeed("Sahiwal", "Punjab, Pakistan", 30.6682, 73.1114, listOf("swl")),
    PakistanPlaceSeed("Okara", "Punjab, Pakistan", 30.8138, 73.4534, listOf("okr")),
    PakistanPlaceSeed("Bahawalpur", "Punjab, Pakistan", 29.3544, 71.6911, listOf("bwp")),
    PakistanPlaceSeed("Rahim Yar Khan", "Punjab, Pakistan", 28.4212, 70.2989, listOf("ryk")),
    PakistanPlaceSeed("Dera Ghazi Khan", "Punjab, Pakistan", 30.0489, 70.6455, listOf("dgk", "dg khan")),
    PakistanPlaceSeed("Muzaffargarh", "Punjab, Pakistan", 30.0703, 71.1933, listOf("mzg")),
    PakistanPlaceSeed("Jhang", "Punjab, Pakistan", 31.2781, 72.3317),
    PakistanPlaceSeed("Sheikhupura", "Punjab, Pakistan", 31.7167, 73.9850, listOf("skp")),
    PakistanPlaceSeed("Kasur", "Punjab, Pakistan", 31.1179, 74.4408),
    PakistanPlaceSeed("Hafizabad", "Punjab, Pakistan", 32.0709, 73.6880),
    PakistanPlaceSeed("Mandi Bahauddin", "Punjab, Pakistan", 32.5870, 73.4912, listOf("mbd", "mbdin")),
    PakistanPlaceSeed("Dina", "Jhelum, Punjab, Pakistan", 33.0281, 73.6003),
    PakistanPlaceSeed("Gujar Khan", "Rawalpindi, Punjab, Pakistan", 33.2557, 73.3043),
    PakistanPlaceSeed("Taxila", "Rawalpindi, Punjab, Pakistan", 33.7463, 72.8397),
    PakistanPlaceSeed("Wah Cantt", "Rawalpindi, Punjab, Pakistan", 33.7715, 72.7511, listOf("wah")),
    PakistanPlaceSeed("Hassan Abdal", "Attock, Punjab, Pakistan", 33.8195, 72.6890),
    PakistanPlaceSeed("Fateh Jang", "Attock, Punjab, Pakistan", 33.5673, 72.6426),
    PakistanPlaceSeed("Nowshera", "Khyber Pakhtunkhwa, Pakistan", 34.0153, 71.9747, listOf("nws")),
    PakistanPlaceSeed("Mardan", "Khyber Pakhtunkhwa, Pakistan", 34.1986, 72.0404, listOf("mrd")),
    PakistanPlaceSeed("Kohat", "Khyber Pakhtunkhwa, Pakistan", 33.5889, 71.4429, listOf("kht")),
    PakistanPlaceSeed("Hangu", "Khyber Pakhtunkhwa, Pakistan", 33.5320, 71.0595),
    PakistanPlaceSeed("Dera Ismail Khan", "Khyber Pakhtunkhwa, Pakistan", 31.8626, 70.9019, listOf("dik", "di khan")),
    PakistanPlaceSeed("Bannu", "Khyber Pakhtunkhwa, Pakistan", 32.9889, 70.6056),
    PakistanPlaceSeed("Haripur", "Khyber Pakhtunkhwa, Pakistan", 33.9942, 72.9333),
    PakistanPlaceSeed("Abbottabad", "Khyber Pakhtunkhwa, Pakistan", 34.1688, 73.2215, listOf("atd", "abbt")),
    PakistanPlaceSeed("Mansehra", "Khyber Pakhtunkhwa, Pakistan", 34.3333, 73.2000),
    PakistanPlaceSeed("Swat (Mingora)", "Khyber Pakhtunkhwa, Pakistan", 34.7717, 72.3602, listOf("swat", "mingora")),
    PakistanPlaceSeed("Charsadda", "Khyber Pakhtunkhwa, Pakistan", 34.1453, 71.7308),
    PakistanPlaceSeed("Sukkur", "Sindh, Pakistan", 27.7244, 68.8228, listOf("skr")),
    PakistanPlaceSeed("Hyderabad", "Sindh, Pakistan", 25.3960, 68.3578, listOf("hyd")),
    PakistanPlaceSeed("Jamshoro", "Sindh, Pakistan", 25.4304, 68.2809),
    PakistanPlaceSeed("Lakhra", "Jamshoro, Sindh, Pakistan", 25.6761, 68.1872, listOf("lakhra coal")),
    PakistanPlaceSeed("Sonda", "Thatta, Sindh, Pakistan", 24.9967, 68.1333, listOf("sonda coal")),
    PakistanPlaceSeed("Thar (Islamkot)", "Tharparkar, Sindh, Pakistan", 24.6967, 70.1800, listOf("thar", "thar coal", "islamkot")),
    PakistanPlaceSeed("Nawabshah", "Sindh, Pakistan", 26.2442, 68.4100, listOf("benazirabad")),
    PakistanPlaceSeed("Larkana", "Sindh, Pakistan", 27.5570, 68.2028),
    PakistanPlaceSeed("Mirpur Khas", "Sindh, Pakistan", 25.5276, 69.0159),
    PakistanPlaceSeed("Dadu", "Sindh, Pakistan", 26.7341, 67.7795),
    PakistanPlaceSeed("Duki", "Balochistan, Pakistan", 30.1544, 68.5733, listOf("duki coal")),
    PakistanPlaceSeed("Harnai", "Balochistan, Pakistan", 30.1005, 67.9378, listOf("harnai coal")),
    PakistanPlaceSeed("Mach", "Kachhi, Balochistan, Pakistan", 29.8639, 67.3302, listOf("mach coal")),
    PakistanPlaceSeed("Sharigh", "Harnai, Balochistan, Pakistan", 30.1944, 67.7044, listOf("sharigh coal")),
    PakistanPlaceSeed("Sor Range", "Quetta, Balochistan, Pakistan", 30.1230, 67.1520, listOf("sor range coal", "degari")),
    PakistanPlaceSeed("Chamalang", "Balochistan, Pakistan", 30.1750, 69.2500, listOf("chamalang coal")),
    PakistanPlaceSeed("Loralai", "Balochistan, Pakistan", 30.3705, 68.5979),
    PakistanPlaceSeed("Zhob", "Balochistan, Pakistan", 31.3411, 69.4493),
    PakistanPlaceSeed("Sibi", "Balochistan, Pakistan", 29.5430, 67.8773),
    PakistanPlaceSeed("Hub", "Balochistan, Pakistan", 25.0247, 66.8902, listOf("hubco")),
    PakistanPlaceSeed("Gwadar", "Balochistan, Pakistan", 25.1264, 62.3225),
    PakistanPlaceSeed("Turbat", "Balochistan, Pakistan", 26.0023, 63.0480),
    PakistanPlaceSeed("Chaman", "Balochistan, Pakistan", 30.9210, 66.4597),
    PakistanPlaceSeed("Mirpur", "Azad Kashmir, Pakistan", 33.1484, 73.7518),
    PakistanPlaceSeed("Muzaffarabad", "Azad Kashmir, Pakistan", 34.3700, 73.4711),
    PakistanPlaceSeed("Port Qasim", "Karachi, Sindh, Pakistan", 24.7830, 67.3490, listOf("qasim port")),
    PakistanPlaceSeed("Kala Shah Kaku", "Sheikhupura, Punjab, Pakistan", 31.7250, 74.2650, listOf("ksk")),
    PakistanPlaceSeed("Harappa", "Sahiwal, Punjab, Pakistan", 30.6290, 72.8650),
    PakistanPlaceSeed("Chiniot", "Punjab, Pakistan", 31.7200, 72.9789),
    PakistanPlaceSeed("Narowal", "Punjab, Pakistan", 32.1020, 74.8730),
    PakistanPlaceSeed("Wazirabad", "Gujranwala, Punjab, Pakistan", 32.4426, 74.1200),
    PakistanPlaceSeed("Bhalwal", "Sargodha, Punjab, Pakistan", 32.2653, 72.8981),
    PakistanPlaceSeed("Kot Addu", "Muzaffargarh, Punjab, Pakistan", 30.4690, 70.9669),
    PakistanPlaceSeed("Taunsa", "Dera Ghazi Khan, Punjab, Pakistan", 30.7036, 70.6505),
    PakistanPlaceSeed("Layyah", "Punjab, Pakistan", 30.9693, 70.9428)
)

internal fun placeEditDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    val prev = IntArray(b.length + 1) { it }
    val curr = IntArray(b.length + 1)
    for (i in a.indices) {
        curr[0] = i + 1
        for (j in b.indices) {
            val cost = if (a[i] == b[j]) 0 else 1
            curr[j + 1] = minOf(curr[j] + 1, prev[j + 1] + 1, prev[j] + cost)
        }
        curr.copyInto(prev)
    }
    return prev[b.length]
}

internal fun placeMatchScore(query: String, title: String, subtitle: String = "", aliases: List<String> = emptyList()): Int? {
    val q = query.trim().lowercase(Locale.ENGLISH)
    if (q.isEmpty()) return null
    val normQ = normalizePakistanPlaceText(q)
    val normTitle = title.lowercase(Locale.ENGLISH)
    val phoneticTitle = normalizePakistanPlaceText(title)
    val normAliases = aliases.map { it.lowercase(Locale.ENGLISH) }
    val phoneticAliases = aliases.map(::normalizePakistanPlaceText).filter { it.isNotEmpty() }
    val normSub = subtitle.lowercase(Locale.ENGLISH)
    val titleTokens = normTitle.split(' ', '-', '(', ')', ',', '/').filter { it.isNotEmpty() }
    val phoneticTokens = phoneticTitle.split(' ').filter { it.isNotEmpty() }
    val maxTypos = when {
        q.length <= 3 -> 0
        q.length <= 6 -> 1
        else -> 2
    }
    fun tokenMatches(word: String, candidates: List<String>): Boolean {
        val wordTypos = when {
            word.length <= 2 -> 0
            word.length <= 5 -> 1
            else -> 2
        }
        return candidates.any { token ->
            token.startsWith(word) ||
                (wordTypos > 0 && token.length >= 3 && abs(token.length - word.length) <= wordTypos &&
                    placeEditDistance(word, token) <= wordTypos)
        }
    }
    val queryTokens = q.split(' ', '-', ',').filter { it.isNotEmpty() }
    val phoneticQueryTokens = normQ.split(' ').filter { it.isNotEmpty() }
    val allTokensMatch = queryTokens.size > 1 && queryTokens.all { word ->
        tokenMatches(word, titleTokens + normAliases.flatMap { it.split(' ', '-') })
    }
    val allPhoneticTokensMatch = phoneticQueryTokens.size > 1 && phoneticQueryTokens.all { word ->
        tokenMatches(word, phoneticTokens + phoneticAliases.flatMap { it.split(' ') })
    }
    return when {
        normTitle == q || normAliases.any { it == q } -> 0
        normQ.isNotEmpty() && (phoneticTitle == normQ || phoneticAliases.any { it == normQ }) -> 0
        normTitle.startsWith(q) || normAliases.any { it.startsWith(q) } -> 1
        normQ.isNotEmpty() && (phoneticTitle.startsWith(normQ) || phoneticAliases.any { it.startsWith(normQ) }) -> 1
        titleTokens.any { it.startsWith(q) } -> 2
        normQ.isNotEmpty() && phoneticTokens.any { it.startsWith(normQ) } -> 2
        normTitle.contains(q) || normAliases.any { it.contains(q) } -> 3
        normQ.isNotEmpty() && (phoneticTitle.contains(normQ) || phoneticAliases.any { it.contains(normQ) }) -> 3
        allTokensMatch || allPhoneticTokensMatch -> 3
        maxTypos > 0 && titleTokens.any { token ->
            token.length >= 4 && abs(token.length - q.length) <= maxTypos && placeEditDistance(q, token) <= maxTypos
        } -> 4
        maxTypos > 0 && normQ.length >= 4 && phoneticTokens.any { token ->
            token.length >= 4 && abs(token.length - normQ.length) <= maxTypos && placeEditDistance(normQ, token) <= maxTypos
        } -> 4
        maxTypos > 0 && abs(normTitle.length - q.length) <= maxTypos && placeEditDistance(q, normTitle) <= maxTypos -> 4
        maxTypos > 0 && normQ.length >= 4 && abs(phoneticTitle.length - normQ.length) <= maxTypos &&
            placeEditDistance(normQ, phoneticTitle) <= maxTypos -> 4
        q.length >= 3 && normSub.contains(q) -> 5
        else -> null
    }
}

internal fun searchOfflinePakistanPlaces(rawQuery: String, limit: Int = 6): List<PlacePoint> {
    val q = rawQuery.trim()
    if (q.length < 2) return emptyList()
    return pakistanPlaceSeeds.mapNotNull { seed ->
        placeMatchScore(q, seed.title, seed.subtitle, seed.aliases)?.let { score -> score to seed }
    }
        .sortedWith(compareBy({ it.first }, { it.second.title.length }))
        .take(limit)
        .map { (_, s) -> PlacePoint(s.title, s.subtitle, s.lat, s.lon) }
}

private suspend fun fetchUrlText(url: String): String? {
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", TRIP_USER_AGENT)
        .header("Accept", "application/json")
        .build()
    return suspendCancellableCoroutine { cont ->
        val call = routingHttpClient.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val text = try {
                    response.use { res -> if (res.isSuccessful) res.body?.string() else null }
                } catch (_: Exception) {
                    null
                }
                if (cont.isActive) cont.resume(text)
            }
        })
    }
}

private suspend fun fetchPhotonPlaces(
    query: String,
    biasLat: Double? = null,
    biasLon: Double? = null
): List<PlacePoint> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val centerLat = biasLat ?: 30.3753
    val centerLon = biasLon ?: 69.3451
    // Photon is built specifically for OpenStreetMap fuzzy type-ahead search.
    val url = "https://photon.komoot.io/api/?q=$encoded&limit=10&lang=en&lat=$centerLat&lon=$centerLon&bbox=60.87,23.63,77.84,37.10"
    val body = fetchUrlText(url) ?: return emptyList()
    return try {
        parsePhotonPlaces(body)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

private suspend fun fetchNominatimPlaces(query: String): List<PlacePoint> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = "https://nominatim.openstreetmap.org/search?q=$encoded&countrycodes=pk&format=jsonv2&limit=6&addressdetails=1&accept-language=en"
    val body = fetchUrlText(url) ?: return emptyList()
    return try {
        parseNominatimPlaces(body)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

internal fun parseNominatimPlaces(body: String): List<PlacePoint> {
    val array = JsonParser.parseString(body).asJsonArray
    return array.mapNotNull { raw ->
        val obj = raw.asJsonObject
        val lat = obj.text("lat").toDoubleOrNull() ?: return@mapNotNull null
        val lon = obj.text("lon").toDoubleOrNull() ?: return@mapNotNull null
        if (!lat.isFinite() || !lon.isFinite() || lat !in 23.0..38.0 || lon !in 60.0..78.0) return@mapNotNull null
        val addr = obj.getAsJsonObject("address")
        val title = obj.text("name").ifBlank {
            addr?.let {
                it.text("suburb").ifBlank {
                    it.text("town").ifBlank {
                        it.text("village").ifBlank { it.text("city") }
                    }
                }
            }.orEmpty()
        }.ifBlank {
            obj.text("display_name").substringBefore(',').trim()
        }.trim()
        if (title.isBlank()) return@mapNotNull null
        val details = buildList {
            addr?.let {
                add(it.text("suburb"))
                add(it.text("city").ifBlank { it.text("town").ifBlank { it.text("village") } })
                add(it.text("county").ifBlank { it.text("state_district") })
                add(it.text("state"))
            }
            add("Pakistan")
        }.filter { it.isNotBlank() && !it.equals(title, ignoreCase = true) }.distinct()
        PlacePoint(title, details.joinToString(", "), lat, lon)
    }
}

internal fun parsePhotonPlaces(body: String): List<PlacePoint> {
    val features = JsonParser.parseString(body).asJsonObject.items("features")
    return features.mapNotNull { raw ->
        val feature = raw.asJsonObject
        val props = feature.getAsJsonObject("properties") ?: return@mapNotNull null
        val country = props.text("countrycode").uppercase(Locale.US)
        if (country.isNotEmpty() && country != "PK") return@mapNotNull null
        val coords = feature.getAsJsonObject("geometry")?.items("coordinates") ?: return@mapNotNull null
        if (coords.size < 2) return@mapNotNull null
        val lon = coords[0].asDouble
        val lat = coords[1].asDouble
        if (!lat.isFinite() || !lon.isFinite() || lat !in 23.0..38.0 || lon !in 60.0..78.0) return@mapNotNull null
        val title = props.text("name").ifBlank {
            props.text("city").ifBlank { props.text("district") }
        }.trim()
        if (title.isBlank()) return@mapNotNull null
        val details = listOf(
            props.text("district"),
            props.text("city"),
            props.text("county"),
            props.text("state"),
            "Pakistan"
        ).filter { it.isNotBlank() && !it.equals(title, ignoreCase = true) }.distinct()
        PlacePoint(title, details.joinToString(", "), lat, lon)
    }
}

internal fun dedupePlaces(places: List<PlacePoint>, thresholdDeg: Double = 0.002): List<PlacePoint> {
    val result = mutableListOf<PlacePoint>()
    for (place in places) {
        if (result.none { abs(it.lat - place.lat) <= thresholdDeg && abs(it.lon - place.lon) <= thresholdDeg }) {
            result.add(place)
        }
    }
    return result
}

internal fun rankPlaceCandidates(
    query: String,
    candidates: List<PlacePoint>,
    biasLat: Double? = null,
    biasLon: Double? = null,
    limit: Int = 8
): List<PlacePoint> {
    val deduped = dedupePlaces(candidates, thresholdDeg = 0.002)
    return deduped.mapIndexed { index, place ->
        val score = placeMatchScore(query, place.title, place.subtitle) ?: 6
        val distBucket = if (biasLat != null && biasLon != null) {
            val anchor = PlacePoint("", "", biasLat, biasLon)
            (haversineKm(anchor, place) / 100.0).toInt().coerceAtMost(20)
        } else 0
        Triple(score, distBucket, index to place)
    }
        .sortedWith(compareBy({ it.first }, { it.second }, { it.third.first }))
        .map { it.third.second }
        .take(limit)
}

@Suppress("DEPRECATION")
private fun queryAndroidGeocoder(context: Context, cleaned: String): List<PlacePoint> {
    if (!Geocoder.isPresent()) return emptyList()
    return try {
        Geocoder(context, Locale.ENGLISH)
            .getFromLocationName("$cleaned, Pakistan", 8)
            .orEmpty()
            .filter { it.countryCode == "PK" && it.hasLatitude() && it.hasLongitude() }
            .map { addr ->
                val title = addr.featureName ?: addr.subLocality ?: addr.locality ?: cleaned
                val details = listOfNotNull(addr.locality, addr.subAdminArea, addr.adminArea, "Pakistan")
                    .filterNot { it.equals(title, ignoreCase = true) }.distinct()
                PlacePoint(title, details.joinToString(", "), addr.latitude, addr.longitude)
            }
    } catch (_: Exception) {
        emptyList()
    }
}

internal suspend fun searchPakistanPlaces(
    context: Context,
    rawQuery: String,
    biasLat: Double? = null,
    biasLon: Double? = null
): List<PlacePoint> =
    withContext(Dispatchers.IO) {
        resolveGoogleMapsLink(rawQuery)?.let { return@withContext listOf(it) }
        if (containsMapsLinkOrCoords(rawQuery)) return@withContext emptyList()
        val cleaned = rawQuery.trim().removeSuffix("Pakistan").trimEnd(' ', ',')
        if (cleaned.length < 2) return@withContext emptyList()
        val seedOffline = searchOfflinePakistanPlaces(cleaned, limit = 5)
        val dbOffline = PakistanPlacesDb.search(context, cleaned, limit = 8, biasLat = biasLat, biasLon = biasLon)
        val offline = dedupePlaces(seedOffline + dbOffline).take(8)
        if (cleaned.length < 3) return@withContext offline

        // 1) Fuzzy type-ahead autocomplete via Photon (OpenStreetMap).
        val photon = fetchPhotonPlaces(cleaned, biasLat, biasLon)
        currentCoroutineContext().ensureActive()

        val strongPhotonCount = photon.count { place ->
            val score = placeMatchScore(cleaned, place.title, place.subtitle)
            score != null && score <= 3
        }

        // 2) Don't stop at a weak/sparse Photon response: query Nominatim + Android Geocoder in parallel.
        val extraOnline = if (strongPhotonCount < 3) {
            val nominatimJob = async { fetchNominatimPlaces(cleaned) }
            val geocoderJob = async { queryAndroidGeocoder(context, cleaned) }
            val combined = nominatimJob.await() + geocoderJob.await()
            currentCoroutineContext().ensureActive()
            combined
        } else {
            emptyList()
        }

        rankPlaceCandidates(
            query = cleaned,
            candidates = offline + photon + extraOnline,
            biasLat = biasLat,
            biasLon = biasLon,
            limit = 8
        )
    }
