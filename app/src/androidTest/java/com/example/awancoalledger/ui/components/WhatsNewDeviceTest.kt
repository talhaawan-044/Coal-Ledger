package com.example.awancoalledger.ui.components

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class WhatsNewDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun googleMapsRouteImportHasItsOwnSection() {
        compose.setContent { MaterialTheme { WhatsNewDialog {} } }
        compose.onNodeWithText("Import routes from Google Maps").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("paste a link in Trip Planner", substring = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Save a draft on this device", substring = true).assertExists()
        compose.onNodeWithText("Plan trips on the map").performScrollTo().assertIsDisplayed()
    }

    @Test fun dismissOnceThenOpenManually() {
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("release_notes", Context.MODE_PRIVATE)
        val previous = prefs.getString("seen", null)
        val launch = mutableStateOf(true)
        val manual = mutableStateOf(false)
        try {
            prefs.edit().putString("seen", NOTES_VERSION).apply()
            compose.setContent {
                MaterialTheme {
                    if (launch.value) WhatsNewOnLaunch()
                    if (manual.value) WhatsNewDialog { manual.value = false }
                }
            }
            val title = compose.onNodeWithText("What's New in $NOTES_VERSION")
            title.assertIsDisplayed()
            compose.onNodeWithText("Before you change phones").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Got it").performClick()
            title.assertDoesNotExist()
            compose.runOnIdle { launch.value = false }
            compose.runOnIdle { launch.value = true }
            title.assertDoesNotExist()
            compose.runOnIdle { manual.value = true }
            title.assertIsDisplayed()
            compose.onNodeWithText("Got it").performClick()
            title.assertDoesNotExist()
        } finally {
            prefs.edit().putString("seen", previous).apply()
        }
    }
}
