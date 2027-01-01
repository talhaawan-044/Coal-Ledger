package com.example.awancoalledger.ui.screens

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePlacesDeviceTest {
    @Test fun packagedDatabaseCanFindLahoreOffline() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val results = PakistanPlacesDb.search(context, "Lahore")
        assertTrue(results.any { it.title.contains("Lahore", ignoreCase = true) })
    }
}
