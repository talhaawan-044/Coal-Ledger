package com.example.awancoalledger.ui.screens

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

private const val PK_LAT_MIN = 23.0
private const val PK_LAT_MAX = 38.0
private const val PK_LON_MIN = 60.0
private const val PK_LON_MAX = 78.0

private val SHORT_MAPS_URL_REGEX = Regex(
    """https?://(?:maps\.app\.goo\.gl|goo\.gl/maps)/[A-Za-z0-9._\-/?=&%]+""",
    RegexOption.IGNORE_CASE
)

private val ANY_MAPS_URL_REGEX = Regex(
    """(?:https?://(?:www\.|maps\.)?google\.[a-z.]+/maps[^\s]*|geo:[^\s]+)""",
    RegexOption.IGNORE_CASE
)

private val DATA_PIN_COORDS_REGEX = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")
private val AT_COORDS_REGEX = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")
private val QUERY_PARAM_COORDS_REGEX = Regex(
    """[?&](?:q|query|ll|center|destination|saddr|daddr)=(?:loc:)?(-?\d+(?:\.\d+)?)(?:%2C|,|\s)+(-?\d+(?:\.\d+)?)""",
    RegexOption.IGNORE_CASE
)
private val GEO_URI_COORDS_REGEX = Regex(
    """^geo:(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""",
    RegexOption.IGNORE_CASE
)
private val GEO_URI_LABEL_REGEX = Regex("""\(([^)]+)\)""")
private val PLACE_PATH_NAME_REGEX = Regex("""/maps/(?:place|search)/([^/?@#]+)""", RegexOption.IGNORE_CASE)
private val RAW_PAIR_REGEX = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*[,\s]\s*(-?\d+(?:\.\d+)?)\s*$""")
private val DMS_REGEX = Regex(
    """(\d{1,3})[°\s]+(\d{1,2})['′\s]+(\d{1,2}(?:\.\d+)?)["″]?\s*([NS])[\s,]+(\d{1,3})[°\s]+(\d{1,2})['′\s]+(\d{1,2}(?:\.\d+)?)["″]?\s*([EW])""",
    RegexOption.IGNORE_CASE
)

private const val OLC_ALPHABET = "23456789CFGHJMPQRVWX"
private val OLC_STEPS = doubleArrayOf(20.0, 1.0, 0.05, 0.0025, 0.000125)
private val FULL_PLUS_CODE_REGEX = Regex(
    """\b([23456789CFGHJMPQRVWX]{8}\+[23456789CFGHJMPQRVWX]{2,3})\b""",
    RegexOption.IGNORE_CASE
)
private val SHORT_PLUS_CODE_REGEX = Regex(
    """\b([23456789CFGHJMPQRVWX]{4,6}\+[23456789CFGHJMPQRVWX]{2,3})\b""",
    RegexOption.IGNORE_CASE
)
private val STATIC_MAP_MARKERS_REGEX = Regex(
    """markers=(?:[^&"'\s<>]*%7C|\|)?(-?\d+(?:\.\d+)?)(?:%2C|,)(-?\d+(?:\.\d+)?)""",
    RegexOption.IGNORE_CASE
)
private val HTML_PIN_COORDS_REGEX = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")

internal fun mapsFetchUrl(raw: String): HttpUrl? {
    val url = raw.toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    val host = url.host.removePrefix("www.").removePrefix("maps.")
    return url.takeIf {
        url.host == "maps.app.goo.gl" || (url.host == "goo.gl" && url.encodedPath.startsWith("/maps/")) ||
            host in setOf("google.com", "google.com.pk", "google.co.uk", "google.ae", "google.co.in")
    }
}

internal val mapsRedirectClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            var request = chain.request()
            // Validate every redirect before making a connection to its destination.
            repeat(6) {
                val response = chain.proceed(request)
                if (!response.isRedirect) return@addInterceptor response
                val next = response.use { it.header("Location")?.let(request.url::resolve) }
                val url = next?.let { mapsFetchUrl(it.toString()) }
                    ?: throw IOException("Unsupported Maps redirect")
                request = request.newBuilder().url(url).build()
            }
            throw IOException("Too many Maps redirects")
        }
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
}

internal fun isPakistanCoord(lat: Double, lon: Double): Boolean =
    lat.isFinite() && lon.isFinite() && lat in PK_LAT_MIN..PK_LAT_MAX && lon in PK_LON_MIN..PK_LON_MAX

private fun formatCoord(v: Double): String = String.format(Locale.US, "%.5f", v)

private fun decodeUrlText(raw: String): String = try {
    URLDecoder.decode(raw.replace('+', ' '), "UTF-8")
} catch (_: Exception) {
    raw.replace('+', ' ')
}

internal fun extractSharedLabel(raw: String): String? {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val textLine = lines.firstOrNull { line ->
        !line.contains("http://", true) &&
            !line.contains("https://", true) &&
            !line.startsWith("geo:", true)
    } ?: return null
    val cleaned = textLine
        .removePrefix("Dropped pin")
        .trim(' ', '-', '·', ':')
    return cleaned.takeIf { it.length in 2..80 }
}

internal fun containsMapsLinkOrCoords(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    return SHORT_MAPS_URL_REGEX.containsMatchIn(trimmed) ||
        ANY_MAPS_URL_REGEX.containsMatchIn(trimmed) ||
        parseDirectCoordinates(trimmed) != null
}

internal fun parseDirectCoordinates(raw: String): PlacePoint? {
    val trimmed = raw.trim()
    RAW_PAIR_REGEX.matchEntire(trimmed)?.let { m ->
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        if (!isPakistanCoord(lat, lon)) return null
        return PlacePoint("${m.groupValues[1]}, ${m.groupValues[2]}", "Coordinates · verify location", lat, lon)
    }
    DMS_REGEX.find(trimmed)?.let { m ->
        val latDeg = m.groupValues[1].toDoubleOrNull() ?: return null
        val latMin = m.groupValues[2].toDoubleOrNull() ?: return null
        val latSec = m.groupValues[3].toDoubleOrNull() ?: return null
        val latSign = if (m.groupValues[4].equals("S", true)) -1.0 else 1.0
        val lonDeg = m.groupValues[5].toDoubleOrNull() ?: return null
        val lonMin = m.groupValues[6].toDoubleOrNull() ?: return null
        val lonSec = m.groupValues[7].toDoubleOrNull() ?: return null
        val lonSign = if (m.groupValues[8].equals("W", true)) -1.0 else 1.0
        val lat = latSign * (latDeg + latMin / 60.0 + latSec / 3600.0)
        val lon = lonSign * (lonDeg + lonMin / 60.0 + lonSec / 3600.0)
        if (!isPakistanCoord(lat, lon)) return null
        return PlacePoint(
            "${formatCoord(lat)}, ${formatCoord(lon)}",
            "Coordinates · verify location",
            lat,
            lon
        )
    }
    return null
}

private fun encodeOlcPrefix(lat: Double, lon: Double, length: Int): String {
    var remLat = (lat + 90.0).coerceIn(0.0, 179.999999)
    var remLon = (lon + 180.0).coerceIn(0.0, 359.999999)
    val sb = StringBuilder(length)
    var i = 0
    while (i < length / 2 && i < OLC_STEPS.size) {
        val step = OLC_STEPS[i]
        val latDigit = (remLat / step).toInt().coerceIn(0, 19)
        val lonDigit = (remLon / step).toInt().coerceIn(0, 19)
        remLat -= latDigit * step
        remLon -= lonDigit * step
        sb.append(OLC_ALPHABET[latDigit])
        sb.append(OLC_ALPHABET[lonDigit])
        i++
    }
    return sb.toString()
}

internal fun decodeFullPlusCode(rawCode: String): Pair<Double, Double>? {
    val clean = rawCode.trim().uppercase(Locale.US)
    val plusIdx = clean.indexOf('+')
    if (plusIdx != 8) return null
    val digits = clean.replace("+", "")
    if (digits.length < 10 || digits.any { it !in OLC_ALPHABET }) return null

    var lat = -90.0
    var lon = -180.0
    var pairCount = 0
    while (pairCount < 5 && pairCount * 2 + 1 < digits.length) {
        val step = OLC_STEPS[pairCount]
        lat += OLC_ALPHABET.indexOf(digits[pairCount * 2]) * step
        lon += OLC_ALPHABET.indexOf(digits[pairCount * 2 + 1]) * step
        pairCount++
    }
    var latHeight = OLC_STEPS[pairCount - 1]
    var lonWidth = OLC_STEPS[pairCount - 1]

    if (digits.length >= 11) {
        val idx = OLC_ALPHABET.indexOf(digits[10])
        latHeight /= 5.0
        lonWidth /= 4.0
        lat += (idx / 4) * latHeight
        lon += (idx % 4) * lonWidth
    }
    val centerLat = lat + latHeight / 2.0
    val centerLon = lon + lonWidth / 2.0
    return if (isPakistanCoord(centerLat, centerLon)) centerLat to centerLon else null
}

internal fun decodeShortPlusCode(rawShortCode: String, refLat: Double, refLon: Double): Pair<Double, Double>? {
    val clean = rawShortCode.trim().uppercase(Locale.US)
    val plusIdx = clean.indexOf('+')
    if (plusIdx !in 4..6 || plusIdx % 2 != 0) return null
    val prefixLen = 8 - plusIdx
    val prefix = encodeOlcPrefix(refLat, refLon, prefixLen)
    val (rawLat, rawLon) = decodeFullPlusCode(prefix + clean) ?: return null
    val resolution = OLC_STEPS[(prefixLen / 2) - 1]
    val halfRes = resolution / 2.0

    var lat = rawLat
    var lon = rawLon
    if (refLat + halfRes < lat) lat -= resolution
    else if (refLat - halfRes > lat) lat += resolution
    if (refLon + halfRes < lon) lon -= resolution
    else if (refLon - halfRes > lon) lon += resolution

    return if (isPakistanCoord(lat, lon)) lat to lon else null
}

internal fun extractHtmlExactPinCoords(html: String): Pair<Double, Double>? {
    // Only accept exact pin markers (!3d...!4d... or staticmap markers=LAT,LON).
    // NEVER use bare staticmap?center=... because Google populates it with the user's IP city center.
    HTML_PIN_COORDS_REGEX.find(html)?.let { m ->
        val lat = m.groupValues[1].toDoubleOrNull()
        val lon = m.groupValues[2].toDoubleOrNull()
        if (lat != null && lon != null && isPakistanCoord(lat, lon)) return lat to lon
    }
    STATIC_MAP_MARKERS_REGEX.find(html)?.let { m ->
        val lat = m.groupValues[1].toDoubleOrNull()
        val lon = m.groupValues[2].toDoubleOrNull()
        if (lat != null && lon != null && isPakistanCoord(lat, lon)) return lat to lon
    }
    return null
}

private fun cleanPlaceLabel(rawLabel: String?): String? {
    val text = rawLabel?.trim() ?: return null
    val withoutCode = text
        .replace(FULL_PLUS_CODE_REGEX, "")
        .replace(SHORT_PLUS_CODE_REGEX, "")
        .trim(' ', ',', '-', '·')
    return withoutCode.takeIf { it.isNotBlank() } ?: text.takeIf { it.isNotBlank() }
}

internal fun extractPlaceLabelFromUrl(url: String): String? =
    PLACE_PATH_NAME_REGEX.find(url)?.groupValues?.get(1)
        ?.let(::decodeUrlText)
        ?.takeIf { it.isNotBlank() && !RAW_PAIR_REGEX.matches(it) && !it.startsWith("@") }

/**
 * Parses a full Google Maps URL, geo: URI, full Plus Code, DMS coordinates, or raw "lat, lon" string.
 * Returns null for short links (maps.app.goo.gl / goo.gl/maps) that need network redirect resolution.
 */
internal fun parseMapsLocation(raw: String, fallbackLabel: String? = null): PlacePoint? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    if (ANY_MAPS_URL_REGEX.find(trimmed)?.value?.toHttpUrlOrNull()?.isDirections() == true) return null
    parseDirectCoordinates(trimmed)?.let { return it }

    // Full 8+2/3 Plus Code directly (works 100% offline).
    if (!trimmed.contains("http://", true) && !trimmed.contains("https://", true) && !trimmed.startsWith("geo:", true)) {
        FULL_PLUS_CODE_REGEX.find(trimmed)?.let { m ->
            val (lat, lon) = decodeFullPlusCode(m.groupValues[1]) ?: return@let
            val title = cleanPlaceLabel(trimmed) ?: m.groupValues[1].uppercase(Locale.US)
            return PlacePoint(title, "Plus Code pin · Pakistan", lat, lon)
        }
    }

    val url = ANY_MAPS_URL_REGEX.find(trimmed)?.value ?: return null
    val labelFromText = fallbackLabel ?: extractSharedLabel(trimmed)

    // geo:lat,lon or geo:0,0?q=lat,lon(Label)
    if (url.startsWith("geo:", true)) {
        val label = GEO_URI_LABEL_REGEX.find(url)?.groupValues?.get(1)?.let(::decodeUrlText)
            ?: labelFromText
        QUERY_PARAM_COORDS_REGEX.find(url)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return null
            val lon = m.groupValues[2].toDoubleOrNull() ?: return null
            if (isPakistanCoord(lat, lon)) {
                val title = label?.takeIf { it.isNotBlank() } ?: "${formatCoord(lat)}, ${formatCoord(lon)}"
                return PlacePoint(title, "Pinned location · Pakistan", lat, lon)
            }
        }
        GEO_URI_COORDS_REGEX.find(url)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return null
            val lon = m.groupValues[2].toDoubleOrNull() ?: return null
            if (isPakistanCoord(lat, lon) && !(lat == 0.0 && lon == 0.0)) {
                val title = label?.takeIf { it.isNotBlank() } ?: "${formatCoord(lat)}, ${formatCoord(lon)}"
                return PlacePoint(title, "Pinned location · Pakistan", lat, lon)
            }
        }
        return null
    }

    val urlLabel = extractPlaceLabelFromUrl(url)
    val title = cleanPlaceLabel(labelFromText ?: urlLabel)

    // Prefer exact pin coordinates (!3dLAT!4dLON) over viewport center (@LAT,LON).
    val match = DATA_PIN_COORDS_REGEX.find(url)
        ?: QUERY_PARAM_COORDS_REGEX.find(url)
        ?: AT_COORDS_REGEX.find(url)

    if (match != null) {
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        if (!isPakistanCoord(lat, lon)) return null
        return PlacePoint(
            title = title ?: "${formatCoord(lat)}, ${formatCoord(lon)}",
            subtitle = "Google Maps pin · verify location",
            lat = lat,
            lon = lon
        )
    }

    // Full Plus Code embedded inside the /maps/place/... URL path.
    urlLabel?.let { rawUrlLabel ->
        FULL_PLUS_CODE_REGEX.find(rawUrlLabel)?.let { m ->
            val (lat, lon) = decodeFullPlusCode(m.groupValues[1]) ?: return@let
            return PlacePoint(
                title = title ?: m.groupValues[1].uppercase(Locale.US),
                subtitle = "Google Maps pin · verify location",
                lat = lat,
                lon = lon
            )
        }
    }

    return null
}

internal data class MapsLinkResolution(
    val place: PlacePoint?,
    val nameHint: String? = null,
    val directions: Directions? = null,
    val retryLink: String? = null
)

/**
 * Resolves a redirect URL + optional HTML body using ONLY exact pin coordinates
 * (URL coords, full Plus Codes, !3d...!4d..., or staticmap markers=LAT,LON).
 * Never falls back to bare staticmap?center= because that reflects the caller's IP city, not the pin.
 */
internal fun parseResolvedMapsPage(
    resolvedUrl: String,
    htmlBody: String?,
    fallbackLabel: String? = null
): PlacePoint? {
    parseMapsLocation(resolvedUrl, fallbackLabel)?.let { return it }

    val urlLabel = extractPlaceLabelFromUrl(resolvedUrl)
    val cleanTitle = cleanPlaceLabel(fallbackLabel ?: urlLabel)
    val exactHtmlPin = htmlBody?.let(::extractHtmlExactPinCoords)

    if (exactHtmlPin != null) {
        return PlacePoint(
            title = cleanTitle ?: "${formatCoord(exactHtmlPin.first)}, ${formatCoord(exactHtmlPin.second)}",
            subtitle = "Google Maps pin · verify location",
            lat = exactHtmlPin.first,
            lon = exactHtmlPin.second
        )
    }

    return null
}

internal fun shortMapsLink(raw: String) = SHORT_MAPS_URL_REGEX.find(raw)?.value?.takeIf { mapsFetchUrl(it) != null }

internal fun findAnyMapsUrl(raw: String): String? = ANY_MAPS_URL_REGEX.find(raw)?.value

internal suspend fun resolveGoogleMapsLinkWithHint(
    raw: String, importDirections: Boolean = false, client: OkHttpClient = mapsRedirectClient
): MapsLinkResolution =
    withContext(Dispatchers.IO) {
        val label = extractSharedLabel(raw)
        val direct = ANY_MAPS_URL_REGEX.find(raw)?.value?.toHttpUrlOrNull()
        direct?.let(::parseDirections)?.let {
            return@withContext MapsLinkResolution(null, directions = it.takeIf { importDirections })
        }
        if (!importDirections || !SHORT_MAPS_URL_REGEX.containsMatchIn(raw)) {
            parseMapsLocation(raw, label)?.let { return@withContext MapsLinkResolution(it, it.title) }
        }

        val targetUrl = SHORT_MAPS_URL_REGEX.find(raw)?.value
            ?: ANY_MAPS_URL_REGEX.find(raw)?.value
            ?: return@withContext MapsLinkResolution(null, cleanPlaceLabel(label))

        val url = mapsFetchUrl(targetUrl) ?: return@withContext MapsLinkResolution(null, cleanPlaceLabel(label))
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", TRIP_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val fetched = try {
            suspendCancellableCoroutine<Pair<String, String?>?> { cont ->
                val call = client.newCall(request)
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val result = try {
                            response.use { res ->
                                val finalUrl = res.request.url.toString()
                                val body = if (!res.request.url.isDirections() && parseMapsLocation(finalUrl, label) == null) {
                                    res.peekBody(512L * 1024).string()
                                } else null
                                finalUrl to body
                            }
                        } catch (_: Exception) {
                            null
                        }
                        if (cont.isActive) cont.resume(result)
                    }
                })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return@withContext MapsLinkResolution(null, cleanPlaceLabel(label),
            retryLink = targetUrl.takeIf { importDirections && SHORT_MAPS_URL_REGEX.matches(it) })

        fetched.first.toHttpUrlOrNull()?.let(::parseDirections)?.let {
            return@withContext MapsLinkResolution(null, directions = it.takeIf { importDirections })
        }
        val resolved = parseResolvedMapsPage(fetched.first, fetched.second, label)
        val hint = cleanPlaceLabel(label ?: extractPlaceLabelFromUrl(fetched.first))
        MapsLinkResolution(resolved, resolved?.title ?: hint)
    }

internal suspend fun resolveGoogleMapsLink(raw: String): PlacePoint? =
    resolveGoogleMapsLinkWithHint(raw).place
