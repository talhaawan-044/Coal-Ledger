package com.example.awancoalledger.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.ui.components.IOSAlertDialog
import com.example.awancoalledger.ui.components.IOSDialogButton
import com.example.awancoalledger.ui.components.LiquidSegmentedControl
import com.example.awancoalledger.ui.theme.ErrorRed
import com.example.awancoalledger.ui.theme.iOSOrange
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedLocationsSettingsSheet(
    onDismiss: () -> Unit,
    onCountChanged: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val owner = remember { importOwner() }
    val draftStore = remember(context, owner) { RouteImportStore(context, owner) }
    val draftVersion by RouteImportStore.version.collectAsState()
    var draftCount by remember(draftStore) { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf<ImportDraft?>(null) }
    importing?.let { RouteImportDialog(it, { importing = null }) }
    val store = remember(context) { tripLibraryStore(context) }
    val storeVersion by TripLibraryStore.version.collectAsState()

    LaunchedEffect(draftStore, draftVersion, importing) {
        draftCount = try {
            draftStore.access().size
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    var library by remember(store) { mutableStateOf(TripLibrary()) }
    var loading by remember(store) { mutableStateOf(true) }
    var tab by remember { mutableIntStateOf(0) } // 0 = Places, 1 = Routes
    var query by remember { mutableStateOf("") }
    var confirmClearAll by remember { mutableStateOf(false) }

    suspend fun mutate(toast: String? = null, change: ((TripLibrary) -> TripLibrary)? = null) {
        try {
            val updated = store.access(change)
            library = updated
            onCountChanged(updated.places.size + updated.routes.size)
            if (toast != null) {
                Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Toast.makeText(context, "Could not update saved locations", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(store, storeVersion) {
        if (library.places.isEmpty() && library.routes.isEmpty() && storeVersion == 0L) loading = true
        mutate()
        loading = false
    }

    val normalizedQuery = query.trim().lowercase(Locale.ENGLISH)
    val filteredPlaces = remember(library.places, normalizedQuery) {
        if (normalizedQuery.isEmpty()) library.places
        else library.places.filter { place ->
            place.title.lowercase(Locale.ENGLISH).contains(normalizedQuery) ||
                place.subtitle.lowercase(Locale.ENGLISH).contains(normalizedQuery)
        }
    }
    val filteredRoutes = remember(library.routes, normalizedQuery) {
        if (normalizedQuery.isEmpty()) library.routes
        else library.routes.filter { route ->
            listOfNotNull(route.start.title, route.via?.title, route.end.title, route.route.viaLabel, route.itinerary?.points?.joinToString { it.title })
                .joinToString(" ")
                .lowercase(Locale.ENGLISH)
                .contains(normalizedQuery)
        }
    }

    val currentTabCount = if (tab == 0) library.places.size else library.routes.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved Locations",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Manual ledger backups exclude saved places and offline routes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (currentTabCount > 1) {
                    TextButton(onClick = { confirmClearAll = true }) {
                        Text(
                            text = "Clear all",
                            color = ErrorRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            LiquidSegmentedControl(
                options = listOf(
                    "Places (${library.places.size})",
                    "Routes (${library.routes.size})"
                ),
                selectedIndex = tab,
                onSelect = { tab = it },
                height = 40.dp
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(if (tab == 0) "Search saved places" else "Search saved routes") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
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

            if (tab == 1) {
                ImportRouteActionRow(
                    draftCount = draftCount,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        importing = ImportDraft()
                    }
                )
            }
            when {
                loading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    }
                }
                tab == 0 && filteredPlaces.isEmpty() -> {
                    EmptyLocationsPlaceholder(
                        if (library.places.isEmpty()) "No saved places yet."
                        else "No matching saved places."
                    )
                }
                tab == 1 && filteredRoutes.isEmpty() -> {
                    EmptyLocationsPlaceholder(
                        if (library.routes.isEmpty()) "No saved routes yet."
                        else "No matching saved routes."
                    )
                }
                tab == 0 -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(
                            items = filteredPlaces,
                            key = { "${it.title}|${it.lat}|${it.lon}" }
                        ) { place ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.Star,
                                        contentDescription = null,
                                        tint = iOSOrange,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = place.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.5f, %.5f", place.lat, place.lon),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (place.subtitle.isNotBlank()) {
                                            Text(
                                                text = place.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch {
                                                mutate("Removed \"${place.title}\"") { it.withoutPlace(place) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove ${place.title}",
                                            tint = ErrorRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(
                            items = filteredRoutes,
                            key = { "${it.savedAt}|${it.start.lat},${it.start.lon}|${it.end.lat},${it.end.lon}|${it.via?.lat},${it.via?.lon}|${it.vehicleType}|${it.avoid}|${it.roundTrip}|${it.route.oneWayKm}|${it.route.durationMinutes}|${it.route.hasTolls}" }
                        ) { saved ->
                            val arrow = if (saved.roundTrip) "⇄" else "→"
                            val km = saved.totalKm
                            val label = listOfNotNull(
                                "${formatTripKm(km)} km",
                                saved.itinerary?.points?.joinToString(" → ") { it.title },
                                saved.route.viaLabel.takeIf { it.isNotBlank() },
                                saved.vehicleType.lowercase(Locale.ENGLISH).replaceFirstChar { it.uppercase() }
                            ).joinToString(" · ")
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.Route,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${saved.start.title} $arrow ${saved.end.title}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        saved.via?.let { via ->
                                            Text(
                                                text = "via ${via.title}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch {
                                                mutate("Removed saved route") { it.withoutRoute(saved) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove saved route",
                                            tint = ErrorRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        val targetLabel = if (tab == 0) "saved places" else "saved routes"
        IOSAlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = "Clear all $targetLabel?",
            message = "This removes all $targetLabel from this device and your synced account. Your trip logs and fuel entries will not be affected.",
            buttons = {
                IOSDialogButton(
                    text = "Clear all",
                    color = ErrorRed,
                    fontWeight = FontWeight.Bold,
                    onClick = {
                        confirmClearAll = false
                        scope.launch {
                            mutate("Cleared all $targetLabel") { lib ->
                                if (tab == 0) lib.copy(places = emptyList())
                                else lib.copy(routes = emptyList())
                            }
                        }
                    }
                )
                IOSDialogButton(
                    text = "Cancel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    isLast = true,
                    onClick = { confirmClearAll = false }
                )
            }
        )
    }
}

@Composable
private fun EmptyLocationsPlaceholder(message: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
