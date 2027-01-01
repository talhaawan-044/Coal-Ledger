package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.components.IosSwitch
import com.example.awancoalledger.ui.components.LiquidSegmentedControl
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed

/** Decorative streets for the map shortcut. Only show a route line when geometry exists. */
@Composable
internal fun TripMapBanner(draft: TripDraft, openMap: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val routes = draft.availableRoutes
    val geometry = routes.getOrNull(draft.selectedRouteIndex)?.geometry.orEmpty()
    val hasLine = geometry.size > 1
    val bannerHeight = if (LocalConfiguration.current.screenHeightDp < 700) 66.dp else 94.dp
    Box(Modifier.fillMaxWidth()) {
        if (hasLine) {
            RouteSketch(routes, draft.selectedRouteIndex, draft.viaPoint, draft::selectRouteOption)
        } else {
            val dark = colors.surface.luminance() < 0.5f
            val land = if (dark) Color(0xff252e39) else Color(0xffe7edf3)
            val street = if (dark) Color(0xff424e5c) else Color.White
            val water = if (dark) Color(0xff174a70) else Color(0xffa3d9ff)
            val park = if (dark) Color(0xff24493f) else Color(0xffbce8ce)
            Canvas(Modifier.fillMaxWidth().height(bannerHeight).clipToBounds()) {
                drawRect(land)
                scale(size.width / 360f, size.height / 94f, pivot = Offset.Zero) {
                    drawPath(Path().apply {
                        moveTo(0f, 0f); lineTo(83f, 0f); lineTo(69f, 38f); lineTo(0f, 23f); close()
                        moveTo(246f, 94f); lineTo(298f, 53f); lineTo(337f, 94f); close()
                        moveTo(286f, 0f); lineTo(344f, 0f); lineTo(311f, 28f); close()
                    }, park)
                    for (x in -20..218 step 38) drawLine(street, Offset(x + 34f, 0f), Offset(x.toFloat(), 94f), 3f)
                    for (y in -38..100 step 30) drawLine(street, Offset(0f, y.toFloat()), Offset(216f, y + 54f), 3f)
                    for (x in 162..368 step 30) drawLine(street, Offset(x.toFloat(), 0f), Offset(x + 89f, 94f), 3f)
                    for (x in 277..480 step 38) drawLine(street, Offset(x.toFloat(), 0f), Offset(x - 118f, 94f), 3f)
                    drawPath(Path().apply {
                        moveTo(142f, -8f)
                        cubicTo(150f, 44f, 226f, 22f, 213f, 102f)
                    }, water, style = Stroke(22f))
                    drawPath(Path().apply {
                        moveTo(-8f, 84f); lineTo(130f, 53f)
                        cubicTo(205f, 36f, 223f, 115f, 323f, 16f)
                        lineTo(351f, -8f)
                    }, street, style = Stroke(8f))
                    drawCircle(colors.primary.copy(alpha = 0.18f), 16f, Offset(271f, 58f))
                }
            }
            Box(Modifier.fillMaxWidth().height(bannerHeight).clickable(onClick = openMap)
                .semantics { contentDescription = "Choose a pin on the map" },
                contentAlignment = Alignment.CenterStart) {
                Icon(Icons.Outlined.Place, null, tint = colors.primary,
                    modifier = Modifier.fillMaxWidth(0.81f).wrapContentWidth(Alignment.End)
                        .offset(y = (-6).dp).size(38.dp))
            }
        }
        Surface(
            onClick = openMap,
            modifier = Modifier.align(if (hasLine) Alignment.TopEnd else Alignment.CenterStart)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            shape = CircleShape, color = colors.surface
        ) {
            Row(Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Outlined.Map, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Text(if (hasLine) "Full map" else "Map", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
internal fun RowScope.TripShortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = colors.primary)
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun TripDistanceCard(
    draft: TripDraft,
    fuel: TripFuelModel,
    attempted: Boolean,
    focus: FocusRequester,
    onEditRoute: (() -> Unit)? = null,
    onDistanceFocus: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val km = draft.parsedKm()
    val estimate = km?.let { fuel.estimate(it, draft.isRoundTrip) }
    val routing = draft.request != null
    val invalid = attempted && km == null && !routing
    val muted = colors.onSurface.copy(alpha = 0.68f)
    var focused by remember { mutableStateOf(false) }

    @Composable fun Distance(modifier: Modifier) {
        val style = TextStyle(
            fontSize = if (draft.distance.length > 6) 22.sp else 30.sp,
            fontWeight = FontWeight.Bold, color = if (invalid) colors.error else colors.onSurface,
            fontFeatureSettings = "tnum"
        )
        val transform = remember { DecimalThousandsVisualTransformation() }
        val formatted = transform.filter(AnnotatedString(draft.distance.ifBlank { "0" })).text
        val measured = rememberTextMeasurer().measure(formatted, style, softWrap = false)
        val numberWidth = with(LocalDensity.current) { measured.size.width.toDp() + 3.dp }
        BasicTextField(
            value = draft.distance,
            readOnly = draft.imported != null,
            onValueChange = {
                val clean = sanitizeDecimalInput(it).take(14)
                if (clean != draft.distance) draft.updateManualDistance(clean)
            },
            modifier = modifier.focusRequester(focus).onFocusChanged {
                focused = it.isFocused
                if (focused) onDistanceFocus()
            }.semantics { contentDescription = "Distance" },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            visualTransformation = transform,
            cursorBrush = SolidColor(colors.primary),
            textStyle = style,
            decorationBox = { input ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (draft.isRoundTrip) "Total distance" else "Distance",
                        style = MaterialTheme.typography.labelLarge,
                        color = when { invalid -> colors.error; focused -> colors.primary; else -> muted })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f, fill = false).width(numberWidth),
                            contentAlignment = Alignment.CenterStart) {
                            if (draft.distance.isEmpty()) Text("0", fontSize = 30.sp,
                                color = muted, fontWeight = FontWeight.Bold)
                            input()
                        }
                        Text(" km", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = muted)
                    }
                }
            }
        )
    }

    @Composable fun Estimate(value: TripFuelEstimate, modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Est. fuel", style = MaterialTheme.typography.labelLarge, color = muted)
            Text("%,.1f L".format(value.liters), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            value.cost?.let { Text("Rs. %,.0f".format(it), style = MaterialTheme.typography.bodySmall, color = muted) }
        }
    }

    Surface(shape = RoundedCornerShape(24.dp), color = colors.surface) {
        Column {
            Column(Modifier.fillMaxWidth().background(colors.primary.copy(alpha = if (focused) 0.13f else 0.075f))
                .padding(horizontal = 18.dp, vertical = 14.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stack = maxWidth < (if (draft.canRoute) 330.dp else 275.dp) * LocalDensity.current.fontScale ||
                        draft.distance.length > 7
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Distance(Modifier.weight(1f))
                            if (estimate != null && !stack) {
                                VerticalDivider(Modifier.height(48.dp), color = colors.outline.copy(alpha = 0.5f))
                                Estimate(estimate, Modifier.weight(1f).padding(start = 16.dp))
                            }
                            if (routing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else if (draft.canRoute && draft.imported == null) IconButton(onClick = draft::recalculate) {
                                Icon(Icons.Outlined.Refresh, if (draft.routeFailed) "Retry route" else "Recalculate",
                                    tint = colors.primary)
                            }
                        }
                        if (estimate != null && stack) Text("Est. fuel · ${estimate.summary()}",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val hint = when {
                    invalid -> "Enter a distance greater than zero."
                    draft.message.isNotBlank() -> draft.message
                    km == null -> "Select places for a route or enter km here."
                    else -> null
                }
                if (hint != null) Text(hint, Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.bodySmall, color = if (invalid) colors.error else muted)
            }
            if (draft.imported != null) {
                val route = draft.imported!!
                val outboundStops = route.itinerary?.outbound
                val returnStops = route.itinerary?.returning
                val outLabel = outboundStops?.let { "Outbound · ${it.first().title} → ${it.last().title}" } ?: "One-way"
                val backLabel = returnStops?.let { "Return · ${it.first().title} → ${it.last().title}" } ?: "Return"
                IosFormDivider(16.dp)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(8.dp).background(iOSGreen, CircleShape))
                        Text(
                            text = outLabel,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatTripKm(route.route.oneWayKm)} km",
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                                color = colors.onSurface
                            )
                        )
                    }
                    route.route.returnKm?.let { backKm ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(8.dp).background(iOSRed, CircleShape))
                            Text(
                                text = backLabel,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatTripKm(backKm)} km",
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    color = colors.onSurface
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onEditRoute != null) {
                            Surface(
                                onClick = onEditRoute,
                                shape = RoutePillShape,
                                color = colors.primary.copy(alpha = 0.12f),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Outlined.Edit, null, Modifier.size(15.dp), tint = colors.primary)
                                    Text(
                                        "Edit route",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = draft::unlockManual,
                            shape = RoutePillShape,
                            color = colors.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.LockOpen, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                                Text(
                                    "Unlock manual",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                return@Column
            }
            Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                LiquidSegmentedControl(
                    options = listOf("One-way", "Round trip (×2)"),
                    selectedIndex = if (draft.isRoundTrip) 1 else 0,
                    onSelect = { draft.toggleRoundTrip(it == 1) }, height = 42.dp
                )
            }
            IosFormDivider(16.dp)
            Row(
                Modifier.fillMaxWidth().clickable { draft.toggleAvoidMotorways(!draft.avoidMotorways) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(Icons.AutoMirrored.Outlined.AltRoute, iOSOrange)
                Spacer(Modifier.width(12.dp))
                Text("Avoid motorways", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                IosSwitch(checked = draft.avoidMotorways, onCheckedChange = draft::toggleAvoidMotorways)
            }
        }
    }
}

@Composable
internal fun RoutePlaceInput(
    label: String, placeholder: String, value: String, focus: FocusRequester,
    invalid: Boolean, searching: Boolean, favorite: Boolean?,
    onFavorite: () -> Unit, onFocus: () -> Unit, onDone: () -> Unit,
    onChange: (String) -> Unit, onClear: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val stop = label == "Stop"
    val muted = colors.onSurface.copy(alpha = 0.6f)
    Row(
        Modifier.fillMaxWidth()
            .background(colors.primary.copy(alpha = if (focused) 0.06f else 0f))
            .padding(start = 12.dp, end = if (focused) 8.dp else 54.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            when (label) {
                "From" -> Icon(Icons.Outlined.RadioButtonChecked, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                "Stop" -> Icon(Icons.Outlined.StopCircle, null, tint = iOSOrange, modifier = Modifier.size(18.dp))
                else -> Icon(Icons.Outlined.Place, null, tint = iOSRed, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged {
                focused = it.isFocused
                if (focused) onFocus()
            }.semantics { contentDescription = label },
            decorationBox = { input ->
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(label, style = MaterialTheme.typography.labelMedium,
                        color = when { invalid -> colors.error; focused -> colors.primary; else -> muted })
                    Box(Modifier.fillMaxWidth().heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, fontSize = 17.sp, color = muted,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        input()
                    }
                }
            }
        )
        if (favorite != null) {
            IconButton(onClick = onFavorite, modifier = Modifier.size(38.dp)) {
                Icon(if (favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                    if (favorite) "Edit favorite" else "Save favorite",
                    tint = if (favorite) iOSOrange else muted, modifier = Modifier.size(21.dp))
            }
        }
        if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        if (stop || value.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Outlined.Cancel, if (stop) "Remove stop" else "Clear $label",
                    modifier = Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            }
        }
    }
}
