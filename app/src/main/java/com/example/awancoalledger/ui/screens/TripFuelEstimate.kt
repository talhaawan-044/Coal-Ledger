package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class TripFuelEstimate(val outbound: Double, val returning: Double, val cost: Double?) {
    val liters get() = outbound + returning

    fun summary() = "%,.1f L".format(liters) + (cost?.let { " · Rs. %,.0f".format(it) } ?: "")
}

internal data class TripFuelModel(
    val outboundKmL: Double,
    val price: Double?,
    val returnKmL: Double = outboundKmL,
    val outboundKm: Double? = null
) {
    fun estimate(totalKm: Double, roundTrip: Boolean): TripFuelEstimate? {
        if (!totalKm.isFinite() || totalKm <= 0 || !outboundKmL.isFinite() || outboundKmL <= 0) return null
        if (roundTrip && (!returnKmL.isFinite() || returnKmL <= 0)) return null
        val leg = if (roundTrip) outboundKm?.takeIf { it > 0 && it < totalKm } ?: (totalKm / 2) else totalKm
        val outbound = leg / outboundKmL
        val returning = if (roundTrip) (totalKm - leg) / returnKmL else 0.0
        val liters = outbound + returning
        if (!liters.isFinite()) return null
        val cost = price?.let { it * liters }?.takeIf { it.isFinite() && it > 0 }
        return TripFuelEstimate(outbound, returning, cost)
    }
}

internal class FuelAssumptions {
    var expanded by mutableStateOf(false)
    var outward by mutableStateOf("")
    var returning by mutableStateOf("")
    var tonnes by mutableStateOf("")

    fun model(average: Double, price: Double?): TripFuelModel {
        val outbound = if (outward.isBlank()) average else parseFlexibleNumber(outward) ?: 0.0
        val back = if (returning.isBlank()) outbound else parseFlexibleNumber(returning) ?: 0.0
        return TripFuelModel(outbound, price, back)
    }
}

@Composable
internal fun TripFuelSummary(
    km: Double, model: TripFuelModel, roundTrip: Boolean, vehicleType: String, inputs: FuelAssumptions
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val fuel = model.estimate(km, roundTrip)
    val truck = vehicleType == "TRUCK"
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(Icons.Outlined.LocalGasStation, colors.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Estimated fuel", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text(
                        fuel?.summary() ?: "Set km/L for an estimate",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    if (fuel != null) {
                        val rates = if (roundTrip) "Out %.1f · Back %.1f km/L".format(model.outboundKmL, model.returnKmL)
                            else "%.1f km/L".format(model.outboundKmL)
                        val price = model.price?.takeIf { it > 0 }?.let { " · Rs. %,.2f/L".format(it) }.orEmpty()
                        Text(rates + price, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        val tonnes = parseFlexibleNumber(inputs.tonnes)
                        if (truck && tonnes != null && tonnes > 0 && fuel.cost != null) {
                            Text(
                                "Fuel per tonne · Rs. %,.0f".format(fuel.cost / tonnes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    inputs.expanded = !inputs.expanded
                }) {
                    Icon(
                        if (inputs.expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        "Adjust fuel estimate",
                        tint = colors.onSurfaceVariant
                    )
                }
            }
            if (inputs.expanded || fuel == null) {
                IosFormDivider(startIndent = 16.dp)
                IosNumberRow(
                    icon = Icons.Outlined.ArrowOutward,
                    iconTint = colors.primary,
                    label = if (roundTrip) "Outbound km/L" else "Fuel rate",
                    placeholder = "Vehicle avg",
                    unit = "km/L",
                    value = inputs.outward,
                    onChange = { inputs.outward = it },
                    invalid = inputs.outward.isNotBlank() && (parseFlexibleNumber(inputs.outward) ?: 0.0) <= 0,
                    maxLength = 10,
                    useThousandsGrouping = false
                )
                if (roundTrip) {
                    IosFormDivider()
                    IosNumberRow(
                        icon = Icons.Outlined.Undo,
                        iconTint = colors.primary,
                        label = "Return km/L",
                        placeholder = "Same as out",
                        unit = "km/L",
                        value = inputs.returning,
                        onChange = { inputs.returning = it },
                        invalid = inputs.returning.isNotBlank() && (parseFlexibleNumber(inputs.returning) ?: 0.0) <= 0,
                        maxLength = 10,
                        useThousandsGrouping = false
                    )
                }
                if (truck) {
                    IosFormDivider()
                    IosNumberRow(
                        icon = Icons.Outlined.Scale,
                        iconTint = colors.onSurfaceVariant,
                        label = "Delivered load",
                        placeholder = "Optional",
                        unit = "t",
                        value = inputs.tonnes,
                        onChange = { inputs.tonnes = it },
                        invalid = inputs.tonnes.isNotBlank() && (parseFlexibleNumber(inputs.tonnes) ?: 0.0) <= 0,
                        maxLength = 10
                    )
                }
                if (roundTrip && fuel != null) {
                    Text(
                        "Outbound %,.1f L · Return %,.1f L".format(fuel.outbound, fuel.returning),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}
