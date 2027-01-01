package com.example.awancoalledger.ui.components

import android.content.Context
import androidx.core.content.edit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal const val NOTES_VERSION = "2.6.0"
// Show revised notes once to testers who saw the earlier 2.6.0 preview.
private const val NOTES_REVISION = "$NOTES_VERSION-route-import"

private val highlights = listOf(
    "Import routes from Google Maps" to
        "Share directions to Coal Ledger or paste a link in Trip Planner. Review stops, choose a vehicle and calculate the return separately. Save a draft on this device or use the route in a trip.",
    "Plan trips on the map" to
        "Compare routes, add a stop or avoid motorways. Save a route to reuse it offline.",
    "Find places offline" to
        "Search over 163,000 places in Pakistan without a connection. You can also share a pin from Google Maps to Coal Ledger.",
    "Enter fuel receipts faster" to
        "Enter any two of liters, price per liter and amount. Coal Ledger calculates the third. You can also record partial fills.",
    "See what each trip earned" to
        "Add tolls, driver pay, loading costs and freight revenue to see profit and cost per tonne. Reports keep transport costs separate from fuel spending.",
    "More accurate reports" to
        "Trip costs now use decimal rounding. CSV and PDF reports include transport costs and profit.",
    "Saved locations and sync" to
        "Manage favorites and routes in Settings. Long routes keep a simplified map when synced. Pending uploads stay tied to your account.",
    "Before you change phones" to
        "Manual ledger backups exclude saved places and routes. Sync them while signed in before switching devices."
)

@Composable
internal fun WhatsNewOnLaunch() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("release_notes", Context.MODE_PRIVATE) }
    var open by remember(prefs) { mutableStateOf(prefs.getString("seen", null) != NOTES_REVISION) }
    if (open) {
        WhatsNewDialog {
            prefs.edit { putString("seen", NOTES_REVISION) }
            open = false
        }
    }
}

@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    val colors = iosMenuColors()
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.48f).dp
    IOSAlertDialog(
        title = "What's New in $NOTES_VERSION",
        onDismissRequest = onDismiss,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                highlights.forEach { (heading, detail) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(heading, color = colors.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(detail, color = colors.secondaryLabel, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                }
                Text("Reopen in Settings → What's New", color = colors.label, fontSize = 13.sp)
            }
        },
        buttons = {
            IOSDialogButton(text = "Got it", onClick = onDismiss, fontWeight = FontWeight.SemiBold, isLast = true)
        }
    )
}
