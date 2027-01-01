package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Manual distance entry for imported journeys (supporting independent outbound
 * and return legs for round trips). Manual distances are never saved to saved_routes.
 */
@Composable
internal fun RouteManualDistanceSheet(
    plan: Itinerary,
    estimate: RouteEstimate?,
    apply: (RouteEstimate) -> Unit
) {
    var open by remember(plan.key()) { mutableStateOf(false) }
    Surface(shape = RouteCardShape, color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                onClick = { open = !open },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(
                    if (open) "Cancel manual entry" else "Enter distance manually",
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!open) return@Column
            var out by remember { mutableStateOf(estimate?.oneWayKm?.let(::formatTripKm).orEmpty()) }
            var back by remember { mutableStateOf(estimate?.returnKm?.let(::formatTripKm).orEmpty()) }
            OutlinedTextField(
                value = out,
                onValueChange = { out = sanitizeDecimalInput(it).take(10) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text(if (plan.round) "Outbound km" else "Distance in km") }
            )
            if (plan.round) {
                OutlinedTextField(
                    value = back,
                    onValueChange = { back = sanitizeDecimalInput(it).take(10) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("Return km") }
                )
                TextButton(
                    onClick = { back = out },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Use same distance for return")
                }
            }
            Text(
                "Manual distances apply to this trip only and are not synced to Saved Routes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val first = parseFlexibleNumber(out)?.takeIf { it.isFinite() && it > 0 }
            val second = parseFlexibleNumber(back)?.takeIf { it.isFinite() && it > 0 }
            Button(
                onClick = {
                    apply(
                        RouteEstimate(
                            requireNotNull(first),
                            null,
                            viaLabel = "Manual distance",
                            isApproximate = true,
                            returnKm = second.takeIf { plan.round }
                        )
                    )
                    open = false
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoutePillShape,
                enabled = first != null && (!plan.round || second != null)
            ) {
                Text("Apply distance", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
