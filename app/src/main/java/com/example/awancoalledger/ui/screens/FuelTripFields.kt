package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.ui.components.LiquidSegmentedControl
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.util.Locale

data class SavedTripOption(
    val trip: FuelTrip,
    val vehicleNames: List<String>,
    val usageCount: Int
)

internal fun sanitizeDecimalInput(raw: String): String {
    if (raw.isEmpty()) return ""
    // Keep digits, dots, commas, and whitespace briefly so prefix dots like "Rs. 1,500.50" don't merge
    val rough = buildString(raw.length) {
        for (ch in raw) {
            if (ch.isDigit() || ch == '.' || ch == ',' || ch.isWhitespace()) append(ch)
        }
    }
    // Keep '.' or ',' only when adjacent to a digit (drops "Rs." dots and stray punctuation)
    val stripped = buildString(rough.length) {
        for (i in rough.indices) {
            val ch = rough[i]
            when {
                ch.isDigit() -> append(ch)
                ch == '.' || ch == ',' -> {
                    val prevIsDigit = i > 0 && rough[i - 1].isDigit()
                    val nextIsDigit = i + 1 < rough.length && rough[i + 1].isDigit()
                    if (prevIsDigit || nextIsDigit) append(ch)
                }
            }
        }
    }
    if (stripped.isEmpty()) return ""

    val hasComma = stripped.contains(',')
    val hasDot = stripped.contains('.')
    val normalized = when {
        hasComma && hasDot -> {
            if (stripped.lastIndexOf(',') > stripped.lastIndexOf('.')) {
                stripped.replace(".", "").replace(',', '.')
            } else {
                stripped.replace(",", "")
            }
        }
        hasComma -> {
            val commaCount = stripped.count { it == ',' }
            val afterComma = stripped.substringAfterLast(',')
            if (commaCount > 1 || afterComma.length == 3) {
                stripped.replace(",", "")
            } else {
                stripped.replace(',', '.')
            }
        }
        else -> stripped
    }

    var seenDot = false
    return buildString(normalized.length) {
        for (ch in normalized) {
            when {
                ch.isDigit() -> append(ch)
                ch == '.' && !seenDot -> {
                    seenDot = true
                    append(ch)
                }
            }
        }
    }
}

internal class DecimalThousandsVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        if (original.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val dotIndex = original.indexOf('.').takeIf { it >= 0 } ?: original.length
        val origToTrans = IntArray(original.length + 1)
        val transBuilder = StringBuilder(original.length + original.length / 3)
        val transToOrigList = mutableListOf<Int>()

        for (i in 0 until dotIndex) {
            if (i > 0 && (dotIndex - i) % 3 == 0) {
                transBuilder.append(',')
                transToOrigList.add(i)
            }
            origToTrans[i] = transBuilder.length
            transBuilder.append(original[i])
            transToOrigList.add(i)
        }
        for (i in dotIndex until original.length) {
            origToTrans[i] = transBuilder.length
            transBuilder.append(original[i])
            transToOrigList.add(i)
        }
        origToTrans[original.length] = transBuilder.length
        transToOrigList.add(original.length)

        val formatted = transBuilder.toString()
        val transToOrig = transToOrigList.toIntArray()

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return origToTrans[offset.coerceIn(0, original.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                return transToOrig[offset.coerceIn(0, formatted.length)]
            }
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}

internal fun parseFlexibleNumber(raw: String): Double? {
    val clean = raw.trim().replace(" ", "")
    if (clean.isEmpty()) return null
    val hasComma = clean.contains(',')
    val hasDot = clean.contains('.')
    val normalized = when {
        hasComma && hasDot -> {
            if (clean.lastIndexOf(',') > clean.lastIndexOf('.')) {
                // European style: 1.250,50
                clean.replace(".", "").replace(',', '.')
            } else {
                // Standard style: 1,250.50
                clean.replace(",", "")
            }
        }
        hasComma -> {
            val commaCount = clean.count { it == ',' }
            val afterComma = clean.substringAfterLast(',')
            if (commaCount > 1 || afterComma.length == 3) {
                // Thousands separator(s): 1,250 or 1,250,000
                clean.replace(",", "")
            } else {
                // Decimal comma: 12,5 or 12,50
                clean.replace(',', '.')
            }
        }
        else -> clean
    }
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
}

// A lookup belongs to the entry. Closing the editor must not leave a pending request stranded.
@Composable
private fun rememberTripLookup(draft: TripDraft, vehicleType: String): MutableState<TripLibrary> {
    val library = remember(draft) { mutableStateOf(TripLibrary()) }
    val pending = draft.request.takeIf { draft.enabled }
    LaunchedEffect(pending, vehicleType) {
        if (pending == null) return@LaunchedEffect
        val routes = try {
            fetchDrivingEstimates(pending, vehicleType)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        currentCoroutineContext().ensureActive()
        draft.completeLookup(pending, routes, vehicleType, library.value)
    }

    return library
}

@Composable
internal fun TripPlannerSummaryCard(
    draft: TripDraft,
    historyEntries: List<FuelEntry>,
    editingId: Int?,
    attempted: Boolean,
    savedTrips: List<SavedTripOption>,
    vehicleType: String = "TRUCK",
    avgKmPerLiter: Double = 0.0,
    fuelPricePerLiter: Double? = null
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val library = rememberTripLookup(draft, vehicleType)
    var showTripSheet by remember { mutableStateOf(false) }
    var showTransportSheet by remember { mutableStateOf(false) }

    val itinerary = if (draft.enabled) draft.value() else null
    val tripKm = itinerary?.tripKm
    val fuel = draft.fuelModel(avgKmPerLiter, fuelPricePerLiter)
    val fuelEst = tripKm?.let { fuel.estimate(it, draft.isRoundTrip) }
    val savedCosts = if (tripKm != null && draft.transport.enabled) {
        draft.transport.snapshot(tripKm, draft.isRoundTrip, fuel, draft.fuelInputs.tonnes)
    } else null

    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            // Row 1: Trip summary / launcher
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focus.clearFocus()
                        draft.enabled = true
                        showTripSheet = true
                    }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(Icons.Outlined.Route, colors.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (itinerary != null) {
                        val arrow = if (draft.isRoundTrip) "⇄" else "→"
                        Text(
                            "${draft.from.trim()} $arrow ${draft.to.trim()}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val roadMeta = buildList {
                            add("${formatTripKm(itinerary.tripKm)} km")
                            itinerary.tripRoadLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                            if (draft.isRoundTrip) add("round trip")
                        }.joinToString(" · ")
                        Text(
                            roadMeta,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (draft.enabled && draft.request != null) {
                        Text("Finding routes…", fontWeight = FontWeight.SemiBold)
                    } else if (draft.enabled) {
                        Text(
                            "Finish trip details",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (attempted) colors.error else colors.onSurface
                        )
                        Text(
                            "Check the places and distance",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (attempted) colors.error else colors.onSurfaceVariant
                        )
                    } else {
                        Text("Add trip", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "Route and transport costs",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                if (draft.enabled) {
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            draft.enabled = false
                        },
                        shape = CircleShape,
                        color = colors.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Remove trip",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                } else {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Quick 1-tap LiquidSegmentedControl for One-way / Round trip
            if (itinerary != null) {
                Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                    LiquidSegmentedControl(
                        options = listOf("One-way", "Round trip (×2)"),
                        selectedIndex = if (draft.isRoundTrip) 1 else 0,
                        onSelect = { idx -> draft.toggleRoundTrip(idx == 1) },
                        height = 42.dp
                    )
                }
                IosFormDivider()
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            focus.clearFocus()
                            showTransportSheet = true
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val accent = when {
                        draft.transport.enabled && savedCosts == null -> colors.error
                        savedCosts?.profit != null && savedCosts.profit!! < 0 -> iOSRed
                        savedCosts?.profit != null -> iOSGreen
                        else -> colors.primary
                    }
                    IosIconBadge(Icons.Outlined.AccountBalanceWallet, accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Fuel & transport costs", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        val subtitle = when {
                            draft.transport.enabled && savedCosts == null ->
                                "Missing fuel amount or price · tap to fix"
                            savedCosts != null -> buildList {
                                add("Total Rs. %,.0f".format(savedCosts.total))
                                savedCosts.profit?.let {
                                    add(if (it < 0) "Loss Rs. %,.0f".format(-it) else "Profit Rs. %,.0f".format(it))
                                }
                            }.joinToString(" · ")
                            fuelEst != null -> "Est. fuel · ${fuelEst.summary()}"
                            else -> "Add km/L, tolls, driver fees & freight"
                        }
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (draft.transport.enabled && savedCosts == null) colors.error else colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showTripSheet) {
        TripPlannerSheet(
            draft = draft,
            historyEntries = historyEntries,
            editingId = editingId,
            attempted = attempted,
            savedTrips = savedTrips,
            vehicleType = vehicleType,
            avgKmPerLiter = avgKmPerLiter,
            fuelPricePerLiter = fuelPricePerLiter,
            library = library,
            onDismiss = {
                if (draft.from.isBlank() && draft.to.isBlank() && draft.viaText.isBlank() &&
                    draft.distance.isBlank() && !draft.transport.enabled) draft.enabled = false
                showTripSheet = false
            }
        )
    }

    if (showTransportSheet && tripKm != null) {
        TransportCostsSheet(
            draft = draft,
            historyEntries = historyEntries,
            editingId = editingId,
            km = tripKm,
            model = fuel,
            vehicleType = vehicleType,
            onDismiss = { showTransportSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripPlannerSheet(
    draft: TripDraft,
    historyEntries: List<FuelEntry>,
    editingId: Int?,
    attempted: Boolean,
    savedTrips: List<SavedTripOption>,
    vehicleType: String,
    avgKmPerLiter: Double,
    fuelPricePerLiter: Double?,
    library: MutableState<TripLibrary>,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val tripKm = draft.value()?.tripKm
    val fields = remember { TripFieldFocus() }
    val compact = LocalConfiguration.current.screenHeightDp < 700
    val profile = when (vehicleType) {
        "TRUCK" -> "Truck"
        "BIKE" -> "Motorcycle"
        else -> "Car"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        ),
        dragHandle = null,
        containerColor = colors.background
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 4.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Trip details", Modifier.weight(1f).padding(start = 4.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
                )
                Icon(vehicleTypeIcon(vehicleType), null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Text(profile, Modifier.padding(start = 6.dp, end = 6.dp),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, "Close",
                        Modifier.background(colors.surface, CircleShape).padding(8.dp).size(19.dp))
                }
            }
            Column(
                Modifier.weight(1f, fill = false)
                    .nestedScroll(BlockSheetDismissScroll)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RouteEditor(
                    draft = draft,
                    historyEntries = historyEntries,
                    editingId = editingId,
                    attempted = attempted,
                    savedTrips = savedTrips,
                    vehicleType = vehicleType,
                    avgKmPerLiter = avgKmPerLiter,
                    fuelPricePerLiter = fuelPricePerLiter,
                    baseOdometer = 0.0,
                    currentEnteredOdometer = null,
                    odometerLinkedToTrip = false,
                    onOdometerLinkChange = null,
                    libraryState = library,
                    fields = fields,
                    showCostSection = false
                )
            }
            Button(
                onClick = {
                    when {
                        draft.from.isBlank() -> fields.from.requestFocus()
                        draft.to.isBlank() -> fields.to.requestFocus()
                        draft.request == null && tripKm == null -> fields.distance.requestFocus()
                        else -> onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 6.dp else 12.dp).heightIn(min = 52.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                val label = when {
                    draft.from.isBlank() -> "Choose starting point"
                    draft.to.isBlank() -> "Choose destination"
                    draft.request != null -> "Continue in background"
                    tripKm != null -> "Use trip · ${formatTripKm(tripKm)} km"
                    else -> "Enter distance"
                }
                Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransportCostsSheet(
    draft: TripDraft,
    historyEntries: List<FuelEntry>,
    editingId: Int?,
    km: Double,
    model: TripFuelModel,
    vehicleType: String,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val itinerary = draft.value()
    val history = remember(historyEntries, itinerary?.routeKey(), editingId) {
        itinerary?.let { routeHistory(historyEntries, it, editingId) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        ),
        dragHandle = null,
        containerColor = colors.background
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Fuel & transport costs",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (draft.from.isNotBlank() && draft.to.isNotBlank()) {
                        val arrow = if (draft.isRoundTrip) "⇄" else "→"
                        Text(
                            "${draft.from.trim()} $arrow ${draft.to.trim()} · ${formatTripKm(km)} km",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.weight(1f, fill = false)
                    .nestedScroll(BlockSheetDismissScroll)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (history != null) RouteHistoryCard(history, draft)
                TripFuelSummary(km, model, draft.isRoundTrip, vehicleType, draft.fuelInputs)
                TransportEditor(draft, model, km)
                Spacer(Modifier.height(4.dp))
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun TripFields(
    draft: TripDraft,
    historyEntries: List<FuelEntry>,
    editingId: Int?,
    attempted: Boolean,
    savedTrips: List<SavedTripOption>,
    vehicleType: String = "TRUCK",
    avgKmPerLiter: Double = 0.0,
    fuelPricePerLiter: Double? = null,
    baseOdometer: Double = 0.0,
    currentEnteredOdometer: Double? = null,
    odometerLinkedToTrip: Boolean = false,
    onOdometerLinkChange: ((Boolean) -> Unit)? = null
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
                        val roundTripSuffix = if (draft.isRoundTrip) " (round trip)" else ""
                        Text(
                            "${draft.from} → ${draft.to}$viaSuffix · ${draft.distance} km$roundTripSuffix",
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
                    historyEntries = historyEntries,
                    editingId = editingId,
                    attempted = attempted,
                    savedTrips = savedTrips,
                    vehicleType = vehicleType,
                    avgKmPerLiter = avgKmPerLiter,
                    fuelPricePerLiter = fuelPricePerLiter,
                    baseOdometer = baseOdometer,
                    currentEnteredOdometer = currentEnteredOdometer,
                    odometerLinkedToTrip = odometerLinkedToTrip,
                    onOdometerLinkChange = onOdometerLinkChange,
                    libraryState = rememberTripLookup(draft, vehicleType)
                )
            }
        }
    }
}

private class TripFieldFocus {
    val from = FocusRequester()
    val stop = FocusRequester()
    val to = FocusRequester()
    val distance = FocusRequester()
}

@Composable
private fun RouteEditor(
    draft: TripDraft,
    historyEntries: List<FuelEntry>,
    editingId: Int?,
    attempted: Boolean,
    savedTrips: List<SavedTripOption>,
    vehicleType: String,
    avgKmPerLiter: Double,
    fuelPricePerLiter: Double?,
    baseOdometer: Double,
    currentEnteredOdometer: Double?,
    odometerLinkedToTrip: Boolean,
    onOdometerLinkChange: ((Boolean) -> Unit)?,
    libraryState: MutableState<TripLibrary>,
    fields: TripFieldFocus = remember { TripFieldFocus() },
    showCostSection: Boolean = true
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

    var library by libraryState
    var favoriteRequest by remember { mutableStateOf<PlacePoint?>(null) }
    val focus = LocalFocusManager.current
    fun finishSearch() {
        focus.clearFocus()
        activeField = null
        suggestions = emptyList()
    }
    val routeFailed = draft.routeFailed
    val usedOsmData = draft.availableRoutes.any { !it.isApproximate }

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

    LaunchedEffect(activeField, activeQuery, activeSelected, searchRetry, library) {
        if (activeField == null || activeSelected != null) {
            suggestions = emptyList()
            searchingPlaces = false
            searchEmpty = false
            return@LaunchedEffect
        }
        val trimmed = activeQuery.trim()
        // Show saved Favorites immediately when a field is focused and empty.
        if (trimmed.isEmpty()) {
            suggestions = library.matches("")
            searchingPlaces = false
            searchEmpty = false
            return@LaunchedEffect
        }
        val local = library.matches(trimmed)
        val offlineHubs = searchOfflinePakistanPlaces(trimmed, limit = 5)
        suggestions = dedupePlaces(local + offlineHubs).take(7)
        if (trimmed.length < 3 || local.any { it.title.equals(trimmed, true) }) {
            searchEmpty = suggestions.isEmpty() && trimmed.length >= 2
            searchingPlaces = false
            return@LaunchedEffect
        }
        searchingPlaces = true
        searchEmpty = false
        val biasPoint = when (activeField) {
            "FROM" -> draft.destination ?: draft.viaPoint
            "VIA" -> draft.origin ?: draft.destination
            else -> draft.origin ?: draft.viaPoint
        }
        try {
            delay(260)
            val results = searchPakistanPlaces(
                context = context,
                rawQuery = trimmed,
                biasLat = biasPoint?.lat,
                biasLon = biasPoint?.lon
            )
            currentCoroutineContext().ensureActive()
            suggestions = dedupePlaces(local + results + offlineHubs).take(8)
            searchEmpty = suggestions.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } finally {
            searchingPlaces = false
        }
    }

    @Composable
    fun Suggestions(field: String) {
        // Smart suggestions card (Favorites, offline Pakistan hubs, and live fuzzy search)
        if (activeField == field && activeSelected == null && (suggestions.isNotEmpty() || searchEmpty || searchingPlaces)) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (activeQuery.isBlank() && suggestions.isNotEmpty()) {
                        Text(
                            "SAVED & RECENT PLACES",
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    suggestions.forEachIndexed { idx, place ->
                        val isFav = library.isFavorite(place)
                        val isOfflineEndpoint = !isFav && library.routes.any {
                            listOfNotNull(it.start, it.via, it.end).any { p ->
                                kotlin.math.abs(p.lat - place.lat) <= 1e-4 && kotlin.math.abs(p.lon - place.lon) <= 1e-4
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (activeField) {
                                        "FROM" -> draft.selectOrigin(place)
                                        "VIA" -> draft.selectVia(place)
                                        "TO" -> draft.selectDestination(place)
                                    }
                                    finishSearch()
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IosIconBadge(
                                icon = when {
                                    isFav -> Icons.Outlined.Star
                                    isOfflineEndpoint -> Icons.Outlined.BookmarkBorder
                                    else -> Icons.Outlined.Place
                                },
                                tint = when {
                                    isFav -> iOSOrange
                                    isOfflineEndpoint -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(Modifier.width(12.dp))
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
                            if (isFav) {
                                Text(
                                    "Saved",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = iOSOrange,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (idx < suggestions.lastIndex || searchingPlaces || searchEmpty) {
                            IosFormDivider(startIndent = 58.dp)
                        }
                    }
                    if (searchingPlaces) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(
                                "Searching more places…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (searchEmpty && suggestions.isEmpty()) {
                        val links = LocalUriHandler.current
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "No match yet. Paste a Google Maps link, coordinates, or drop a pin on Map.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        val encoded = android.net.Uri.encode("${activeQuery.trim()} Pakistan")
                                        links.openUri("https://www.google.com/maps/search/?api=1&query=$encoded")
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Outlined.OpenInNew,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            "Search in Google Maps",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                TextButton(onClick = { searchRetry++ }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }
        }

    }

    @Composable
    fun PlaceRow(field: String, label: String, placeholder: String, value: String, point: PlacePoint?,
                 update: (String) -> Unit) {
        RoutePlaceInput(
            label = label, placeholder = placeholder, value = value,
            invalid = attempted && field != "VIA" && value.isBlank(),
            searching = activeField == field && searchingPlaces,
            favorite = point?.let { library.isFavorite(it) },
            onFavorite = { favoriteRequest = point },
            focus = when (field) {
                "FROM" -> fields.from
                "VIA" -> fields.stop
                else -> fields.to
            },
            onFocus = { activeField = field },
            onDone = ::finishSearch,
            onChange = { activeField = field; update(it) },
            onClear = {
                finishSearch()
                if (field == "VIA") draft.clearVia() else update("")
            }
        )
        Suggestions(field)
    }

    var editImportedRequest by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TripPlacesCard(
            draft = draft, vehicleType = vehicleType, average = avgKmPerLiter, price = fuelPricePerLiter, onLibrary = { library = it },
            onPicked = ::finishSearch, saveFavoriteRequest = favoriteRequest,
            onSaveFavoriteHandled = { favoriteRequest = null },
            editImportedRequest = editImportedRequest,
            onEditImportedHandled = { editImportedRequest = false },
            onPastTrips = if (savedTrips.isEmpty()) null else ({
                finishSearch()
                showSavedTripsSheet = true
            })
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column {
                    PlaceRow("FROM", "From", "Starting point", draft.from, draft.origin, draft::updateFromText)
                    IosFormDivider(46.dp)
                    if (draft.showVia) {
                        PlaceRow("VIA", "Stop", "Add a place", draft.viaText, draft.viaPoint, draft::updateViaText)
                        IosFormDivider(46.dp)
                    }
                    PlaceRow("TO", "To", "Destination", draft.to, draft.destination, draft::updateToText)
                }
                if (activeField == null) {
                    IconButton(
                        enabled = draft.from.isNotEmpty() || draft.to.isNotEmpty(),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            finishSearch()
                            draft.swapPlaces()
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)
                    ) {
                        Icon(Icons.Outlined.SwapVert, "Swap places",
                            tint = if (draft.from.isEmpty() && draft.to.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.background(MaterialTheme.colorScheme.background, CircleShape)
                                .padding(8.dp).size(22.dp))
                    }
                }
            }
        }

        val fuel = draft.fuelModel(avgKmPerLiter, fuelPricePerLiter)
        TripDistanceCard(
            draft = draft,
            fuel = fuel,
            attempted = attempted,
            focus = fields.distance,
            onEditRoute = { editImportedRequest = true }
        ) { activeField = null }
        if (draft.availableRoutes.any { !it.isApproximate }) {
            TripRoutePicker(draft, vehicleType, fuel)
        }

        draft.nearbyRoute?.let { saved ->
            val km = saved.route.oneWayKm * if (draft.isRoundTrip) 2 else 1
            val places = listOfNotNull(saved.start, saved.via, saved.end).joinToString(" → ") { it.title }
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Nearby saved route", fontWeight = FontWeight.SemiBold)
                    Text(places, style = MaterialTheme.typography.bodyMedium)
                    Text("The pins differ. Use this estimate and keep your selected places?",
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = draft::confirmNearbyRoute) {
                        Text("Use ${formatTripKm(km)} km estimate")
                    }
                }
            }
        }

        // Optional rough fallback when road lookup failed
        if (routeFailed && start != null && end != null) {
            val rough = roughRoadEstimate(start, end, via, draft.avoidMotorways)
            if (rough.oneWayKm > 0.5) {
                val roughKm = if (draft.isRoundTrip) rough.oneWayKm * 2.0 else rough.oneWayKm
                Surface(
                    onClick = {
                        draft.applyRoughEstimate(rough)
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

        val tripKm = draft.parsedKm()
        if (showCostSection && tripKm != null) {
            val itinerary = draft.value()
            val history = remember(historyEntries, itinerary?.routeKey(), editingId) {
                itinerary?.let { routeHistory(historyEntries, it, editingId) }
            }
            if (history != null) RouteHistoryCard(history, draft)
            TripFuelSummary(tripKm, fuel, draft.isRoundTrip, vehicleType, draft.fuelInputs)
            TransportEditor(draft, fuel, tripKm)
        }

        // One-tap helper: add trip distance to the previous odometer reading
        if (showCostSection && baseOdometer > 0 && tripKm != null && onOdometerLinkChange != null) {
            val suggestedOdo = baseOdometer + tripKm
            val alreadyMatches = currentEnteredOdometer != null &&
                kotlin.math.abs(currentEnteredOdometer - suggestedOdo) < 1.0
            val accent = if (alreadyMatches) iOSGreen else MaterialTheme.colorScheme.primary
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOdometerLinkChange(!odometerLinkedToTrip)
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
                            if (odometerLinkedToTrip) {
                                "Odometer linked · %,.0f km (+%s km) · Unlink".format(suggestedOdo, formatTripKm(tripKm))
                            } else {
                                "Odometer matches %,.0f km (+%s km)".format(suggestedOdo, formatTripKm(tripKm))
                            }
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
        if (usedOsmData || (draft.from.isNotBlank() && draft.to.isNotBlank())) {
            val links = LocalUriHandler.current
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (usedOsmData) {
                    Text(
                        "© OpenStreetMap · GeoNames",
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
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable {
                                links.openUri(draft.mapsUrl(vehicleType))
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
                            if (vehicleType == "TRUCK") "Google Maps (car mode)" else "Check in Google Maps",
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
                        key = { "${it.trip.tripFrom}|${it.trip.tripTo}|${it.trip.tripVia.orEmpty()}|${it.trip.tripKm}|${it.trip.isRoundTrip == true}" }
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
                                val isRoundTrip = opt.trip.isRoundTrip == true
                                val arrow = if (isRoundTrip) "⇄" else "→"
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        "${opt.trip.tripFrom} $arrow ${opt.trip.tripTo}",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isRoundTrip) {
                                        Text(
                                            "Two-way: ${opt.trip.tripFrom} → ${opt.trip.tripTo} → ${opt.trip.tripFrom}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isRoundTrip || !opt.trip.tripVia.isNullOrBlank()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (isRoundTrip) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        "Round trip",
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                            opt.trip.tripVia?.takeIf { it.isNotBlank() }?.let { viaText ->
                                                val lowerVia = viaText.lowercase(Locale.getDefault())
                                                val isMotorway = isMotorwayTrip(opt.trip)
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
