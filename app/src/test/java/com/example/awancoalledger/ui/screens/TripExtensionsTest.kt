package com.example.awancoalledger.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.example.awancoalledger.data.*
import com.example.awancoalledger.utils.VehicleExportUtils
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class TripExtensionsTest {
    private val start = PlacePoint("Islamabad", "", 33.69, 73.04)
    private val end = PlacePoint("Lahore", "", 31.52, 74.35)
    private val line = listOf(GeoPoint(33.69, 73.04), GeoPoint(31.52, 74.35))
    private val route = OfflineRoute(start, end, null, "TRUCK", false, true,
        RouteEstimate(300.0, 240, "M-2", "M-2 Motorway", true, geometry = line, hasTolls = true))
    private val trip = FuelTrip("Islamabad", "Lahore", 300.0, "M-2 Motorway")
    private fun fill(id: Int, km: Double, liters: Double, t: FuelTrip?) =
        FuelEntry(id, 1, km, liters, 260 * liters, trip = t, date = id.toLong())

    @Test fun transportCalculationsAndReloadPreserveOriginalFuelPrice() {
        val d = TripDraft(null)
        d.useOffline(route, "TRUCK")
        d.fuelInputs.apply { outward = "3"; returning = "5"; tonnes = "25" }
        d.transport.apply {
            enabled = true
            tolls = "4000"
            driver = "2500"
            handling = "3000"
            other = "1000"
            revenue = "60000"
        }
        val saved = d.forSave(0.0, 260.0, TripOdometer("", null))!!
        val costs = saved.tripCosts!!
        assertEquals(41600.0, costs.fuel, 0.0)
        assertEquals(52100.0, costs.total, 0.0)
        assertEquals(2084.0, costs.costPerTonne!!, 0.0)
        assertEquals(7900.0, costs.profit!!, 0.0)
        assertEquals(100 * 7900.0 / 60000, costs.margin!!, 0.0001)
        val edit = TripDraft(saved)
        assertEquals(costs, edit.forSave(6.0, 290.0, TripOdometer("", null))!!.tripCosts)
        edit.transport.keepPrice = false
        assertEquals(46400.0, edit.forSave(6.0, 290.0, TripOdometer("", null))!!.tripCosts!!.fuel, 0.0)
    }

    @Test fun missingPriceNeverSilentlyBecomesFreeFuel() {
        val d = TripDraft(trip)
        d.transport.enabled = true
        assertNull(d.forSave(0.0, null, TripOdometer("", null)))
        d.transport.actualFuel = "19000"
        val cost = d.forSave(0.0, null, TripOdometer("", null))!!.tripCosts!!
        assertFalse(cost.estimatedFuel)
        assertNull(cost.profit)
        d.transport.revenue = "0"
        val loss = d.forSave(0.0, null, TripOdometer("", null))!!.tripCosts!!
        assertEquals(-19000.0, loss.profit!!, 0.0)
        assertNull(loss.margin)
        d.transport.tolls = "."
        assertNull(d.forSave(0.0, null, TripOdometer("", null)))
        d.transport.enabled = false
        assertNull(d.forSave(0.0, null, TripOdometer("", null))!!.tripCosts)
    }

    @Test fun profitSummaryDistinguishesUnpricedAndZeroRevenue() {
        val result = summarizeCosts(listOf(TripCosts(100.0, true, revenue = 150.0),
            TripCosts(20.0, false, revenue = 0.0), TripCosts(600.0, false)))
        assertEquals(2, result.pricedTrips)
        assertEquals(720.0, result.cost, 0.0)
        assertEquals(30.0, result.profit!!, 0.0)
        assertEquals(1, result.estimated)
        assertNull(summarizeCosts(listOf(TripCosts(20.0, false))).profit)
    }

    @Test fun routeHistoryOnlyUsesComparableMeasuredFills() {
        val entries = listOf(fill(1, 1000.0, 25.0, null),
            fill(2, 1300.0, 100.0, trip.copy(tripCosts = TripCosts(100.0, true, tolls = 1200.0))),
            fill(3, 1600.0, 70.0, trip.copy(tripOdometerEstimated = true)),
            fill(4, 1900.0, 100.0, trip.copy(tripCosts = TripCosts(100.0, true, tolls = 1800.0))),
            fill(5, 2700.0, 90.0, trip), fill(6, 3000.0, 90.0, trip.copy(isRoundTrip = true)))
        val history = routeHistory(entries, trip, null)!!
        assertEquals(4, history.count)
        assertEquals(1, history.measured)
        assertEquals(3.0, history.kmL!!, 0.0)
        assertEquals(1500.0, history.typicalToll!!, 0.0)
        assertNull(routeHistory(entries, trip, 2))
        assertNull(routeHistory(entries, trip.copy(tripVia = "N-5"), null))
    }

    @Test fun offlineLibraryRestoresShapeAndFavoritesWithoutIssuingRequests() {
        val library = TripLibrary().withRoute(route).withRoute(route.copy(savedAt = 1L))
            .withPlace(start).withPlace(start.copy(title = "Coal yard"))
        val restored = Gson().fromJson(Gson().toJson(library), TripLibrary::class.java)
        assertEquals(1, restored.places.size)
        assertEquals("Coal yard", restored.matches("YARD").single().title)
        val saved = restored.routes.single()
        val draft = TripDraft(null)
        draft.useOffline(saved, "BIKE")
        assertNull(draft.value())
        draft.useOffline(saved, "TRUCK")
        assertNull(draft.request)
        assertEquals(600.0, draft.value()!!.tripKm, 0.0)
        assertEquals(line, draft.availableRoutes.single().geometry)
        assertFalse(saved.matches(RouteRequest(start, end, null, true, false), "TRUCK"))
        assertFalse(saved.matches(RouteRequest(start, end, null, false, false), "CAR"))
        draft.updateToText("Karachi")
        assertNull(draft.value())
    }

    @Test fun unknownTollsDoNotReduceTheHistoricalMedian() {
        val saved = TripDraft(trip).apply {
            transport.enabled = true
            transport.actualFuel = "3400"
        }.forSave(0.0, null, TripOdometer("", null))!!
        assertNull(saved.tripCosts!!.tolls)
        val recorded = saved.copy(tripCosts = saved.tripCosts!!.copy(tolls = 470.0))
        val history = routeHistory(listOf(fill(1, 200.0, 30.0, saved),
            fill(2, 500.0, 50.0, recorded)), trip, null)
        assertEquals(470.0, history!!.typicalToll!!, 0.0)
    }

    @Test fun cameraKeepsThePinchAnchorFixed() {
        val point = world(start.lat, start.lon)
        assertEquals(start.lat, point.geo().lat, 1e-9)
        assertEquals(start.lon, point.geo().lon, 1e-9)
        val camera = fitTrip(line.map { world(it.lat, it.lon) }, IntSize(1080, 1920), 512f)
        val new = camera.transform(Offset(100f, 150f), Offset.Zero, 2f, 512f)
        assertEquals(camera.center.x + 100 / camera.scale(512f), new.center.x + 100 / new.scale(512f), 1e-10)
        assertEquals(camera.center.y + 150 / camera.scale(512f), new.center.y + 150 / new.scale(512f), 1e-10)
        assertTrue(absScreenOffset(camera, point) < 540)
        assertEquals(18.0, camera.transform(Offset.Zero, Offset.Zero, 1e9f, 512f).zoom, 0.0)
    }

    private fun absScreenOffset(camera: MapCamera, p: WorldPoint) =
        kotlin.math.abs(p.x - camera.center.x) * camera.scale(512f)

    @Test fun detectsTollsWithoutGuessingAFee() {
        val r = parseValhalla("""{"trip":{"summary":{"length":377.187,"time":17213,"has_toll":true}}}""").single()
        assertEquals(true, r.hasTolls)
        val osrm = parseOsrm("""{"routes":[{"distance":1200,"legs":[{"steps":[{"distance":1200,
            "intersections":[{"classes":["toll"]}]}]}]}]}""").single()
        assertEquals(true, osrm.hasTolls)
        assertNull(parseValhalla("""{"trip":{"summary":{"length":10}}}""").single().hasTolls)
    }

    @Test fun costsSurviveStorageAndExportWithoutChangingReceipts() {
        val costs = TripCosts(5000.0, false, driver = 400.0, handling = 300.0, revenue = 6000.0)
        assertEquals(costs, Converters().decodeTripCosts(Converters().encodeTripCosts(costs)))
        assertNull(TripCosts.decode("not-json"))
        assertNull(TripCosts.decode("""{"fuel":-40}"""))
        val entry = fill(1, 1300.0, 100.0, trip.copy(tripCosts = costs))
        val row = VehicleExportUtils.buildRows(emptyMap(), listOf(entry), emptyList()) { it }.single()
        assertEquals(costs, row.costs)
        assertEquals(26000.0, row.amount, 0.0)
    }

    @Test fun offlineRouteMatchesRenamedAndSlightlyShiftedPlaces() {
        val renamedStart = start.copy(title = "Isb Depot", subtitle = "Islamabad Capital Territory", lat = start.lat + 0.0004, lon = start.lon - 0.0004)
        val renamedEnd = end.copy(title = "Lhr Yard", subtitle = "Punjab, Pakistan", lat = end.lat - 0.0003, lon = end.lon + 0.0002)
        assertTrue(route.matches(RouteRequest(renamedStart, renamedEnd, null, false, false), "TRUCK"))
        val farEnd = end.copy(lat = end.lat + 0.05)
        assertFalse(route.matches(RouteRequest(start, farEnd, null, false, false), "TRUCK"))
    }

    @Test fun routeHistoryFiltersByVehicleIdWhenProvided() {
        val v1 = fill(1, 1000.0, 50.0, trip.copy(tripCosts = TripCosts(1000.0, false, tolls = 1000.0)))
        val v2 = v1.copy(id = 2, vehicleId = 2, mileage = 1300.0, trip = trip.copy(tripCosts = TripCosts(1000.0, false, tolls = 5000.0)))
        val h1 = routeHistory(listOf(v1, v2), trip, null, vehicleId = 1)!!
        assertEquals(1, h1.count)
        assertEquals(1000.0, h1.typicalToll!!, 0.0)
    }

    @Test fun offlinePakistanSearchHandlesAbbreviationsPrefixesAndTypos() {
        assertEquals("Islamabad", searchOfflinePakistanPlaces("isb").first().title)
        assertEquals("Lahore", searchOfflinePakistanPlaces("lhr").first().title)
        assertEquals("Rawalpindi", searchOfflinePakistanPlaces("pindi").first().title)
        assertEquals("Islamabad", searchOfflinePakistanPlaces("isalmabad").first().title)
        assertEquals("Lahore", searchOfflinePakistanPlaces("lahor").first().title)
        assertEquals("Dandot", searchOfflinePakistanPlaces("dand").first().title)
        assertTrue(searchOfflinePakistanPlaces("x").isEmpty())
    }

    @Test fun photonParserFiltersToPakistanAndDeduplicates() {
        val json = """{
          "features": [
            {"geometry":{"coordinates":[73.0479,33.6844]},"properties":{"name":"Islamabad","state":"Islamabad Capital Territory","countrycode":"PK"}},
            {"geometry":{"coordinates":[73.0480,33.6845]},"properties":{"name":"Islamabad Duplicate","countrycode":"PK"}},
            {"geometry":{"coordinates":[77.2090,28.6139]},"properties":{"name":"Delhi","countrycode":"IN"}}
          ]
        }"""
        val parsed = dedupePlaces(parsePhotonPlaces(json))
        assertEquals(1, parsed.size)
        assertEquals("Islamabad", parsed.single().title)
    }

    @Test fun libraryMatchesEmptyQueryAndPrefersFavorites() {
        val fav = start.copy(title = "Main Coal Yard")
        val lib = TripLibrary(places = listOf(fav), routes = listOf(route))
        assertEquals("Main Coal Yard", lib.matches("").first().title)
        assertEquals("Main Coal Yard", lib.matches("coal yrd").first().title)
        assertTrue(lib.isFavorite(start))
    }
}
