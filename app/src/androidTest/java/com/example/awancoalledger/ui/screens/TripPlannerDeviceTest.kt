package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripPlannerDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun offlineRouteMapAndCosts() {
        val draft = TripDraft(null).apply {
            enabled = true
            useOffline(OfflineRoute(PlacePoint("Islamabad", "", 33.69, 73.04),
                PlacePoint("Lahore", "", 31.52, 74.35), null, "TRUCK", false, false,
                RouteEstimate(300.0, 240, "M-2", "M-2 Motorway", true, geometry = listOf(
                    GeoPoint(33.69, 73.04), GeoPoint(32.5, 72.7), GeoPoint(31.52, 74.35)
                ))), "TRUCK")
            transport.enabled = true
            transport.tolls = "2000"
            transport.revenue = "50000"
        }
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TripFields(draft, emptyList(), null, false, emptyList(), "TRUCK", 3.0, 260.0)
                }
            }
        }
        compose.onNodeWithText("Full map").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Zoom in").performClick()
        compose.onNodeWithContentDescription("Fit route").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Round trip (×2)").performScrollTo().performClick()
        compose.onNodeWithText("Trip loss").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(-4000.0, draft.forSave(3.0, 260.0, TripOdometer("", null))!!.tripCosts!!.profit!!, 0.0)
        }
    }

    @Test fun unlinkedEstimateStaysFrozenAfterRoundTripToggleAndSave() {
        val entry = FuelEntry(id = 4, mileage = 10013.0, liters = 5.0, amount = 1300.0,
            trip = FuelTrip("Depot", "Gate", 13.0, tripOdometerEstimated = true))
        var captured: FuelEntry? = null
        compose.setContent {
            MaterialTheme {
                LogEntryModal(
                    previous = emptyList(), entry = entry, initialTab = 0, plate = "TEST",
                    onDismiss = {}, onAddFuel = { _, _, _, _, _, _, _ -> },
                    onAddService = { _, _, _, _, _, _, _ -> },
                    onUpdateFuel = { captured = it }, onUpdateService = {}
                )
            }
        }
        compose.onNodeWithText("Unlink", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Round trip (×2)").performScrollTo().performClick()
        compose.onNodeWithText("Save changes").performClick()
        compose.runOnIdle {
            val result = requireNotNull(captured)
            assertEquals(10013.0, result.mileage, 0.0)
            assertEquals(26.0, result.trip!!.tripKm, 0.0)
            assertEquals(true, result.trip?.tripOdometerEstimated)
            assertEquals(false, result.trip?.tripOdometerLinked)
        }
    }

    @Test fun nearbyFallbackRequiresAChoiceAndKeepsTheNewGate() {
        val start = PlacePoint("Depot", "", 33.70, 73.04)
        val gate = PlacePoint("New gate", "", 33.60, 73.04)
        val offline = OfflineRoute(start, gate.copy(title = "Old gate", lat = 33.6004),
            null, "TRUCK", false, false, RouteEstimate(13.0, 22))
        val draft = TripDraft(null).apply {
            enabled = true
            selectOrigin(start)
            selectDestination(gate)
            completeLookup(request!!, emptyList(), "TRUCK", TripLibrary(routes = listOf(offline)))
        }
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TripFields(draft, emptyList(), null, false, emptyList(), "TRUCK", 3.0, 260.0)
                }
            }
        }
        compose.onNodeWithText("Use 13 km estimate").performScrollTo().performClick()
        compose.onNodeWithText("Motorway status unknown", substring = true).performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(gate, draft.destination)
            assertEquals("New gate", draft.value()!!.tripTo)
            assertEquals(13.0, draft.value()!!.tripKm, 0.0)
        }
    }
}
