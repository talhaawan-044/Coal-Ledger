package com.example.awancoalledger.ui.screens

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import com.example.awancoalledger.R
import com.example.awancoalledger.ui.components.IosSwitch
import com.example.awancoalledger.ui.components.LiquidSegmentedControl
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class RouteStatusTone { Info, Warning, Error }

internal data class RouteStatusNotice(val text: String, val tone: RouteStatusTone)

internal val RouteCardShape = RoundedCornerShape(22.dp)
internal val RoutePillShape = RoundedCornerShape(50)

@Composable
internal fun ImportRouteActionRow(
    draftCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Import Route",
    subtitle: String = if (draftCount > 0) {
        "$draftCount pending draft${if (draftCount == 1) "" else "s"} ready to review"
    } else {
        "From Google Maps link or saved draft"
    },
    wrappedInCard: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IosIconBadge(Icons.AutoMirrored.Outlined.AltRoute, colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (draftCount > 0) {
                Surface(
                    shape = RoutePillShape,
                    color = iOSOrange.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "$draftCount",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (colors.surface.luminance() < 0.5f) Color(0xFFFFB340) else Color(0xFFB25E00)
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
    if (wrappedInCard) {
        Surface(shape = RouteCardShape, color = colors.surface, content = content)
    } else {
        content()
    }
}

@Composable
internal fun RouteSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title.uppercase(),
        modifier = modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun RouteStatusBanner(
    text: String,
    tone: RouteStatusTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val accent: Color
    val bg: Color
    val resolvedIcon: ImageVector
    when (tone) {
        RouteStatusTone.Info -> {
            accent = colors.primary
            bg = if (dark) colors.surfaceVariant.copy(alpha = 0.65f) else colors.primary.copy(alpha = 0.08f)
            resolvedIcon = icon ?: Icons.Outlined.Info
        }
        RouteStatusTone.Warning -> {
            accent = if (dark) Color(0xFFFFB340) else Color(0xFFB25E00)
            bg = iOSOrange.copy(alpha = if (dark) 0.18f else 0.11f)
            resolvedIcon = icon ?: Icons.Outlined.WarningAmber
        }
        RouteStatusTone.Error -> {
            accent = colors.error
            bg = iOSRed.copy(alpha = if (dark) 0.20f else 0.10f)
            resolvedIcon = icon ?: Icons.Outlined.ErrorOutline
        }
    }
    val textColor = when (tone) {
        RouteStatusTone.Info -> colors.onSurface.copy(alpha = 0.85f)
        RouteStatusTone.Warning -> if (dark) Color(0xFFFFD699) else Color(0xFF6B3800)
        RouteStatusTone.Error -> colors.error
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = if (dark) 0.26f else 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = resolvedIcon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.padding(top = 1.dp).size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = textColor,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
internal fun RouteImportDialog(
    initial: ImportDraft,
    onClose: () -> Unit,
    plannerVehicle: String? = null,
    onUse: ((ImportDraft) -> Unit)? = null,
    average: Double = 0.0,
    price: Double? = null,
    initialMessage: String? = null
) {
    val context = LocalContext.current
    val owner = remember { importOwner() }
    val prefs = remember { context.getSharedPreferences("route_preferences", Context.MODE_PRIVATE) }
    val store = remember { RouteImportStore(context, owner) }
    val libraryStore = remember { tripLibraryStore(context, owner) }
    val scope = rememberCoroutineScope()
    val isResumed = remember { initial.stops.isNotEmpty() || initial.link.isNotBlank() }
    var draft by remember {
        val type = if (plannerVehicle == null && initial.estimate == null) {
            prefs.getString(owner, null) ?: initial.vehicle
        } else {
            initial.vehicle
        }
        mutableStateOf(initial.copy(vehicle = type))
    }
    var drafts by remember { mutableStateOf(emptyList<ImportDraft>()) }
    var library by remember { mutableStateOf(TripLibrary()) }
    var notice by remember {
        mutableStateOf(initialMessage?.let { RouteStatusNotice(it, RouteStatusTone.Warning) })
    }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var options by remember { mutableStateOf(emptyList<RouteEstimate>()) }
    var hadMultipleOptions by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var pendingDuplicate by remember { mutableStateOf<DuplicateRouteMatch?>(null) }
    var saving by remember { mutableStateOf(false) }
    var closed by remember { mutableStateOf(false) }
    val currentClose by rememberUpdatedState(onClose)
    val plan = remember(draft) { draft.plan() }
    val route = remember(draft.stops, draft.turn, draft.vehicle, draft.avoid, draft.estimate) { draft.route() }
    val validStops = remember(draft.stops) { draft.stops.mapNotNull { it.point() } }
    val hasRoadGeometry = (route?.route?.geometry?.size ?: 0) > 1
    val summary = remember(draft.id, route) {
        TripDraft(null).apply {
            if (route != null) useOffline(route, route.vehicleType)
            draft.budget?.applyTo(this)
        }
    }
    val reviewed = if (route == null) draft else draft.copy(budget = summary.budget())
    val version by TripLibraryStore.version.collectAsState()
    val scroll = rememberScrollState()

    DisposableEffect(owner) {
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener {
            if (importOwner() != owner) {
                closed = true
                currentClose()
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    LaunchedEffect(version) {
        try {
            library = libraryStore.access()
            drafts = store.access()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = RouteStatusNotice("Could not read saved routes or drafts.", RouteStatusTone.Error)
        }
    }
    val hasContent = draft.stops.isNotEmpty() || draft.link.isNotBlank()
    LaunchedEffect(reviewed, saving, closed) {
        if (saving || closed) return@LaunchedEffect
        if (!hasContent) {
            if (drafts.any { it.id == draft.id }) {
                try {
                    if (!closed) drafts = store.remove(draft.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    notice = RouteStatusNotice("Could not clear this draft.", RouteStatusTone.Error)
                }
            }
            return@LaunchedEffect
        }
        if (reviewed != initial) delay(250)
        if (saving || closed) return@LaunchedEffect
        try {
            drafts = store.put(reviewed)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = RouteStatusNotice("Draft could not be saved. Check available storage.", RouteStatusTone.Error)
        }
    }

    fun finish(
        discard: Boolean = false,
        save: Boolean = false,
        use: Boolean = false,
        replaceExisting: OfflineRoute? = null
    ) {
        if (saving || closed) return
        job?.cancel()
        saving = true
        // Prevent any delayed 250 ms autosave coroutine from recreating a discarded/saved draft.
        val terminal = discard || save
        if (terminal) closed = true
        scope.launch {
            try {
                check(owner == importOwner())
                if (save && route != null) {
                    libraryStore.access { old ->
                        val cleared = if (replaceExisting != null) old.withoutRoute(replaceExisting) else old
                        cleared.withRoute(route)
                    }
                    Toast.makeText(
                        context,
                        if (replaceExisting != null) "Saved route updated" else "Route saved for offline use",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                if (discard || save || !hasContent) store.remove(draft.id) else store.put(reviewed)
                pendingDuplicate = null
                closed = true
                if (use && route != null) onUse?.invoke(reviewed) else onClose()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                closed = false
                notice = RouteStatusNotice("Could not update local storage. Please retry.", RouteStatusTone.Error)
            } finally {
                saving = false
            }
        }
    }

    fun change(next: ImportDraft) {
        if (saving || closed) return
        if (next.estimate == null) {
            options = emptyList()
            hadMultipleOptions = false
        }
        preview = false
        draft = if (next.id == draft.id) next.copy(budget = reviewed.budget) else next
        notice = null
    }

    fun deleteDraft(saved: ImportDraft) {
        if (saving || busy || closed) return
        scope.launch {
            try {
                check(owner == importOwner())
                drafts = store.remove(saved.id)
                Toast.makeText(context, "Draft deleted", Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice = RouteStatusNotice("Could not delete this draft. Please retry.", RouteStatusTone.Error)
            }
        }
    }

    fun runLookup(action: suspend () -> Unit) {
        busy = true
        notice = null
        job = scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice = RouteStatusNotice("Lookup failed. Check your connection and retry.", RouteStatusTone.Error)
            } finally {
                busy = false
            }
        }
    }

    fun resolveLink() {
        runLookup {
            val result = resolveGoogleMapsLinkWithHint(draft.link.trim(), importDirections = true)
            val directions = result.directions
            if (directions == null || directions.error != null) {
                notice = when {
                    directions?.error != null -> RouteStatusNotice(directions.error, RouteStatusTone.Error)
                    result.retryLink != null -> RouteStatusNotice(
                        "Could not expand this link. Retry when online.",
                        RouteStatusTone.Warning
                    )
                    else -> RouteStatusNotice("Share directions with at least two stops.", RouteStatusTone.Warning)
                }
            } else {
                change(draft.copy(link = "", stops = directions.stops, turn = inferTurn(directions.stops)))
            }
        }
    }

    fun calculateRoutes() {
        val currentPlan = plan ?: return
        runLookup {
            options = calculateJourney(currentPlan, draft.vehicle, draft.avoid)
            hadMultipleOptions = options.size > 1
            if (options.isEmpty()) {
                notice = RouteStatusNotice(
                    "No complete ${draft.vehicle.lowercase()} route found. Retry or keep this draft.",
                    RouteStatusTone.Warning
                )
            } else {
                change(draft.copy(estimate = options.first()))
            }
        }
    }

    val vehicleCodes = remember { listOf("TRUCK", "CAR", "BIKE") }
    val vehicleLabels = remember { listOf("Truck", "Car", "Bike") }

    FullScreenRouteDialog(onDismissRequest = { finish() }) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime))
            ) {
                RouteImportHeader(
                    title = "Import Route",
                    subtitle = if (isResumed || draft.stops.isNotEmpty()) "Resume draft" else "From Google Maps",
                    hasStops = draft.stops.isNotEmpty(),
                    hasContent = hasContent,
                    enabled = !saving,
                    onClose = { finish() },
                    onHeaderAction = {
                        if (draft.stops.isEmpty() && draft.link.isNotBlank()) {
                            change(draft.copy(link = ""))
                        } else {
                            finish()
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(scroll)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    RouteStatusBanner(
                        text = "Stops imported from Google Maps. Road distance and route options are calculated by Coal Ledger.",
                        tone = RouteStatusTone.Info
                    )

                    if (draft.stops.isEmpty()) {
                        RoutePasteSection(
                            link = draft.link,
                            enabled = !busy,
                            onLinkChange = { change(draft.copy(link = it)) },
                            onClipboardMessage = { notice = it }
                        )

                        if (!hasContent && drafts.isNotEmpty()) {
                            RoutePendingImportsSection(
                                drafts = drafts,
                                enabled = !busy && !saving,
                                onReview = ::change,
                                onDelete = ::deleteDraft
                            )
                        }
                    } else {
                        if (route == null && validStops.size >= 2) {
                            RouteStopPreviewBanner(
                                stops = validStops,
                                turn = draft.turn,
                                onOpenMap = { preview = true }
                            )
                        }
                        RouteSectionHeader("Journey")
                        RouteStopTimeline(draft, library.places, !busy && !saving, ::change)

                        RouteSectionHeader("Vehicle & Options")
                        Surface(shape = RouteCardShape, color = MaterialTheme.colorScheme.surface) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    IosIconBadge(Icons.Outlined.DirectionsCar, MaterialTheme.colorScheme.primary)
                                    Text(
                                        "Vehicle type",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                                    LiquidSegmentedControl(
                                        options = vehicleLabels,
                                        selectedIndex = vehicleCodes.indexOf(draft.vehicle).coerceAtLeast(0),
                                        onSelect = { index ->
                                            val type = vehicleCodes[index]
                                            prefs.edit { putString(owner, type) }
                                            change(draft.copy(vehicle = type, estimate = null))
                                        },
                                        height = 42.dp,
                                        enabled = !busy
                                    )
                                }
                                IosFormDivider(16.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clickable(enabled = !busy) {
                                            change(draft.copy(avoid = !draft.avoid, estimate = null))
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IosIconBadge(Icons.AutoMirrored.Outlined.AltRoute, iOSOrange)
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "Avoid motorways",
                                        Modifier.weight(1f),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    IosSwitch(
                                        checked = draft.avoid,
                                        onCheckedChange = { change(draft.copy(avoid = it, estimate = null)) },
                                        enabled = !busy
                                    )
                                }
                            }
                        }

                        if (plan == null) {
                            RouteStatusBanner(
                                text = "Check each coordinate pair in Pakistan. Consecutive stops must differ.",
                                tone = RouteStatusTone.Error
                            )
                        } else {
                            if (!busy) {
                                RouteManualDistanceSheet(plan, route?.route) { result ->
                                    change(draft.copy(estimate = result))
                                }
                            }
                            val matches = library.routes.filter {
                                it.itinerary?.key() == plan.key() &&
                                    it.vehicleType == draft.vehicle && it.avoid == draft.avoid
                            }
                            if (matches.isNotEmpty()) {
                                Surface(shape = RouteCardShape, color = MaterialTheme.colorScheme.surface) {
                                    Column(Modifier.fillMaxWidth()) {
                                        matches.forEachIndexed { index, saved ->
                                            if (index > 0) IosFormDivider(16.dp)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 50.dp)
                                                    .clickable(enabled = !busy) {
                                                        change(draft.copy(estimate = saved.route))
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                IosIconBadge(Icons.Outlined.OfflinePin, MaterialTheme.colorScheme.primary)
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        "Reuse offline · ${formatTripKm(saved.totalKm)} km",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    if (saved.route.viaLabel.isNotBlank()) {
                                                        Text(
                                                            saved.route.viaLabel,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

                    if (busy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().clip(RoutePillShape)
                        )
                    }

                    notice?.let { RouteStatusBanner(text = it.text, tone = it.tone) }

                    if (route != null && !busy) {
                        if (!route.route.isApproximate && hadMultipleOptions && options.isEmpty()) {
                            RouteStatusBanner(
                                text = "Route alternatives were cleared after screen rotation. Tap Find alternatives to compare options again.",
                                tone = RouteStatusTone.Info
                            )
                        }
                        RouteSummarySection(
                            summary = summary,
                            route = route,
                            vehicle = draft.vehicle,
                            plannerVehicle = plannerVehicle,
                            options = options,
                            average = average,
                            price = price,
                            previewStops = validStops,
                            previewTurn = draft.turn,
                            onOpenMap = { preview = true },
                            onSelectOption = { choice -> change(draft.copy(estimate = choice)) }
                        )
                    }

                    if (hasContent && !busy) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TextButton(
                                onClick = { finish(discard = true) },
                                enabled = !saving,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Discard draft", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                RouteImportActionBar(
                    hasStops = draft.stops.isNotEmpty(),
                    canReview = draft.link.isNotBlank() && draft.link.length <= 16384,
                    canCalculate = plan != null,
                    route = route,
                    plannerVehicle = plannerVehicle,
                    canUse = onUse != null && route != null && (plannerVehicle == null || plannerVehicle == route.vehicleType),
                    hasContent = hasContent,
                    busy = busy,
                    saving = saving,
                    onCancelLookup = { job?.cancel() },
                    onReviewStops = ::resolveLink,
                    onCalculate = ::calculateRoutes,
                    onUse = { finish(use = true) },
                    onSave = {
                        val candidate = route ?: return@RouteImportActionBar
                        val duplicate = detectDuplicateRoute(library.routes, candidate)
                        if (duplicate.kind == DuplicateRouteKind.None) {
                            finish(save = true)
                        } else {
                            pendingDuplicate = duplicate
                        }
                    },
                    onSaveDraft = { finish() }
                )
            }
        }
        val dup = pendingDuplicate
        if (dup != null && route != null) {
            RouteDuplicateDialog(
                match = dup,
                candidate = route,
                enabled = !saving,
                onUseExisting = { existing ->
                    pendingDuplicate = null
                    val nextOptions = if (existing.vehicleType == draft.vehicle && existing.avoid == draft.avoid) {
                        options
                    } else {
                        emptyList()
                    }
                    options = nextOptions
                    hadMultipleOptions = nextOptions.size > 1
                    draft = draft.copy(
                        vehicle = existing.vehicleType,
                        avoid = existing.avoid,
                        estimate = existing.route,
                        budget = reviewed.budget
                    )
                    notice = RouteStatusNotice("Loaded existing saved route.", RouteStatusTone.Info)
                },
                onUpdateExisting = { existing -> finish(save = true, replaceExisting = existing) },
                onSaveAsNew = { finish(save = true) },
                onDismiss = { pendingDuplicate = null }
            )
        }
        if (preview) {
            TripMap(
                draft = summary,
                onDismiss = { preview = false },
                previewStops = if (hasRoadGeometry) emptyList() else validStops,
                previewTurn = if (hasRoadGeometry) null else draft.turn
            )
        }
    }
}

/**
 * Non-floating full-screen ComponentDialog matching TripMap so Android never offsets
 * the window below the status bar and clips the sticky bottom action bar off-screen.
 */
@Composable
private fun FullScreenRouteDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    val parentComposition = rememberCompositionContext()
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentContent by rememberUpdatedState(content)
    val hostContext = LocalContext.current
    val hostView = LocalView.current

    DisposableEffect(hostContext, hostView, parentComposition) {
        val dialog = ComponentDialog(hostContext, R.style.Theme_AwanCoalLedger_FullScreenDialog).apply {
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            onBackPressedDispatcher.addCallback(
                this,
                object : OnBackPressedCallback(true) {
                    override fun handleOnBackPressed() {
                        currentOnDismiss()
                    }
                }
            )
            window?.let { win ->
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                win.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    win.attributes = win.attributes.apply {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                WindowCompat.setDecorFitsSystemWindows(win, false)
            }
            val composeView = ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setParentCompositionContext(parentComposition)
                setContent {
                    val isLightBg = MaterialTheme.colorScheme.background.luminance() > 0.5f
                    SideEffect {
                        window?.let { win ->
                            WindowCompat.getInsetsController(win, win.decorView).apply {
                                isAppearanceLightStatusBars = isLightBg
                                isAppearanceLightNavigationBars = isLightBg
                            }
                        }
                    }
                    currentContent()
                }
            }
            setContentView(
                composeView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        dialog.show()
        onDispose {
            dialog.dismiss()
        }
    }
}

@Composable
private fun RouteImportHeader(
    title: String,
    subtitle: String,
    hasStops: Boolean,
    hasContent: Boolean,
    enabled: Boolean,
    onClose: () -> Unit,
    onHeaderAction: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = CircleShape,
                color = colors.surfaceVariant.copy(alpha = 0.85f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (hasContent) {
            Surface(
                onClick = onHeaderAction,
                enabled = enabled,
                shape = RoutePillShape,
                color = colors.primary.copy(alpha = 0.12f),
                modifier = Modifier.heightIn(min = 40.dp)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (!hasStops) "Clear" else "Save draft",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                }
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
private fun RouteImportActionBar(
    hasStops: Boolean,
    canReview: Boolean,
    canCalculate: Boolean,
    route: OfflineRoute?,
    plannerVehicle: String?,
    canUse: Boolean,
    hasContent: Boolean,
    busy: Boolean,
    saving: Boolean,
    onCancelLookup: () -> Unit,
    onReviewStops: () -> Unit,
    onCalculate: () -> Unit,
    onUse: () -> Unit,
    onSave: () -> Unit,
    onSaveDraft: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface.copy(alpha = 0.96f),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Transparent)
        ) {
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (busy) {
                    OutlinedButton(
                        onClick = onCancelLookup,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        shape = RoutePillShape
                    ) {
                        Text("Cancel lookup", fontWeight = FontWeight.SemiBold)
                    }
                } else if (!hasStops) {
                    Button(
                        onClick = onReviewStops,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        enabled = canReview && !saving,
                        shape = RoutePillShape
                    ) {
                        Text("Review stops", fontWeight = FontWeight.SemiBold)
                    }
                } else if (route == null) {
                    Button(
                        onClick = onCalculate,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        enabled = canCalculate && !saving,
                        shape = RoutePillShape
                    ) {
                        Text("Calculate Routes", fontWeight = FontWeight.SemiBold)
                    }
                    if (hasContent) {
                        TextButton(
                            onClick = onSaveDraft,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            enabled = !saving
                        ) {
                            Text("Save as Draft", fontWeight = FontWeight.Medium)
                        }
                    }
                } else {
                    if (canUse) {
                        Button(
                            onClick = onUse,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                            enabled = !saving,
                            shape = RoutePillShape
                        ) {
                            Text("Use in Trip", fontWeight = FontWeight.SemiBold)
                        }
                    } else if (plannerVehicle != null) {
                        RouteStatusBanner(
                            text = "Choose $plannerVehicle to use this route in the current trip.",
                            tone = RouteStatusTone.Warning
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!route.route.isApproximate) {
                            OutlinedButton(
                                onClick = onSave,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                enabled = !saving,
                                shape = RoutePillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Text(
                                    "Save Route",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (canCalculate) {
                            OutlinedButton(
                                onClick = onCalculate,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                enabled = !saving,
                                shape = RoutePillShape,
                                border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Text(
                                    "Find alternatives",
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
