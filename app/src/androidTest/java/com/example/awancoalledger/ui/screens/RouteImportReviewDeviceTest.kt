package com.example.awancoalledger.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class RouteImportReviewDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pasteRoundTripThenEnterIndependentDistancesOffline() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = RouteImportStore(context, importOwner())
        val initial = ImportDraft()
        val open = mutableStateOf(true)
        try {
            compose.setContent {
                MaterialTheme {
                    if (open.value) RouteImportDialog(initial, { open.value = false }, plannerVehicle = "TRUCK")
                }
            }
            compose.onNodeWithText("Paste Google Maps directions").performTextInput(
                "https://www.google.com/maps/dir/32.66872,72.51577/33.6844,73.0479/32.66872,72.51577/"
            )
            compose.onNodeWithText("Review stops").performClick()
            compose.waitUntil(10000) {
                compose.onAllNodesWithText("Turnaround").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Return").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Enter distance manually").performScrollTo().performClick()
            compose.onNodeWithText("Outbound km").performScrollTo().performTextInput("208")
            compose.onNodeWithText("Return km").performScrollTo().performTextInput("221")
            compose.onNodeWithText("Apply distance").performScrollTo().performClick()
            compose.onNodeWithText("Manual distance · 429 km").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Save Route", ignoreCase = true).assertDoesNotExist()
        } finally {
            compose.runOnIdle { open.value = false }
            compose.waitForIdle()
            runBlocking { store.remove(initial.id) }
        }
    }
}
