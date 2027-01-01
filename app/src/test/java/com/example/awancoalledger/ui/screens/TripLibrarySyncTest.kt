package com.example.awancoalledger.ui.screens

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripLibrarySyncTest {
    private fun sampleEndpoints(points: List<GeoPoint>) = encodeShape(listOf(points.first(), points.last()))
    private val deleteSentinel = object {}
    private val start = PlacePoint("Islamabad", "Federal Capital", 33.6844, 73.0479)
    private val end = PlacePoint("Lahore", "Punjab", 31.5204, 74.3587)
    private val via = PlacePoint("Kallar Kahar", "Chakwal", 32.7793, 72.7073)
    private val sampleGeometry = listOf(
        GeoPoint(33.6844, 73.0479),
        GeoPoint(32.7793, 72.7073),
        GeoPoint(31.5204, 74.3587)
    )
    private val sampleRoute = OfflineRoute(
        start = start,
        end = end,
        via = via,
        vehicleType = "TRUCK",
        avoid = false,
        roundTrip = true,
        route = RouteEstimate(
            oneWayKm = 375.4,
            durationMinutes = 260,
            viaCode = "M-2",
            viaLabel = "via M-2",
            isMotorway = true,
            isApproximate = false,
            geometry = sampleGeometry,
            hasTolls = true
        ),
        savedAt = 1_700_000_000_000L
    )

    @Test
    fun encodeAndDecodeShapeRoundTripsWithinMicrodegreePrecision() {
        val encoded = encodeShape(sampleGeometry)
        assertTrue(encoded.isNotEmpty())
        val decoded = decodeShape(encoded)
        assertEquals(sampleGeometry.size, decoded.size)
        sampleGeometry.zip(decoded).forEach { (expected, actual) ->
            assertEquals(expected.lat, actual.lat, 1e-6)
            assertEquals(expected.lon, actual.lon, 1e-6)
        }
        assertEquals("", encodeShape(emptyList()))
        assertEquals(listOf(GeoPoint(0.0, 0.0), GeoPoint(0.000001, -0.000001)), decodeShape(encodeShape(listOf(GeoPoint(0.0, 0.0), GeoPoint(0.000001, -0.000001)))))
    }

    @Test
    fun encodeShapeSkipsInvalidCoordinates() {
        val encoded = encodeShape(listOf(GeoPoint(Double.NaN, 73.0), GeoPoint(95.0, 73.0), GeoPoint(33.5, 73.1)))
        val decoded = decodeShape(encoded)
        assertEquals(1, decoded.size)
        assertEquals(33.5, decoded.first().lat, 1e-6)
        assertEquals(73.1, decoded.first().lon, 1e-6)
    }

    @Test
    fun deterministicSyncIdsMatchAcrossEquivalentItems() {
        val a = savedPlaceSyncId(start)
        val b = savedPlaceSyncId(start.copy(title = "  islamabad  ", subtitle = "Different subtitle"))
        val c = savedPlaceSyncId(end)
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertTrue(a.startsWith("p_"))

        val r1 = savedRouteSyncId(sampleRoute)
        val r2 = savedRouteSyncId(sampleRoute.copy(savedAt = 123L, route = sampleRoute.route.copy(geometry = emptyList())))
        val r3 = savedRouteSyncId(sampleRoute.copy(roundTrip = false))
        assertEquals(r1, r2)
        assertNotEquals(r1, r3)
        assertTrue(r1.startsWith("r_"))
    }

    @Test
    fun diffRecordsAddsUpdatesAndTombstonesOnLegacyJson() {
        val legacyJson = Gson().toJson(mapOf("places" to listOf(start), "routes" to listOf(sampleRoute)))
        val legacy = Gson().fromJson(legacyJson, TripLibrary::class.java)
        assertNull(legacy.placeUpdated)
        assertNull(legacy.deletedPlaces)

        val addedDiff = recordTripLibraryDiff(legacy, legacy.withPlace(end), now = 1000L)
        val endId = savedPlaceSyncId(end)
        assertEquals(setOf(endId), addedDiff.changedPlaceIds)
        assertTrue(addedDiff.changedRouteIds.isEmpty())
        assertEquals(1000L, addedDiff.updated.placeUpdated?.get(endId))

        val removedDiff = recordTripLibraryDiff(addedDiff.updated, addedDiff.updated.withoutPlace(end), now = 2000L)
        assertEquals(setOf(endId), removedDiff.changedPlaceIds)
        assertNull(removedDiff.updated.placeUpdated?.get(endId))
        assertEquals(2000L, removedDiff.updated.deletedPlaces?.get(endId))

        val tombstone = placeToFirestoreMap(removedDiff.updated, endId)
        assertNotNull(tombstone)
        assertEquals(true, tombstone!!["isDeleted"])
        assertEquals(2000L, tombstone["lastUpdated"])
    }

    @Test
    fun placeFirestoreRoundTripAndConflictResolution() {
        val diff = recordTripLibraryDiff(TripLibrary(), TripLibrary().withPlace(start), now = 5000L)
        val id = savedPlaceSyncId(start)
        val payload = placeToFirestoreMap(diff.updated, id)!!
        assertEquals(false, payload["isDeleted"])

        val pulled = applyRemotePlaceToLibrary(TripLibrary(), id, payload, lastUpdated = 5000L)!!
        assertEquals(listOf(start), pulled.places)

        // Older remote update is ignored
        val stale = applyRemotePlaceToLibrary(pulled, id, payload.plus("subtitle" to "Old"), lastUpdated = 4000L)
        assertNull(stale)

        // Newer remote tombstone removes the place
        val tombstone = mapOf("syncId" to id, "isDeleted" to true, "lastUpdated" to 6000L)
        val deleted = applyRemotePlaceToLibrary(pulled, id, tombstone, lastUpdated = 6000L)!!
        assertTrue(deleted.places.isEmpty())
        assertEquals(6000L, deleted.deletedPlaces?.get(id))

        // Re-adding with an even newer timestamp revives it
        val revived = applyRemotePlaceToLibrary(deleted, id, payload.plus("lastUpdated" to 7000L), lastUpdated = 7000L)!!
        assertEquals(listOf(start), revived.places)
        assertNull(revived.deletedPlaces?.get(id))
    }

    @Test
    fun routeFirestoreRoundTripPreservesGeometryAndHandlesMissingOptionals() {
        val diff = recordTripLibraryDiff(TripLibrary(), TripLibrary().withRoute(sampleRoute), now = 10_000L)
        val id = savedRouteSyncId(sampleRoute)
        val payload = routeToFirestoreMap(diff.updated, id, deleteSentinel)!!
        assertFalse(payload["shape"] is String && (payload["shape"] as String).isEmpty())

        val restored = applyRemoteRouteToLibrary(TripLibrary(), id, payload, lastUpdated = 10_000L)!!
        assertEquals(1, restored.routes.size)
        val r = restored.routes.first()
        assertEquals(start, r.start)
        assertEquals(end, r.end)
        assertEquals(via, r.via)
        assertEquals(sampleRoute.route.oneWayKm, r.route.oneWayKm, 1e-6)
        assertEquals(sampleRoute.route.durationMinutes, r.route.durationMinutes)
        assertEquals(sampleRoute.route.hasTolls, r.route.hasTolls)
        assertEquals(sampleRoute.route.geometry.size, r.route.geometry.size)

        // Oversized routes retain endpoints and distance on another device.
        val hugeRoute = sampleRoute.copy(
            route = sampleRoute.route.copy(
                geometry = List(40_000) { i ->
                    if (i % 2 == 0) GeoPoint(24.0 + (i % 100) * 0.1, 67.0 + (i % 100) * 0.1)
                    else GeoPoint(36.0 - (i % 100) * 0.1, 75.0 - (i % 100) * 0.1)
                }
            )
        )
        assertTrue(encodeShape(hugeRoute.route.geometry).length > MAX_FIRESTORE_SHAPE_LENGTH)
        val hugeId = savedRouteSyncId(hugeRoute)
        val hugeDiff = recordTripLibraryDiff(TripLibrary(), TripLibrary().withRoute(hugeRoute), now = 11_000L)
        val hugePayload = routeToFirestoreMap(hugeDiff.updated, hugeId, deleteSentinel)!!
        val shape = hugePayload["shape"] as String
        assertTrue(shape.length in 1..MAX_FIRESTORE_SHAPE_LENGTH)
        val remote = applyRemoteRouteToLibrary(TripLibrary(), hugeId, hugePayload, 11_000L)!!
        val synced = remote.routes.single().route
        assertEquals(hugeRoute.route.oneWayKm, synced.oneWayKm, 0.0)
        assertTrue(synced.geometry.size in 2 until hugeRoute.route.geometry.size)
        assertEquals(sampleEndpoints(hugeRoute.route.geometry), sampleEndpoints(synced.geometry))
        assertEquals(40_000, hugeDiff.updated.routes.single().route.geometry.size)
        assertNull(applyRemoteRouteToLibrary(hugeDiff.updated, hugeId, hugePayload, 11_000L))
        val removed = applyRemoteRouteToLibrary(remote, hugeId, mapOf("isDeleted" to true), 12_000L)!!
        assertTrue(removed.routes.isEmpty())
        assertNull(applyRemoteRouteToLibrary(removed, hugeId, hugePayload, 11_000L))

        // Legacy/partial remote doc without via, shape, duration, motorway, tolls still loads cleanly
        val minimal = mapOf<String, Any>(
            "syncId" to "r_minimal",
            "isDeleted" to false,
            "startTitle" to start.title,
            "startLat" to start.lat,
            "startLon" to start.lon,
            "endTitle" to end.title,
            "endLat" to end.lat,
            "endLon" to end.lon,
            "vehicleType" to "CAR",
            "oneWayKm" to 300.0
        )
        val minimalLib = applyRemoteRouteToLibrary(TripLibrary(), "r_minimal", minimal, lastUpdated = 1_000L)!!
        assertEquals(1, minimalLib.routes.size)
        assertNull(minimalLib.routes.first().via)
        assertTrue(minimalLib.routes.first().route.geometry.isEmpty())
    }
}
