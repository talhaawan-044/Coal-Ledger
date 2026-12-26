package com.example.awancoalledger.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.awancoalledger.data.FuelEntry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FuelEntryDeviceTest {
    @get:Rule val compose = createComposeRule()
    private var saved: FuelEntry? = null
    private val inPlanner = hasAnyAncestor(isRoot() and hasAnyDescendant(hasText("Trip details")))

    private fun openEntry() {
        compose.setContent {
            MaterialTheme {
                LogEntryModal(
                    previous = emptyList(), initialTab = 0, plate = "TEST", lastFuelPrice = 260.0,
                    onDismiss = {}, onUpdateFuel = {}, onUpdateService = {},
                    onAddService = { _, _, _, _, _, _, _ -> },
                    onAddFuel = { mileage, liters, amount, date, trip, full, note ->
                        saved = FuelEntry(mileage = mileage, liters = liters, amount = amount,
                            date = date, trip = trip, isFullTank = full, note = note)
                    }
                )
            }
        }
    }

    @Test fun amountFirstSkipsCalculatedLitersAndSavesPartialFill() {
        openEntry()
        val total = compose.onNodeWithContentDescription("Total paid")
        total.performTextInput("15600")
        compose.onNodeWithContentDescription("Liters").assertTextContains("60")
        total.performImeAction()
        compose.onNodeWithContentDescription("Odometer").assertIsFocused().performTextInput("10230")
        compose.onNodeWithText("Full tank").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Add a note").performScrollTo().performTextInput("Depot")
        compose.onNodeWithText("Save fuel entry").performClick()
        compose.runOnIdle {
            val entry = requireNotNull(saved)
            assertEquals(10230.0, entry.mileage, 0.0)
            assertEquals(15600.0, entry.amount, 0.0)
            assertEquals(60.0, entry.liters, 0.0)
            assertEquals(false, entry.isFullTank)
            assertEquals("Depot", entry.note)
        }
    }

    @Test fun invalidSaveFocusesTheFirstMissingField() {
        openEntry()
        compose.onNodeWithText("Save fuel entry").performClick()
        compose.onNodeWithContentDescription("Total paid").assertIsFocused()
        compose.onNodeWithContentDescription("Liters").performTextInput("6")
        compose.onNodeWithText("Save fuel entry").performClick()
        compose.onNodeWithContentDescription("Odometer").assertIsFocused()
        compose.runOnIdle { assertNull(saved) }
    }

    @Test fun switchingToServiceKeepsFuelReceiptSeparate() {
        openEntry()
        compose.onNodeWithContentDescription("Liters").performTextInput("5")
        compose.onNodeWithText("Services").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Cost").assertTextContains("")
        compose.onNodeWithContentDescription("Cost").performTextInput("450")
        compose.onNodeWithText("Fuel").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Total paid").assertTextContains("1,300")
        compose.onNodeWithContentDescription("Liters").assertTextContains("5")
    }

    @Test fun addTripWithStopAndManualReturnDistance() {
        openEntry()
        compose.onNodeWithText("Add trip").performScrollTo().performClick()
        compose.onNodeWithText("Add stop").performScrollTo().performClick()
        compose.onNodeWithText("Choose starting point").performClick()
        compose.onNodeWithContentDescription("From").assertIsFocused().performTextInput("A")
        compose.onNodeWithContentDescription("Stop").performScrollTo().performTextInput("B")
        compose.onNodeWithContentDescription("To").performScrollTo().performTextInput("C")
        compose.onNodeWithContentDescription("Distance").performScrollTo().performTextInput("13")
        compose.onNode(hasText("Round trip (×2)") and inPlanner).performScrollTo().performClick()
        compose.onNodeWithText("Use trip · 26 km").performClick()
        compose.onNodeWithContentDescription("Odometer").performScrollTo().performTextInput("12000")
        compose.onNodeWithContentDescription("Liters").performScrollTo().performTextInput("10")
        compose.onNodeWithText("Save fuel entry").performClick()
        compose.runOnIdle {
            val trip = requireNotNull(saved?.trip)
            assertEquals("A", trip.tripFrom)
            assertEquals("B", trip.tripVia)
            assertEquals("C", trip.tripTo)
            assertEquals(26.0, trip.tripKm, 0.0)
            assertEquals(true, trip.isRoundTrip)
        }
    }

    @Test fun closingAnEmptyTripStillAllowsFuelOnlySave() {
        openEntry()
        compose.onNodeWithText("Add trip").performScrollTo().performClick()
        compose.onNodeWithText("Trip details").assertIsDisplayed()
        compose.onNode(hasContentDescription("Close") and inPlanner).performClick()
        compose.onNodeWithText("Add trip").assertExists()
        compose.onNodeWithContentDescription("Odometer").performTextInput("12000")
        compose.onNodeWithContentDescription("Liters").performTextInput("10")
        compose.onNodeWithText("Save fuel entry").performClick()
        compose.runOnIdle { assertNull(requireNotNull(saved).trip) }
    }
}
