package com.example.awancoalledger.ui.screens

import androidx.compose.runtime.*
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.FuelEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder

internal enum class DistanceSource { NONE, ROAD, APPROXIMATE, COPIED, MANUAL }

internal fun formatTripKm(value: Double): String {
    if (!value.isFinite() || value <= 0) return ""
    val scale = if (value >= 100) 1 else 2
    return BigDecimal.valueOf(value)
        .setScale(scale, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
}

internal fun formatDuration(minutes: Int): String {
    val hrs = minutes / 60
    val mins = minutes % 60
    return when {
        hrs > 0 && mins > 0 -> "~${hrs}h ${mins}m"
        hrs > 0 -> "~${hrs}h"
        else -> "~${mins.coerceAtLeast(1)}m"
    }
}

private val HIGHWAY_LABEL_REGEX = Regex(
    "^([MNEL][- ]?\\d+(\\s+(Motorway|Highway|Hwy|Expressway)(\\s*\\([^)]+\\))?)?|GT Road\\s*\\(N-5\\)|Makran Coastal Hwy\\s*\\(N-10\\)|RCD Highway\\s*\\(N-25\\)|Karakoram Highway\\s*\\(N-35\\)|Quetta[–-]Taftan Hwy\\s*\\(N-40\\)|Nowshera[–-]Chitral Rd\\s*\\(N-45\\)|Kuchlak[–-]DI Khan Hwy\\s*\\(N-50\\)|Indus Highway\\s*\\(N-55\\)|Sukkur[–-]Quetta Hwy\\s*\\(N-65\\)|Multan[–-]Qila Saifullah\\s*\\(N-70\\)|Murree Expressway\\s*\\(E-75\\)|Hazara Expressway\\s*\\(E-35\\)|Rough (non-motorway (road )?|road )estimate)$",
    RegexOption.IGNORE_CASE
)

internal fun splitSavedVia(rawVia: String?): Pair<String, String> {
    val parts = rawVia
        ?.split("·")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty()
    if (parts.isEmpty()) return "" to ""
    if (parts.size == 1) {
        val single = parts.first()
        return if (HIGHWAY_LABEL_REGEX.matches(single)) "" to single else single to ""
    }
    val last = parts.last()
    return if (HIGHWAY_LABEL_REGEX.matches(last)) {
        parts.dropLast(1).joinToString(" · ") to last
    } else {
        parts.joinToString(" · ") to ""
    }
}

private fun FuelTrip.savedViaParts(): Pair<String, String> {
    if (tripSource == null) return splitSavedVia(tripVia)
    val label = tripRoadLabel.orEmpty()
    val stop = tripVia.orEmpty()
    return when {
        label.isBlank() -> stop to ""
        stop == label -> "" to label
        else -> stop.removeSuffix(" · $label") to label
    }
}

// Before schema 28, a saved estimate was always linked.
private val FuelTrip.wasLinked get() = tripOdometerEstimated == true && tripOdometerLinked != false

internal class TripOdometer(initial: String, trip: FuelTrip?) {
    private var manual by mutableStateOf(if (trip?.tripOdometerEstimated == true) "" else initial)
    private var frozen by mutableStateOf(initial.takeIf { trip?.tripOdometerEstimated == true })
    var linked by mutableStateOf(trip?.wasLinked == true)
        private set
    val estimated get() = linked || frozen != null

    fun display(active: Boolean, base: Double, km: Double?): String = when {
        !active -> manual
        linked && base > 0 -> km?.let { formatRoundedNumber(base + it, 0) }.orEmpty()
        else -> frozen ?: manual
    }

    fun changeLink(next: Boolean, displayed: String) {
        if (!next && linked) frozen = displayed
        linked = next
    }

    fun enterReading(text: String) {
        manual = text
        linked = false
        frozen = null
    }
}

internal fun tripOdometerBase(entry: FuelEntry?, previous: List<FuelEntry>, current: Double): Double {
    if (entry == null) return current
    if (entry.trip?.wasLinked == true) {
        // Preserve the fractional remainder so reopening a half-km trip cannot add a km.
        val originalBase = entry.mileage - entry.trip.tripKm
        if (originalBase > 0) return originalBase
    }
    return previous.asSequence()
        .filter { it.vehicleId == entry.vehicleId && it.id != entry.id && it.mileage > 0 && it.mileage < entry.mileage }
        .maxOfOrNull { it.mileage } ?: 0.0
}

internal class RouteRequest(
    val start: PlacePoint, val end: PlacePoint, val via: PlacePoint?,
    val avoidMotorways: Boolean, val refresh: Boolean
)

internal class TripDraft(existing: FuelTrip?, defaultAvoidMotorways: Boolean = false) {
    val transport = TransportInputs(existing?.tripCosts)
    val fuelInputs = FuelAssumptions().apply {
        val costs = existing?.tripCosts
        outward = costs?.outboundKmL?.let(::formatEditableNumber).orEmpty()
        returning = costs?.returnKmL?.let(::formatEditableNumber).orEmpty()
        tonnes = costs?.tonnes?.let(::formatEditableNumber).orEmpty()
    }

    var imported by mutableStateOf<OfflineRoute?>(null)
        private set
    var outboundKm by mutableStateOf(existing?.tripOutboundKm)
        private set

    fun fuelModel(average: Double, price: Double?) = fuelInputs.model(average, transport.price(price)).copy(outboundKm = outboundKm)

    fun forSave(average: Double, price: Double?, odometer: TripOdometer): FuelTrip? {
        val trip = value() ?: return null
        val costs = if (transport.enabled) {
            transport.snapshot(trip.tripKm, isRoundTrip, fuelModel(average, price), fuelInputs.tonnes) ?: return null
        } else null
        return trip.copy(
            tripOdometerEstimated = odometer.estimated,
            tripOdometerLinked = odometer.linked,
            tripCosts = costs
        )
    }

    fun saveBlockReason(average: Double, price: Double?): String? {
        if (!enabled) return null
        if (request != null) return "Route lookup is still running. Wait a moment or enter km manually."
        if (from.isBlank() || to.isBlank()) return "Enter both From and To places for the trip."
        val km = parsedKm() ?: return "Enter a positive trip distance (km)."
        if (transport.enabled && transport.snapshot(km, isRoundTrip, fuelModel(average, price), fuelInputs.tonnes) == null) {
            return "Transport & profit needs a fuel amount (or fuel price + km/L) and valid fees."
        }
        return null
    }

    private val initialVia = existing?.savedViaParts()
    var enabled by mutableStateOf(existing != null)
    var from by mutableStateOf(existing?.tripFrom.orEmpty())
        private set
    var to by mutableStateOf(existing?.tripTo.orEmpty())
        private set
    var viaText by mutableStateOf(initialVia?.first.orEmpty())
        private set
    var showVia by mutableStateOf(viaText.isNotEmpty())
    var origin by mutableStateOf<PlacePoint?>(null)
        private set
    var destination by mutableStateOf<PlacePoint?>(null)
        private set
    var viaPoint by mutableStateOf<PlacePoint?>(null)
        private set
    var isRoundTrip by mutableStateOf(existing?.isRoundTrip == true)
        private set
    var avoidMotorways by mutableStateOf(existing?.tripAvoidMotorways ?: defaultAvoidMotorways)
        private set
    var distance by mutableStateOf(existing?.tripKm?.let(::formatEditableNumber).orEmpty())
        private set
    var availableRoutes by mutableStateOf<List<RouteEstimate>>(emptyList())
        private set
    var selectedRouteIndex by mutableIntStateOf(0)
        private set
    var request by mutableStateOf<RouteRequest?>(null, referentialEqualityPolicy())
        private set
    var nearbyRoute by mutableStateOf<OfflineRoute?>(null)
        private set
    var routeFailed by mutableStateOf(false)
        private set
    var message by mutableStateOf(if (existing == null) "" else "Saved trip · check distance after editing.")
        private set
    private var source = if (existing?.tripSource == "MANUAL") DistanceSource.MANUAL else DistanceSource.NONE
    private var savedSource = existing?.tripSource
    private var roadLabel = initialVia?.second.orEmpty()
    private var motorway = existing?.let {
        it.tripMotorway ?: if (it.tripSource == null) isMotorwayTrip(it).takeIf { value -> value } else null
    }
    private var oneWayKm = existing?.tripOutboundKm ?: existing?.tripKm?.div(multiplier)
    private val multiplier get() = if (isRoundTrip) 2.0 else 1.0
    val canRoute get() = origin != null && destination != null && (viaText.isBlank() || viaPoint != null)

    fun parsedKm() = parseFlexibleNumber(distance)?.takeIf { it > 0 }

    fun value(): FuelTrip? {
        if (from.isBlank() || to.isBlank() || request != null) return null
        val km = parsedKm() ?: return null
        val via = listOf(viaText.trim(), roadLabel).filter(String::isNotBlank).joinToString(" · ")
        return FuelTrip(
            from.trim(), to.trim(), km, via.ifEmpty { null }, isRoundTrip,
            tripSource = savedSource ?: source.takeUnless { it == DistanceSource.NONE }?.name,
            tripRoadLabel = roadLabel.ifBlank { null },
            tripMotorway = motorway,
            tripAvoidMotorways = avoidMotorways,
            tripOutboundKm = outboundKm
        )
    }

    private fun clearOptions() {
        imported = null
        outboundKm = null
        request = null
        nearbyRoute = null
        routeFailed = false
        availableRoutes = emptyList()
        selectedRouteIndex = 0
        roadLabel = ""
        motorway = null
        savedSource = null
        message = ""
    }

    // A derived distance belongs to one itinerary. Manual kilometres belong to the driver.
    private fun itineraryChanged(refresh: Boolean = false) {
        clearOptions()
        if (source == DistanceSource.MANUAL && !refresh) {
            message = "Keeping manual distance. Recalculate to replace it."
            return
        }
        if (source != DistanceSource.MANUAL) {
            distance = ""
            oneWayKm = null
            source = DistanceSource.NONE
        }
        if (canRoute) {
            request = RouteRequest(requireNotNull(origin), requireNotNull(destination), viaPoint, avoidMotorways, refresh)
            message = if (avoidMotorways) "Looking for routes avoiding motorways…" else "Finding driving routes…"
        } else if (viaText.isNotBlank() && viaPoint == null) {
            message = "Select the stop from suggestions or enter the full distance manually."
        }
    }

    fun clearImported() {
        if (imported == null) return
        origin = null
        destination = null
        viaPoint = null
        from = ""
        to = ""
        viaText = ""
        showVia = false
        isRoundTrip = false
        distance = ""
        oneWayKm = null
        source = DistanceSource.NONE
        itineraryChanged()
    }

    fun unlockManual() {
        if (imported == null) return
        val keptKm = parsedKm()
        clearOptions()
        savedSource = "MANUAL"
        source = if (keptKm != null && keptKm > 0) DistanceSource.MANUAL else DistanceSource.NONE
        oneWayKm = keptKm?.div(multiplier)
        message = "Manual distance unlocked — edit km above."
    }

    fun recalculate() {
        if (canRoute) itineraryChanged(refresh = true)
    }

    fun selectOrigin(place: PlacePoint) {
        from = place.title
        origin = place
        itineraryChanged()
    }

    fun selectDestination(place: PlacePoint) {
        to = place.title
        destination = place
        itineraryChanged()
    }

    fun selectVia(place: PlacePoint) {
        viaText = place.title
        viaPoint = place
        itineraryChanged()
    }

    fun clearVia() {
        showVia = false
        updateViaText("")
    }

    fun updateFromText(text: String) {
        if (text == from) return
        from = text
        origin = null
        itineraryChanged()
    }

    fun updateToText(text: String) {
        if (text == to) return
        to = text
        destination = null
        itineraryChanged()
    }

    fun updateViaText(text: String) {
        if (text == viaText) return
        viaText = text
        viaPoint = null
        itineraryChanged()
    }

    fun swapPlaces() {
        val oldFrom = from
        val oldOrigin = origin
        from = to
        origin = destination
        to = oldFrom
        destination = oldOrigin
        itineraryChanged()
    }

    fun applyRecent(trip: FuelTrip) {
        clearOptions()
        val (stop, label) = trip.savedViaParts()
        from = trip.tripFrom
        to = trip.tripTo
        origin = null
        destination = null
        showVia = stop.isNotEmpty()
        viaText = stop
        viaPoint = null
        isRoundTrip = trip.isRoundTrip == true
        outboundKm = trip.tripOutboundKm
        oneWayKm = trip.tripOutboundKm ?: trip.tripKm / multiplier
        distance = formatEditableNumber(trip.tripKm)
        source = DistanceSource.COPIED
        if (trip.tripSource == "APPROXIMATE") savedSource = trip.tripSource
        roadLabel = label
        motorway = trip.tripMotorway ?: if (trip.tripSource == null) isMotorwayTrip(trip).takeIf { it } else null
        message = when {
            motorway == true && avoidMotorways -> "Past trip includes a motorway. Check the route before saving."
            savedSource == "APPROXIMATE" -> "Copied a rough distance. Verify the kilometres."
            else -> "Copied from past trips. Check the distance for this vehicle."
        }
    }

    fun updateManualDistance(newText: String) {
        clearOptions()
        distance = newText
        source = if (newText.isBlank()) DistanceSource.NONE else DistanceSource.MANUAL
        oneWayKm = parsedKm()?.div(multiplier)
    }

    fun toggleAvoidMotorways(avoid: Boolean) {
        if (avoidMotorways == avoid) return
        avoidMotorways = avoid
        itineraryChanged()
    }

    fun toggleRoundTrip(roundTrip: Boolean) {
        if (isRoundTrip == roundTrip) return
        outboundKm = null
        isRoundTrip = roundTrip
        oneWayKm?.let {
            distance = if (availableRoutes.isEmpty()) formatEditableNumber(it * multiplier)
                else formatTripKm(it * multiplier)
        }
    }

    fun completeLookup(
        pending: RouteRequest,
        routes: List<RouteEstimate>,
        vehicleType: String,
        library: TripLibrary = TripLibrary()
    ) {
        if (request !== pending) return
        request = null
        if (routes.isEmpty()) {
            val fallback = if (parsedKm() == null) library.fallback(pending, vehicleType) else null
            if (fallback != null && fallback.exactCoordinates(pending)) {
                applyOfflineEstimate(fallback)
                return
            }
            nearbyRoute = fallback
            routeFailed = true
            message = when {
                avoidMotorways -> "No suitable route found with motorway avoidance. Retry or enter km."
                vehicleType == "TRUCK" -> "Truck routing unavailable. Retry or enter km."
                vehicleType == "BIKE" -> "Motorcycle routing unavailable. Retry or enter km."
                else -> "Road lookup failed. Retry or enter km."
            }
            return
        }
        availableRoutes = routes
        selectRouteOption(0)
    }

    fun selectRouteOption(index: Int) {
        val route = availableRoutes.getOrNull(index) ?: return
        selectedRouteIndex = index
        oneWayKm = route.oneWayKm
        outboundKm = route.oneWayKm.takeIf { route.returnKm != null }
        distance = formatTripKm(route.totalKm(isRoundTrip))
        source = if (route.isApproximate) DistanceSource.APPROXIMATE else DistanceSource.ROAD
        roadLabel = route.viaLabel
        motorway = if (route.isApproximate) null else route.isMotorway
        savedSource = null
        message = if (route.isApproximate) "Rough distance only. Roads and vehicle access are unverified."
            else "Road estimate. Check actual kilometres before saving."
    }

    fun applyRoughEstimate(estimate: RouteEstimate) {
        clearOptions()
        availableRoutes = listOf(estimate)
        selectRouteOption(0)
    }

    fun offlineRoute(vehicleType: String): OfflineRoute? {
        imported?.let { return it.takeIf { !it.route.isApproximate && it.vehicleType == vehicleType } }
        val route = availableRoutes.getOrNull(selectedRouteIndex) ?: return null
        if (!canRoute || route.isApproximate || request != null) return null
        return OfflineRoute(origin ?: return null, destination ?: return null, viaPoint, vehicleType,
            avoidMotorways, isRoundTrip, route)
    }

    // A fallback supplies geometry and kilometres only. The selected labels, pins,
    // stop and direction still belong to the current draft.
    fun confirmNearbyRoute() {
        val saved = nearbyRoute ?: return
        applyOfflineEstimate(saved)
        message = "Using a nearby route estimate. Check the distance to your selected places."
    }

    private fun applyOfflineEstimate(saved: OfflineRoute) {
        clearOptions()
        availableRoutes = listOf(saved.route)
        selectRouteOption(0)
        message = "Saved offline route. Check for road changes or recalculate."
    }

    // Explicitly opening an item in the offline library restores the whole itinerary.
    fun useOffline(saved: OfflineRoute, vehicleType: String) {
        if (saved.vehicleType != vehicleType || (saved.avoid && saved.route.isMotorway == true)) return
        origin = saved.start
        destination = saved.end
        viaPoint = saved.via
        from = saved.start.title
        to = saved.end.title
        viaText = saved.via?.title.orEmpty()
        showVia = saved.via != null
        avoidMotorways = saved.avoid
        isRoundTrip = saved.roundTrip
        applyOfflineEstimate(saved)
        saved.itinerary?.let { plan ->
            imported = saved
            viaText = plan.intermediate.joinToString(" → ") { it.title }
            showVia = viaText.isNotEmpty()
            if (saved.route.isApproximate) {
                savedSource = "MANUAL"
                message = "Manual distance · ${plan.points.size} stops"
            } else message = "Imported journey · ${plan.points.size} stops"
        }
    }

    fun mapsUrl(vehicleType: String): String {
        fun location(point: PlacePoint?, text: String) =
            point?.let { "${it.lat},${it.lon}" } ?: "${text.trim()}, Pakistan"
        fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
        val start = location(origin, from)
        val end = location(destination, to)
        val stop = viaText.takeIf { it.isNotBlank() }?.let { location(viaPoint, it) }
        val waypoints = imported?.itinerary?.points?.drop(1)?.dropLast(1)?.map { location(it, "") }
            ?: if (isRoundTrip) listOfNotNull(stop, end, stop) else listOfNotNull(stop)
        return buildString {
            append("https://www.google.com/maps/dir/?api=1&origin=").append(encode(start))
            append("&destination=").append(encode(if (isRoundTrip) start else end))
            if (waypoints.isNotEmpty()) append("&waypoints=").append(encode(waypoints.joinToString("|")))
            append("&travelmode=").append(if (vehicleType == "BIKE") "two-wheeler" else "driving")
            if (avoidMotorways) append("&avoid=highways")
        }
    }
}
