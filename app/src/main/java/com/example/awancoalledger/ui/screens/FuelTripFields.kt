package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder
import java.util.Locale

data class SavedTripOption(
    val trip: FuelTrip,
    val vehicleNames: List<String>,
    val usageCount: Int
)

internal enum class DistanceSource { NONE, ROAD, APPROXIMATE, COPIED, MANUAL }

private fun formatTripKm(value: Double): String {
    if (!value.isFinite() || value <= 0) return ""
    val scale = if (value >= 100) 1 else 2
    return BigDecimal.valueOf(value)
        .setScale(scale, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
}

private fun formatDuration(minutes: Int): String {
    val hrs = minutes / 60
    val mins = minutes % 60
    return when {
        hrs > 0 && mins > 0 -> "~${hrs}h ${mins}m"
        hrs > 0 -> "~${hrs}h"
        else -> "~${mins.coerceAtLeast(1)}m"
    }
}

internal class TripDraft(existing: FuelTrip?, defaultAvoidMotorways: Boolean = false) {
    var enabled by mutableStateOf(existing != null)
    var from by mutableStateOf(existing?.tripFrom.orEmpty())
    var to by mutableStateOf(existing?.tripTo.orEmpty())
    var showVia by mutableStateOf(false)
    var viaText by mutableStateOf("")
    var origin by mutableStateOf<PlacePoint?>(null)
    var destination by mutableStateOf<PlacePoint?>(null)
    var viaPoint by mutableStateOf<PlacePoint?>(null)
    var distance by mutableStateOf(existing?.tripKm?.let(::formatTripKm).orEmpty())
    var isRoundTrip by mutableStateOf(false)
    var avoidMotorways by mutableStateOf(defaultAvoidMotorways)
    var distanceSource by mutableStateOf(if (existing != null) DistanceSource.MANUAL else DistanceSource.NONE)
    var availableRoutes by mutableStateOf<List<RouteEstimate>>(emptyList())
    var selectedRouteIndex by mutableIntStateOf(0)
    var estimateDurationMinutes by mutableStateOf<Int?>(null)
    var selectedViaLabel by mutableStateOf(existing?.tripVia.orEmpty())
    var message by mutableStateOf("")
    var usedOsmData by mutableStateOf(false)
    var needsRouteLookup by mutableStateOf(false)

    fun parsedKm(): Double? = distance.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

    private fun savedViaText(): String? {
        val parts = listOfNotNull(
            viaText.trim().takeIf { it.isNotEmpty() },
            selectedViaLabel.trim().takeIf { it.isNotEmpty() }
        ).distinct()
        return parts.joinToString(" · ").takeIf { it.isNotEmpty() }
    }

    fun value(): FuelTrip? {
        val km = parsedKm() ?: return null
        if (from.isBlank() || to.isBlank()) return null
        return FuelTrip(from.trim(), to.trim(), km, savedViaText())
    }

    private fun triggerLookupIfReady() {
        availableRoutes = emptyList()
        selectedRouteIndex = 0
        if (origin != null && destination != null) {
            needsRouteLookup = true
        }
    }

    fun selectOrigin(place: PlacePoint) {
        from = place.title
        origin = place
        usedOsmData = true
        triggerLookupIfReady()
    }

    fun selectDestination(place: PlacePoint) {
        to = place.title
        destination = place
        usedOsmData = true
        triggerLookupIfReady()
    }

    fun selectVia(place: PlacePoint) {
        viaText = place.title
        viaPoint = place
        usedOsmData = true
        triggerLookupIfReady()
    }

    fun clearVia() {
        showVia = false
        viaText = ""
        viaPoint = null
        triggerLookupIfReady()
    }

    fun updateFromText(text: String) {
        from = text
        if (origin?.title != text) {
            origin = null
            availableRoutes = emptyList()
            selectedRouteIndex = 0
            needsRouteLookup = false
        }
    }

    fun updateToText(text: String) {
        to = text
        if (destination?.title != text) {
            destination = null
            availableRoutes = emptyList()
            selectedRouteIndex = 0
            needsRouteLookup = false
        }
    }

    fun updateViaText(text: String) {
        viaText = text
        if (viaPoint?.title != text) {
            viaPoint = null
            availableRoutes = emptyList()
            selectedRouteIndex = 0
            needsRouteLookup = false
        }
    }

    fun swapPlaces() {
        val oldFrom = from
        val oldOrigin = origin
        from = to
        origin = destination
        to = oldFrom
        destination = oldOrigin
        if (origin != null && destination != null && distanceSource != DistanceSource.MANUAL) {
            needsRouteLookup = false
        }
    }

    fun applyRecent(trip: FuelTrip) {
        from = trip.tripFrom
        to = trip.tripTo
        origin = null
        destination = null
        showVia = false
        viaText = ""
        viaPoint = null
        availableRoutes = emptyList()
        selectedRouteIndex = 0
        isRoundTrip = false
        distance = formatTripKm(trip.tripKm)
        distanceSource = DistanceSource.COPIED
        estimateDurationMinutes = null
        selectedViaLabel = trip.tripVia.orEmpty()
        needsRouteLookup = false
        message = if (!trip.tripVia.isNullOrBlank()) "Copied (${trip.tripVia})." else "Copied from past trips."
    }

    fun toggleAvoidMotorways(avoid: Boolean) {
        if (avoidMotorways == avoid) return
        avoidMotorways = avoid
        triggerLookupIfReady()
    }

    fun toggleRoundTrip(roundTrip: Boolean) {
        if (isRoundTrip == roundTrip) return
        val current = parsedKm()
        isRoundTrip = roundTrip
        val chosen = availableRoutes.getOrNull(selectedRouteIndex)
        if (chosen != null) {
            val scaled = if (roundTrip) chosen.oneWayKm * 2.0 else chosen.oneWayKm
            distance = formatTripKm(scaled)
            message = buildEstimateMessage(roundTrip, chosen.durationMinutes, chosen.viaLabel, chosen.isApproximate)
        } else if (current != null) {
            val next = if (roundTrip) current * 2.0 else current / 2.0
            distance = formatTripKm(next)
            if (distanceSource == DistanceSource.ROAD || distanceSource == DistanceSource.APPROXIMATE) {
                message = buildEstimateMessage(roundTrip, estimateDurationMinutes, selectedViaLabel, distanceSource == DistanceSource.APPROXIMATE)
            }
        }
    }

    fun selectRouteOption(index: Int) {
        val estimate = availableRoutes.getOrNull(index) ?: return
        selectedRouteIndex = index
        applyEstimate(estimate, replaceOptions = false)
    }

    fun applyRoutes(routes: List<RouteEstimate>) {
        availableRoutes = routes
        selectedRouteIndex = 0
        routes.firstOrNull()?.let { applyEstimate(it, replaceOptions = false) }
    }

    fun applyEstimate(estimate: RouteEstimate, replaceOptions: Boolean = true) {
        if (replaceOptions) {
            availableRoutes = listOf(estimate)
            selectedRouteIndex = 0
        }
        val km = if (isRoundTrip) estimate.oneWayKm * 2.0 else estimate.oneWayKm
        distance = formatTripKm(km)
        estimateDurationMinutes = estimate.durationMinutes
        selectedViaLabel = estimate.viaLabel
        distanceSource = if (estimate.isApproximate) DistanceSource.APPROXIMATE else DistanceSource.ROAD
        needsRouteLookup = false
        usedOsmData = true
        message = buildEstimateMessage(isRoundTrip, estimate.durationMinutes, estimate.viaLabel, estimate.isApproximate)
    }

    private fun buildEstimateMessage(roundTrip: Boolean, durationMinutes: Int?, viaLabel: String, approx: Boolean): String {
        val base = when {
            approx -> viaLabel.ifBlank { "Rough estimate" }
            viaLabel.isNotBlank() -> "Via $viaLabel"
            else -> "Road estimate"
        }
        val tripTag = if (roundTrip) "round trip" else "one-way"
        val dur = durationMinutes?.let {
            val scaled = if (roundTrip) it * 2 else it
            " · ${formatDuration(scaled)}"
        }.orEmpty()
        return "$base ($tripTag)$dur. Verify exact km if needed."
    }
}

@Composable
internal fun TripFields(
    draft: TripDraft,
    attempted: Boolean,
    savedTrips: List<SavedTripOption>,
    vehicleType: String = "TRUCK",
    avgKmPerLiter: Double = 0.0,
    fuelPricePerLiter: Double? = null,
    baseOdometer: Double = 0.0,
    currentEnteredOdometer: Double? = null,
    onApplyOdometer: ((Double) -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft.enabled = !draft.enabled
                    }
                    .heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Route, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Trip details", fontWeight = FontWeight.SemiBold)
                    if (!draft.enabled && draft.value() != null) {
                        val viaSuffix = draft.value()?.tripVia?.let { " · via $it" }.orEmpty()
                        Text(
                            "${draft.from} → ${draft.to}$viaSuffix · ${draft.distance} km",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Switch(
                    checked = draft.enabled,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft.enabled = it
                    }
                )
            }
            if (draft.enabled) {
                RouteEditor(
                    draft = draft,
                    attempted = attempted,
                    savedTrips = savedTrips,
                    vehicleType = vehicleType,
                    avgKmPerLiter = avgKmPerLiter,
                    fuelPricePerLiter = fuelPricePerLiter,
                    baseOdometer = baseOdometer,
                    currentEnteredOdometer = currentEnteredOdometer,
                    onApplyOdometer = onApplyOdometer
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteEditor(
    draft: TripDraft,
    attempted: Boolean,
    savedTrips: List<SavedTripOption>,
    vehicleType: String,
    avgKmPerLiter: Double,
    fuelPricePerLiter: Double?,
    baseOdometer: Double,
    currentEnteredOdometer: Double?,
    onApplyOdometer: ((Double) -> Unit)?
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val start = draft.origin
    val end = draft.destination
    val via = draft.viaPoint

    var showSavedTripsSheet by remember { mutableStateOf(false) }

    var activeField by remember { mutableStateOf<String?>(null) } // "FROM", "VIA", "TO"
    var suggestions by remember { mutableStateOf<List<PlacePoint>>(emptyList()) }
    var searchingPlaces by remember { mutableStateOf(false) }
    var searchEmpty by remember { mutableStateOf(false) }
    var searchRetry by remember { mutableIntStateOf(0) }

    var routing by remember { mutableStateOf(false) }
    var routeFailed by remember { mutableStateOf(false) }
    var routeRetry by remember { mutableIntStateOf(0) }

    val activeQuery = when (activeField) {
        "FROM" -> draft.from
        "VIA" -> draft.viaText
        "TO" -> draft.to
        else -> ""
    }
    val activeSelected = when (activeField) {
        "FROM" -> draft.origin
        "VIA" -> draft.viaPoint
        "TO" -> draft.destination
        else -> null
    }

    LaunchedEffect(activeField, activeQuery, activeSelected, searchRetry) {
        if (activeField == null || activeSelected != null || activeQuery.trim().length < 3) {
            suggestions = emptyList()
            searchingPlaces = false
            searchEmpty = false
            return@LaunchedEffect
        }
        searchingPlaces = true
        searchEmpty = false
        try {
            delay(450)
            val results = searchPakistanPlaces(context, activeQuery)
            currentCoroutineContext().ensureActive()
            suggestions = results
            searchEmpty = results.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } finally {
            searchingPlaces = false
        }
    }

    LaunchedEffect(start, end, via, draft.avoidMotorways, draft.needsRouteLookup, routeRetry) {
        if (!draft.needsRouteLookup || start == null || end == null) return@LaunchedEffect
        routing = true
        routeFailed = false
        draft.message = if (draft.avoidMotorways) "Finding non-motorway routes…" else "Finding driving routes…"
        try {
            val routes = fetchDrivingEstimates(
                start = start,
                end = end,
                via = via,
                vehicleType = vehicleType,
                avoidMotorways = draft.avoidMotorways
            )
            currentCoroutineContext().ensureActive()
            if (draft.origin == start && draft.destination == end && draft.viaPoint == via && draft.needsRouteLookup) {
                draft.applyRoutes(routes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            routeFailed = true
            draft.needsRouteLookup = false
            draft.message = "Road lookup failed. Retry, use rough estimate, or enter km."
        } finally {
            routing = false
        }
    }

    Column(
        modifier = Modifier.padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Searchable fleet-wide past trips picker
        if (savedTrips.isNotEmpty()) {
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showSavedTripsSheet = true
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Pick from past trips (${savedTrips.size})",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Connected From / (optional Via) / To inputs with Swap
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.padding(end = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Box(
                    Modifier.width(2.dp)
                        .height(if (draft.showVia) 104.dp else 44.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Icon(
                    Icons.Outlined.Place,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = iOSOrange
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft.from,
                    onValueChange = {
                        activeField = "FROM"
                        draft.updateFromText(it)
                    },
                    label = { Text("From") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = attempted && draft.from.isBlank(),
                    trailingIcon = {
                        PlaceTrailingIcon(
                            isSearching = activeField == "FROM" && searchingPlaces,
                            hasText = draft.from.isNotEmpty(),
                            isMatched = draft.origin != null,
                            onClear = {
                                activeField = "FROM"
                                draft.updateFromText("")
                                suggestions = emptyList()
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (draft.showVia) {
                    OutlinedTextField(
                        value = draft.viaText,
                        onValueChange = {
                            activeField = "VIA"
                            draft.updateViaText(it)
                        },
                        label = { Text("Via / Stop (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            PlaceTrailingIcon(
                                isSearching = activeField == "VIA" && searchingPlaces,
                                hasText = true,
                                isMatched = draft.viaPoint != null,
                                onClear = {
                                    activeField = null
                                    suggestions = emptyList()
                                    draft.clearVia()
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = draft.to,
                    onValueChange = {
                        activeField = "TO"
                        draft.updateToText(it)
                    },
                    label = { Text("To") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = attempted && draft.to.isBlank(),
                    trailingIcon = {
                        PlaceTrailingIcon(
                            isSearching = activeField == "TO" && searchingPlaces,
                            hasText = draft.to.isNotEmpty(),
                            isMatched = draft.destination != null,
                            onClear = {
                                activeField = "TO"
                                draft.updateToText("")
                                suggestions = emptyList()
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (draft.from.isNotBlank() || draft.to.isNotBlank()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeField = null
                            suggestions = emptyList()
                            draft.swapPlaces()
                        }
                    ) {
                        Icon(
                            Icons.Outlined.SwapVert,
                            contentDescription = "Swap places",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!draft.showVia) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                draft.showVia = true
                            }
                        ) {
                            Icon(
                                Icons.Outlined.AddLocationAlt,
                                contentDescription = "Add stop",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Suggestions dropdown card
        if (activeField != null && activeSelected == null && (suggestions.isNotEmpty() || searchEmpty)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (searchEmpty) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "No place match found. Keep typing or enter km manually.",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { searchRetry++ }) {
                            Text("Retry")
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        suggestions.forEachIndexed { idx, place ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when (activeField) {
                                            "FROM" -> draft.selectOrigin(place)
                                            "VIA" -> draft.selectVia(place)
                                            "TO" -> draft.selectDestination(place)
                                        }
                                        suggestions = emptyList()
                                        activeField = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Place,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        place.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (place.subtitle.isNotBlank()) {
                                        Text(
                                            place.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (idx < suggestions.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }

        // One-way / Round trip + Avoid Motorways row
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryFilterChip(
                    label = "One-way",
                    selected = !draft.isRoundTrip,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft.toggleRoundTrip(false)
                    }
                )
                CategoryFilterChip(
                    label = "Round trip (×2)",
                    selected = draft.isRoundTrip,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft.toggleRoundTrip(true)
                    }
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryFilterChip(
                    label = if (vehicleType == "BIKE") "Avoid motorways (Bike)" else "Avoid motorways",
                    selected = draft.avoidMotorways,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft.toggleAvoidMotorways(!draft.avoidMotorways)
                    }
                )
                Spacer(Modifier.weight(1f))
                if (draft.origin != null && draft.destination != null && !routing) {
                    TextButton(
                        onClick = {
                            routeFailed = false
                            draft.needsRouteLookup = true
                            routeRetry++
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recalculate", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Alternate route picker
        if (draft.availableRoutes.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "CHOOSE ROUTE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                draft.availableRoutes.forEachIndexed { idx, option ->
                    val selected = idx == draft.selectedRouteIndex &&
                        (draft.distanceSource == DistanceSource.ROAD || draft.distanceSource == DistanceSource.APPROXIMATE)
                    val shownKm = if (draft.isRoundTrip) option.oneWayKm * 2.0 else option.oneWayKm
                    val shownDur = option.durationMinutes?.let {
                        formatDuration(if (draft.isRoundTrip) it * 2 else it)
                    }
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            draft.selectRouteOption(idx)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (selected) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (option.viaLabel.isNotBlank()) "Via ${option.viaLabel}" else "Route ${idx + 1}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    val badgeColor = if (option.isMotorway) iOSOrange else iOSGreen
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            if (option.isMotorway) "Motorway" else "No motorway",
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (shownDur != null) {
                                    Text(
                                        shownDur,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${formatTripKm(shownKm)} km",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Distance input
        OutlinedTextField(
            value = draft.distance,
            onValueChange = {
                draft.distance = it
                draft.distanceSource = if (it.isBlank()) DistanceSource.NONE else DistanceSource.MANUAL
                draft.needsRouteLookup = false
                draft.estimateDurationMinutes = null
                draft.message = ""
                routeFailed = false
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Trip distance (km)") },
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            trailingIcon = {
                if (routing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else if (routeFailed && draft.origin != null && draft.destination != null) {
                    IconButton(
                        onClick = {
                            routeFailed = false
                            draft.needsRouteLookup = true
                            routeRetry++
                        }
                    ) {
                        Icon(Icons.Outlined.Refresh, "Retry route")
                    }
                }
            },
            isError = attempted && draft.value() == null && !routing,
            supportingText = {
                Text(
                    when {
                        routing || routeFailed -> draft.message
                        attempted && draft.value() == null -> "Enter both places and a positive distance."
                        draft.message.isNotBlank() -> draft.message
                        else -> "Pick both places for road routes or enter km manually."
                    }
                )
            }
        )

        // Optional rough fallback when road lookup failed
        if (routeFailed && start != null && end != null) {
            val rough = roughRoadEstimate(start, end, via, draft.avoidMotorways)
            if (rough.oneWayKm > 0.5) {
                val roughKm = if (draft.isRoundTrip) rough.oneWayKm * 2.0 else rough.oneWayKm
                Surface(
                    onClick = {
                        routeFailed = false
                        draft.applyEstimate(rough)
                    },
                    shape = RoundedCornerShape(50),
                    color = iOSOrange.copy(alpha = 0.14f)
                ) {
                    Text(
                        "Use rough estimate (~${formatTripKm(roughKm)} km)",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = iOSOrange
                    )
                }
            }
        }

        // Trip fuel estimate (when km/L and Rs./L are known)
        val tripKm = draft.parsedKm()
        if (tripKm != null && avgKmPerLiter > 0 && fuelPricePerLiter != null && fuelPricePerLiter > 0) {
            val estLiters = tripKm / avgKmPerLiter
            val estCost = estLiters * fuelPricePerLiter
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.LocalGasStation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Est. fuel for trip: ~%,.1f L · ~Rs. %,.0f".format(estLiters, estCost),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // One-tap helper: add trip distance to the previous odometer reading
        if (baseOdometer > 0 && tripKm != null && onApplyOdometer != null) {
            val suggestedOdo = baseOdometer + tripKm
            val alreadyMatches = currentEnteredOdometer != null &&
                kotlin.math.abs(currentEnteredOdometer - suggestedOdo) < 1.0
            val accent = if (alreadyMatches) iOSGreen else MaterialTheme.colorScheme.primary
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onApplyOdometer(suggestedOdo)
                },
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.1f)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (alreadyMatches) Icons.Outlined.CheckCircle else Icons.Outlined.Speed,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (alreadyMatches) {
                            "Odometer matches %,.0f km (+%s km)".format(suggestedOdo, formatTripKm(tripKm))
                        } else {
                            "Set odometer to %,.0f km (+%s km)".format(suggestedOdo, formatTripKm(tripKm))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
        }

        // Attribution + Check in Google Maps
        if (draft.usedOsmData || (draft.from.isNotBlank() && draft.to.isNotBlank())) {
            val links = LocalUriHandler.current
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (draft.usedOsmData) {
                    Text(
                        "© OpenStreetMap",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable {
                            links.openUri("https://www.openstreetmap.org/copyright")
                        }
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                if (draft.from.isNotBlank() && draft.to.isNotBlank()) {
                    val originParam = if (start != null) "${start.lat},${start.lon}" else URLEncoder.encode("${draft.from}, Pakistan", "UTF-8")
                    val destParam = if (end != null) "${end.lat},${end.lon}" else URLEncoder.encode("${draft.to}, Pakistan", "UTF-8")
                    val waypointParam = via?.let { "&waypoints=${it.lat},${it.lon}" }
                        ?: draft.viaText.trim().takeIf { it.isNotBlank() }?.let {
                            "&waypoints=${URLEncoder.encode("$it, Pakistan", "UTF-8")}"
                        }.orEmpty()
                    val modeParam = if (vehicleType == "BIKE") "two-wheeler" else "driving"
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable {
                                links.openUri(
                                    "https://www.google.com/maps/dir/?api=1&origin=$originParam&destination=$destParam$waypointParam&travelmode=$modeParam"
                                )
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Check in Google Maps",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showSavedTripsSheet) {
        SavedTripsPickerSheet(
            trips = savedTrips,
            onDismiss = { showSavedTripsSheet = false },
            onSelect = { chosen ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                activeField = null
                suggestions = emptyList()
                draft.applyRecent(chosen)
                showSavedTripsSheet = false
            }
        )
    }
}

@Composable
private fun PlaceTrailingIcon(
    isSearching: Boolean,
    hasText: Boolean,
    isMatched: Boolean,
    onClear: () -> Unit
) {
    when {
        isSearching -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        hasText -> IconButton(onClick = onClear) {
            Icon(Icons.Outlined.Close, "Clear", Modifier.size(18.dp))
        }
        isMatched -> Icon(
            Icons.Outlined.CheckCircle,
            "Place matched",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedTripsPickerSheet(
    trips: List<SavedTripOption>,
    onDismiss: () -> Unit,
    onSelect: (FuelTrip) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val normalized = query.trim().lowercase(Locale.getDefault())
    val filtered = remember(trips, normalized) {
        if (normalized.isEmpty()) trips
        else trips.filter { opt ->
            val hay = buildString {
                append(opt.trip.tripFrom).append(' ')
                append(opt.trip.tripTo).append(' ')
                append(opt.trip.tripVia.orEmpty()).append(' ')
                append(formatTripKm(opt.trip.tripKm)).append(' ')
                append(opt.vehicleNames.joinToString(" "))
            }.lowercase(Locale.getDefault())
            hay.contains(normalized)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                "Past trips (all vehicles)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search city, route, km, or vehicle") },
                leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(20.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, "Clear search", Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
            Spacer(Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No matching past trips.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.nestedScroll(BlockSheetDismissScroll),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(
                        items = filtered,
                        key = { "${it.trip.tripFrom}|${it.trip.tripTo}|${it.trip.tripVia.orEmpty()}|${it.trip.tripKm}" }
                    ) { opt ->
                        Surface(
                            onClick = { onSelect(opt.trip) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Route,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        "${opt.trip.tripFrom} → ${opt.trip.tripTo}",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    opt.trip.tripVia?.takeIf { it.isNotBlank() }?.let { viaText ->
                                        val lowerVia = viaText.lowercase(Locale.getDefault())
                                        val isMotorway = lowerVia.contains("motorway") || isMotorwayCode(viaText)
                                        val isNonMotorway = lowerVia.contains("gt road") || lowerVia.contains("n-5") || lowerVia.contains("indus")
                                        val badgeTint = when {
                                            isMotorway -> iOSOrange
                                            isNonMotorway -> iOSGreen
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = badgeTint.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                "via $viaText",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = badgeTint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val meta = buildList {
                                        if (opt.vehicleNames.isNotEmpty()) {
                                            add(opt.vehicleNames.joinToString(", "))
                                        }
                                        if (opt.usageCount > 1) {
                                            add("${opt.usageCount} trips")
                                        }
                                    }.joinToString(" · ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${formatTripKm(opt.trip.tripKm)} km",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
