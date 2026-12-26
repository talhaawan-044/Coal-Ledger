package com.example.awancoalledger.ui.screens

import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.viewmodel.features.measuredFuelSegments
import org.junit.Assert.*
import org.junit.Test

class TripPlannerTest {
    private val start = PlacePoint("Islamabad", "", 33.69, 73.04)
    private val end = PlacePoint("Lahore", "", 31.52, 74.35)
    private val stop = PlacePoint("Depot", "", 32.5, 73.5)
    private val road = RouteEstimate(375.0, 275, "M-2", "M-2 Motorway", true)
    private fun draft() = TripDraft(null).apply {
        enabled = true
        selectOrigin(start)
        selectDestination(end)
    }

    @Test fun changedDestinationRemovesEveryDerivedValue() {
        val d = draft()
        d.completeLookup(d.request!!, listOf(road), "TRUCK")
        assertEquals(375.0, d.parsedKm()!!, 0.0)
        d.updateToText("Karachi")
        assertNull(d.value())
        assertNull(d.parsedKm())
        d.toggleRoundTrip(true)
        assertNull(d.parsedKm())
        assertTrue(d.availableRoutes.isEmpty())
    }

    @Test fun manualEditWinsAgainstLateResultsAndClearsOldRoadLabel() {
        val d = draft()
        val first = d.request!!
        d.updateManualDistance("58.75")
        d.completeLookup(first, listOf(road), "TRUCK")
        assertEquals("58.75", d.distance)
        d.selectVia(stop)
        assertNull(d.request)
        d.recalculate()
        val second = d.request!!
        assertTrue(second.refresh)
        assertNull(d.value())
        d.completeLookup(second, listOf(road), "TRUCK")
        d.updateManualDistance("60")
        assertEquals("Depot", d.value()!!.tripVia)
        assertEquals("MANUAL", d.value()!!.tripSource)
        assertNull(d.value()!!.tripMotorway)
    }

    @Test fun staleSamePointResponseCannotReplaceNewRequest() {
        val d = draft()
        val first = d.request!!
        d.recalculate()
        d.completeLookup(first, listOf(road), "TRUCK")
        assertNull(d.value())
        assertNotNull(d.request)
        d.completeLookup(d.request!!, emptyList(), "TRUCK")
        assertTrue(d.routeFailed)
        assertNull(d.parsedKm())
    }

    @Test fun unresolvedStopCannotBeSilentlySkipped() {
        val d = draft()
        d.updateViaText("Depot")
        assertFalse(d.canRoute)
        d.recalculate()
        assertNull(d.request)
        d.selectVia(stop)
        assertEquals(stop, d.request!!.via)
        d.clearVia()
        assertNull(d.request!!.via)
    }

    @Test fun swapAndAvoidRecalculateWithCurrentInputs() {
        val d = draft()
        d.completeLookup(d.request!!, listOf(road), "TRUCK")
        d.swapPlaces()
        assertEquals(end, d.request!!.start)
        assertEquals(start, d.request!!.end)
        assertNull(d.parsedKm())
        d.toggleAvoidMotorways(true)
        assertTrue(d.request!!.avoidMotorways)
    }

    @Test fun roundTripScalesOnceAndPreservesRoadMetadata() {
        val d = draft()
        d.selectVia(stop)
        d.toggleRoundTrip(true)
        d.completeLookup(d.request!!, listOf(road), "TRUCK")
        val trip = d.value()!!
        assertEquals(750.0, trip.tripKm, 0.0)
        assertEquals("Depot · M-2 Motorway", trip.tripVia)
        assertTrue(isMotorwayTrip(trip))
        val saved = TripDraft(trip)
        assertEquals("Depot", saved.viaText)
        saved.toggleRoundTrip(false)
        assertEquals("375", saved.distance)
        saved.toggleRoundTrip(true)
        assertEquals(trip, saved.value())
        saved.updateFromText("Karachi")
        assertNull(saved.value())
    }

    @Test fun pastTripsAndRoughEstimatesAreInvalidatedOnEdit() {
        val d = draft()
        d.applyRecent(FuelTrip("A","B",45.0))
        assertEquals("45", d.distance)
        d.updateViaText("X")
        assertNull(d.parsedKm())
        val rough = roughRoadEstimate(start, end, stop, true)
        d.applyRoughEstimate(rough)
        assertEquals("APPROXIMATE", d.value()!!.tripSource)
        d.updateToText("New place")
        assertNull(d.value())
    }

    @Test fun roughAndManualStopsAreNotClassifiedBySubstring() {
        assertFalse(isMotorwayTrip(FuelTrip("A","B",1.0,"Rough non-motorway estimate")))
        assertEquals("" to "Rough non-motorway estimate", splitSavedVia("Rough non-motorway estimate"))
        assertFalse(isMotorwayTrip(FuelTrip("A","B",1.0,"M-2 Service Area", tripSource = "MANUAL")))
        assertTrue(isMotorwayTrip(FuelTrip("A","B",1.0,"Depot · M-2 Motorway")))
    }

    @Test fun googleMapsIncludesStopBothWaysAndAvoidance() {
        val d = draft()
        d.selectVia(stop)
        d.toggleRoundTrip(true)
        d.toggleAvoidMotorways(true)
        val url = d.mapsUrl("BIKE")
        assertTrue(url.contains("destination=33.69%2C73.04"))
        assertTrue(url.contains("waypoints=32.5%2C73.5%7C31.52%2C74.35%7C32.5%2C73.5"))
        assertTrue(url.contains("travelmode=two-wheeler&avoid=highways"))
    }

    @Test fun costUsesSeparateOutboundAndReturnRates() {
        val model = TripFuelModel(3.0, 260.0, 5.0)
        val trip = model.estimate(600.0, true)!!
        assertEquals(100.0, trip.outbound, 0.0)
        assertEquals(60.0, trip.returning, 0.0)
        assertEquals(41600.0, trip.cost!!, 0.0)
        assertEquals(26000.0, model.estimate(300.0, false)!!.cost!!, 0.0)
        assertNull(model.copy(price = null).estimate(300.0, false)!!.cost)
        assertNull(model.copy(returnKmL = 0.0).estimate(300.0, true))
        assertNull(model.estimate(Double.NaN, false))
    }

    @Test fun shortMotorwaySectionsAndSecondaryNamesAreDetected() {
        val osrm = parseOsrm("""{"routes":[{"distance":10000,"duration":900,"legs":[{"steps":[
            {"ref":"N 5","distance":9800},{"ref":"N-5;M-2","distance":200}]}]}]}""").single()
        assertEquals(true, osrm.isMotorway)
        assertEquals("GT Road (N-5)", osrm.viaLabel)
        assertEquals(10.0, osrm.oneWayKm, 0.0)
        assertEquals(15, osrm.durationMinutes)
        val valhalla = parseValhalla("""{"trip":{"summary":{"length":1.3,"time":120},"legs":[
            {"maneuvers":[{"street_names":["Local name","M2"],"length":1.3}]}]},
            "alternates":[{"trip":{"summary":{"length":2.5,"time":180}}}]}""")
        assertEquals("M-2 Motorway", valhalla.first().viaLabel)
        assertEquals(true, valhalla.first().isMotorway)
        assertEquals(2.5, chooseRoutes(valhalla, true).single().oneWayKm, 0.0)
        assertTrue(chooseRoutes(listOf(osrm), true).isEmpty())
    }

    @Test fun vehicleProfilesAreIsolated() {
        assertEquals("motorcycle", routingProfile("BIKE"))
        assertEquals("truck", routingProfile("TRUCK"))
        assertFalse(allowCarRoutes(routingProfile("BIKE"), false))
        assertFalse(allowCarRoutes(routingProfile("TRUCK"), false))
        assertFalse(allowCarRoutes(routingProfile("CAR"), true))
        assertTrue(allowCarRoutes(routingProfile("CAR"), false))
    }

    @Test fun distinctCloseRoutesAreRetained() {
        val local = road.copy(viaCode = "M-3", viaLabel = "M-3 Motorway")
        val other = road.copy(oneWayKm = 374.0)
        assertEquals(listOf(other, road, local), chooseRoutes(listOf(road, local, road, other), false))
    }

    @Test fun coordinatesAndPartialShapesAreValidated() {
        assertEquals(start.lat, coordinatePlace("33.69, 73.04")!!.lat, 0.0)
        assertNull(coordinatePlace("NaN, 73.0"))
        assertNull(coordinatePlace("900, 123"))
        assertEquals(listOf(GeoPoint(0.0, 0.0), GeoPoint(0.000001, -0.000001)), decodeShape("??A@"))
        assertTrue(decodeShape("??A").isEmpty())
    }

    @Test fun calculatedReadingDoesNotFeedBackIntoEfficiency() {
        val startFill = FuelEntry(id = 1, mileage = 1000.0, liters = 20.0, amount = 1000.0)
        val estimate = startFill.copy(id = 2, mileage = 1100.0, liters = 15.0,
            trip = FuelTrip("A", "B", 100.0, tripOdometerEstimated = true))
        val partial = startFill.copy(id = 3, mileage = 1200.0, liters = 5.0, isFullTank = false)
        val finish = startFill.copy(id = 4, mileage = 1400.0)
        assertTrue(measuredFuelSegments(listOf(startFill, estimate)).isEmpty())
        val segment = measuredFuelSegments(listOf(startFill, estimate, partial, finish)).single()
        assertEquals(400.0, segment.distance, 0.0)
        assertEquals(40.0, segment.liters, 0.0)
    }

    @Test fun openingLinkedEntryPreservesOdometerAndManualPrecision() {
        val trip = FuelTrip("A", "B", 100.5, tripSource = "MANUAL", tripOdometerEstimated = true)
        val entry = FuelEntry(id = 2, mileage = 1102.0, liters = 8.0, amount = 2000.0, trip = trip)
        val base = tripOdometerBase(entry, emptyList(), 2000.0)
        assertEquals("1102", formatRoundedNumber(base + trip.tripKm, 0))
        val draft = TripDraft(trip.copy(tripKm = 175.256))
        draft.toggleRoundTrip(true)
        draft.toggleRoundTrip(false)
        assertEquals("175.256", draft.distance)
        draft.updateToText("Depot")
        assertEquals("175.256", draft.distance)
    }

    @Test fun existingTripHasNoInferredOdometerLinkOrInventedSource() {
        val trip = FuelTrip("A", "B", 100.0, "N-5")
        val entry = FuelEntry(id = 2, mileage = 1100.0, liters = 8.0, amount = 2000.0, trip = trip)
        val other = entry.copy(id = 1, vehicleId = 99, mileage = 1050.0)
        assertEquals(0.0, tripOdometerBase(entry, listOf(other), 2300.0), 0.0)
        assertNull(TripDraft(trip).value()!!.tripSource)
    }

    @Test fun localMotorwayNamedRoadsAreNotFlaggedAsMotorway() {
        assertFalse(isMotorwayRoadName("Motorway Link Road"))
        assertFalse(isMotorwayRoadName("Motorway Chowk"))
        assertFalse(isMotorwayRoadName("Motorway Service Area"))
        assertTrue(isMotorwayRoadName("Lahore-Islamabad Motorway"))
        assertTrue(isMotorwayRoadName("Motorway"))
    }

    @Test fun verifiedNonMotorwayRoutePersistsExplicitFalse() {
        val nonMotorway = RouteEstimate(420.0, 390, "N-5", "GT Road (N-5)", isMotorway = false)
        val d = draft()
        d.completeLookup(d.request!!, listOf(nonMotorway), "TRUCK")
        assertEquals(false, d.value()!!.tripMotorway)
        d.applyRoughEstimate(roughRoadEstimate(start, end, null, true))
        assertNull(d.value()!!.tripMotorway)
    }

    @Test fun crossProviderSameHighwayRoutesCollapse() {
        val pathA = listOf(GeoPoint(33.69, 73.04), GeoPoint(32.5, 73.5), GeoPoint(31.52, 74.35))
        val pathB = listOf(GeoPoint(33.691, 73.041), GeoPoint(32.502, 73.501), GeoPoint(31.521, 74.349))
        val osrm = RouteEstimate(375.0, 275, "M-2", "M-2 Motorway", true, geometry = pathA)
        val valhalla = RouteEstimate(375.1, 282, "M-2", "M-2 Motorway", true, geometry = pathB)
        assertEquals(1, chooseRoutes(listOf(osrm, valhalla), false).size)
    }

    @Test fun saveBlockReasonExplainsWhySaveIsBlocked() {
        val d = draft()
        assertTrue(d.saveBlockReason(0.0, null)!!.contains("still running"))
        d.completeLookup(d.request!!, listOf(road), "TRUCK")
        assertNull(d.saveBlockReason(0.0, null))
        d.transport.enabled = true
        assertTrue(d.saveBlockReason(0.0, null)!!.contains("fuel amount"))
    }

    @Test fun avoidMotorwaysSetsValhallaTollAndStrictPenaltyOptions() {
        assertNull(valhallaCostingOptions("truck", avoid = false))
        val normal = valhallaCostingOptions("truck", avoid = true, strictAvoid = false)!!["truck"] as Map<*, *>
        assertEquals(0.0, normal["use_highways"])
        assertEquals(0.0, normal["use_tolls"])
        assertFalse(normal.containsKey("toll_booth_penalty"))
        val strict = valhallaCostingOptions("truck", avoid = true, strictAvoid = true)!!["truck"] as Map<*, *>
        assertEquals(7200, strict["toll_booth_penalty"])
    }
}
