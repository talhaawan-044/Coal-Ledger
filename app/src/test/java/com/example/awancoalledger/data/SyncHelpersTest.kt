package com.example.awancoalledger.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncHelpersTest {

    @Test fun settingsTimestampGuardRejectsStaleRemoteUpdatesUnlessForced() {
        assertFalse(shouldApplyRemoteSettings(remoteLastUpdated = 100L, localLastUpdated = 200L, force = false))
        assertTrue(shouldApplyRemoteSettings(remoteLastUpdated = 200L, localLastUpdated = 200L, force = false))
        assertTrue(shouldApplyRemoteSettings(remoteLastUpdated = 300L, localLastUpdated = 200L, force = false))
        assertTrue(shouldApplyRemoteSettings(remoteLastUpdated = 100L, localLastUpdated = 200L, force = true))
        // Legacy docs without lastUpdated still apply when local has no timestamp or during migration.
        assertTrue(shouldApplyRemoteSettings(remoteLastUpdated = 0L, localLastUpdated = 200L, force = false))
        assertTrue(shouldApplyRemoteSettings(remoteLastUpdated = 100L, localLastUpdated = 0L, force = false))
    }

    @Test fun normalizePositiveTimestampFiltersZeroAndNegativeEpochs() {
        assertNull(normalizePositiveTimestamp(null))
        assertNull(normalizePositiveTimestamp(0L))
        assertNull(normalizePositiveTimestamp(-100L))
        assertEquals(1_700_000_000_000L, normalizePositiveTimestamp(1_700_000_000_000L))
    }

    @Test fun normalizeOutboundKmRejectsNonFiniteOrInvalidBounds() {
        assertNull(normalizeOutboundKm(Double.NaN, 100.0, true))
        assertNull(normalizeOutboundKm(Double.POSITIVE_INFINITY, 100.0, true))
        assertNull(normalizeOutboundKm(0.0, 100.0, true))
        assertNull(normalizeOutboundKm(100.0, 100.0, true))
        assertNull(normalizeOutboundKm(120.0, 100.0, true))
        assertNull(normalizeOutboundKm(50.0, 100.0, false))
        assertNull(normalizeOutboundKm(50.0, 100.0, null))
        assertEquals(50.0, normalizeOutboundKm(50.0, 100.0, true)!!, 0.0)
    }

    @Test fun validHexColorAndDockItemsFilterInvalidValues() {
        assertTrue(isValidHexColor("#007AFF"))
        assertTrue(isValidHexColor("#FF007AFF"))
        assertFalse(isValidHexColor("007AFF"))
        assertFalse(isValidHexColor("#XYZ"))
        assertFalse(isValidHexColor(""))

        assertNull(normalizeDockItems("parties,expenses"))
        assertEquals(
            listOf("parties", "notes"),
            normalizeDockItems(listOf("parties", "unknown", "parties", 42, "notes"))
        )
        assertEquals(emptyList<String>(), normalizeDockItems(emptyList<String>()))
    }
}
