package com.example.awancoalledger.ui.screens

import androidx.compose.runtime.mutableStateMapOf
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.viewmodel.features.measuredFuelSegments
import org.junit.Assert.*
import org.junit.Test

class TripReviewTest {
    private val from = PlacePoint("Depot", "", 33.70, 73.04)
    private val to = PlacePoint("New gate", "", 33.60, 73.04)
    private val stop = PlacePoint("Scale", "", 33.65, 73.04)
    private val line = listOf(GeoPoint(from.lat, from.lon), GeoPoint(stop.lat, stop.lon), GeoPoint(to.lat, to.lon))
    private val road = RouteEstimate(13.0, 22, "N-5", "GT Road (N-5)", false, geometry = line, hasTolls = false)
    private val saved = OfflineRoute(from, to, null, "TRUCK", false, false, road)
    private fun draft() = TripDraft(null).apply {
        enabled = true
        selectOrigin(this@TripReviewTest.from)
        selectDestination(this@TripReviewTest.to)
    }

    @Test fun viewportReleasesBitmapsAndFailuresAcrossLongPans() {
        val loaded = mutableStateMapOf<Int, Any>()
        val failed = mutableStateMapOf<Int, Boolean>()
        repeat(500) { index ->
            val visible = (index until index + 10).toSet()
            retainVisibleTiles(loaded, failed, visible)
            for (tile in visible) {
                if (tile % 4 == 0) failed[tile] = true else loaded[tile] = Any()
            }
            assertEquals(visible, loaded.keys + failed.keys)
        }
        retainVisibleTiles(loaded, failed, emptySet())
        assertTrue(loaded.isEmpty() && failed.isEmpty())
    }

    @Test fun unlinkFreezesEstimateUntilAnActualReadingIsEntered() {
        val d = draft()
        d.completeLookup(d.request!!, listOf(road), "TRUCK")
        val odo = TripOdometer("", null)
        odo.changeLink(true, "")
        val reading = odo.display(true, 10000.0, d.parsedKm())
        assertEquals("10013", reading)
        odo.changeLink(false, reading)
        d.toggleRoundTrip(true)
        assertEquals("10013", odo.display(true, 10000.0, d.parsedKm()))
        val trip = d.forSave(8.0, 250.0, odo)!!
        assertEquals(true, trip.tripOdometerEstimated)
        assertEquals(false, trip.tripOdometerLinked)
        val prev = FuelEntry(1, 1, 10000.0, 1.0, 250.0)
        val fill = prev.copy(id = 2, mileage = 10013.0, trip = trip)
        assertTrue(measuredFuelSegments(listOf(prev, fill)).isEmpty())
        assertEquals(10000.0, tripOdometerBase(fill, listOf(prev), 0.0), 0.0)
        val reopened = TripOdometer("10013", trip)
        assertFalse(reopened.linked)
        assertEquals("10013", reopened.display(true, 10000.0, 26.0))
        assertEquals("", reopened.display(false, 10000.0, 26.0))
        reopened.enterReading("10026")
        val measured = d.forSave(8.0, 250.0, reopened)!!
        assertEquals(false, measured.tripOdometerEstimated)
        assertEquals(1, measuredFuelSegments(listOf(prev, fill.copy(mileage = 10026.0, trip = measured))).size)
    }

    @Test fun previousSchemaRestoresLinkedEstimatesAndMeasuredReadings() {
        val old = FuelTrip("A", "B", 13.0, tripOdometerEstimated = true)
        assertTrue(TripOdometer("10013", old).linked)
        assertFalse(TripOdometer("10013", old.copy(tripOdometerEstimated = null)).estimated)
    }

    @Test fun routeComparisonDistinguishesDetoursBetweenSharedAnchors() {
        fun detour(lon: Double) = listOf(line[0], GeoPoint(33.675, lon), line[1], GeoPoint(33.625, lon), line[2])
        val a = road.copy(geometry = detour(73.02))
        val b = road.copy(geometry = detour(73.06))
        assertEquals(2, chooseRoutes(listOf(a, b), false).size)
        val library = TripLibrary().withRoute(saved.copy(route = a)).withRoute(saved.copy(route = b))
        assertEquals(2, library.routes.size)
    }

    @Test fun sameGeometryWithDifferentTimeOrTollIsRetained() {
        val faster = road.copy(oneWayKm = 13.1, durationMinutes = 14)
        val toll = road.copy(hasTolls = true)
        assertEquals(3, chooseRoutes(listOf(road, faster, toll), false).size)
        val denser = road.copy(geometry = listOf(line.first(), GeoPoint(33.699, 73.04), line.last()))
        assertEquals(1, chooseRoutes(listOf(road, denser), false).size)
    }

    @Test fun nearbyOfflineRouteNeedsConfirmationAndKeepsSelectedPins() {
        val d = draft()
        d.selectVia(stop)
        d.toggleRoundTrip(true)
        val old = saved.copy(start = from.copy(title = "Old depot"),
            end = to.copy(title = "Old gate", lat = to.lat + 0.0004),
            via = stop.copy(title = "Old scale", lon = stop.lon + 0.0001))
        d.completeLookup(d.request!!, emptyList(), "TRUCK", TripLibrary(routes = listOf(old)))
        assertNull(d.value())
        assertEquals(old, d.nearbyRoute)
        d.confirmNearbyRoute()
        assertEquals(from, d.origin)
        assertEquals(to, d.destination)
        assertEquals(stop, d.viaPoint)
        assertEquals("New gate", d.value()!!.tripTo)
        assertEquals("Scale · GT Road (N-5)", d.value()!!.tripVia)
        assertEquals(26.0, d.value()!!.tripKm, 0.0)
        assertNull(d.nearbyRoute)
    }

    @Test fun exactOfflinePinsBeatNearbyOnesAndKeepRenamedPlace() {
        val d = draft()
        val old = saved.copy(end = to.copy(title = "Old label"))
        val near = saved.copy(end = to.copy(lat = to.lat + 0.0004))
        d.completeLookup(d.request!!, emptyList(), "TRUCK", TripLibrary(routes = listOf(near, old)))
        assertNull(d.nearbyRoute)
        assertEquals("New gate", d.value()!!.tripTo)
        assertEquals(13.0, d.value()!!.tripKm, 0.0)
    }

    @Test fun obsoleteNearbyOfferCannotOverrideManualKm() {
        val d = draft()
        val near = saved.copy(end = to.copy(lat = to.lat + 0.0004))
        d.completeLookup(d.request!!, emptyList(), "TRUCK", TripLibrary(routes = listOf(near)))
        d.updateManualDistance("42")
        d.confirmNearbyRoute()
        assertEquals(42.0, d.value()!!.tripKm, 0.0)
        assertNull(d.nearbyRoute)
    }

    @Test fun absentOrIncompleteRoadDataRemainsUnknown() {
        val missing = parseValhalla("""{"trip":{"summary":{"length":13}}}""").single()
        val incomplete = parseOsrm("""{"routes":[{"distance":13000,"legs":[{"steps":[
            {"ref":"N-5","distance":6000},{"distance":7000}]}]}]}""").single()
        val d = draft()
        d.completeLookup(d.request!!, listOf(missing), "TRUCK")
        assertNull(d.value()!!.tripMotorway)
        assertNull(incomplete.isMotorway)
        assertNull(roughRoadEstimate(from, to, null, false).isMotorway)
    }

    @Test fun roadEvidenceDistinguishesNegativeFromPositiveAndUnknown() {
        val named = parseOsrm("""{"routes":[{"distance":13000,"legs":[{"steps":[
            {"ref":"N-5","distance":13000}]}]}]}""").single()
        val motorway = parseValhalla("""{"trip":{"summary":{"length":13},"legs":[
            {"maneuvers":[{"length":0.2,"street_names":["M-2"]}]}]}}""").single()
        val unknown = named.copy(isMotorway = null, oneWayKm = 10.0)
        assertEquals(false, named.isMotorway)
        assertEquals(true, motorway.isMotorway)
        assertEquals(listOf(named, unknown), chooseRoutes(listOf(unknown, motorway, named), true))
    }
}
