package com.example.awancoalledger.ui.screens

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RouteImportDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun exactVillageAndNearbyLabelRetainSharedCoordinates() = runBlocking {
        val stops = listOf(ImportStop("32.66872,72.51577"), ImportStop("33.6844,73.0479"))
        val suggestions = suggestStops(context, stops, emptyList())
        assertEquals("Munarah", suggestions[0].first().title)
        assertEquals("Islamabad", suggestions[1].first().title)
        assertTrue(suggestions[1].any { it.title == "Peshawar Morr" && it.subtitle.startsWith("Nearby") })
        assertTrue(suggestions[1].all { it.at(stops[1].point()!!) })
        val yard = stops[0].point()!!.copy(title = "My coal yard")
        assertEquals(yard.title, suggestStops(context, stops, listOf(yard))[0].first().title)
    }

    @Test fun draftSurvivesReopeningAndRejectsDifferentOwner() = runBlocking {
        val owner = importOwner()
        val store = RouteImportStore(context, owner)
        val draft = ImportDraft(stops = listOf(ImportStop("32,72"), ImportStop("33,73")), avoid = true)
        val second = ImportDraft(link = "https://maps.app.goo.gl/example")
        try {
            store.put(draft)
            store.put(second)
            val restored = RouteImportStore(context, owner).access()
            assertTrue(restored.containsAll(listOf(draft, second)))
            assertTrue(runCatching { RouteImportStore(context, "$owner-other").access() }.isFailure)
        } finally {
            store.remove(draft.id)
            store.remove(second.id)
        }
    }
}
