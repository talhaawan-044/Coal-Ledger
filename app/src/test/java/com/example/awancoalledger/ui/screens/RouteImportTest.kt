package com.example.awancoalledger.ui.screens

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class RouteImportTest {
    private val a = "32.66872,72.51577"
    private val b = "33.6844,73.0479"
    private val v = "33.1,72.72"
    private val c = "34.0,73.2"
    private val base = "https://www.google.com/maps/dir/"
    private fun read(path: String): ImportDraft {
        val result = parseDirections((base + path).toHttpUrl())!!
        return ImportDraft(stops = result.stops, turn = inferTurn(result.stops))
    }

    @Test fun realMunarahRoundTripDoesNotInferVehicleOrMotorwayFlags() = runBlocking {
        val url = base + "$a/$b/$a/data=!4m10!4m9!1m1!4e1!1m1!4e1!1m1!4e1!2m1!11b1!3e0?g_st=ac"
        val result = resolveGoogleMapsLinkWithHint("Drive here\n$url", true)
        assertNull(result.place)
        val stops = result.directions!!.stops
        assertEquals(listOf(a, b, a), stops.map { it.coordinates })
        assertEquals(1, inferTurn(stops))
    }

    @Test fun parsesOrderedPointsAndExcludesCameraAndPinMetadata() {
        for (size in 2..MAX_IMPORT_STOPS) {
            val parts = List(size) { "32.${1000 + it},72.5" }
            val parsed = read(parts.joinToString("/") + "/@33,73,9z/data=!3d34!4d74")
            assertEquals(parts, parsed.stops.map { it.coordinates })
            assertEquals(size, parsed.plan()!!.points.size)
        }
        assertNull(read(List(21) { a }.joinToString("/")).plan())
        assertEquals(listOf(v), read("$a/$v/$b").plan()!!.intermediate.map { "${it.lat},${it.lon}" })
        assertFalse(read("$a/$b").plan()!!.round)
    }

    @Test fun textOnlyAndMissingLocationsRequireExplicitCoordinates() {
        for (path in listOf("Munarah/Islamabad/@33,73,9z/data=!3d33!4d72", "/$b", "$a//$b",
            "?api=1&destination=$b", "$a/Current+Location", "$a/0,0", "$a/NaN,72", "$a/45,73",
            "$a/33,80", "$a/33,70,2", "$a/$a", "$a/$v/$v/$b")) {
            assertNull(path, read(path).plan())
        }
        val partial = read("Munarah/$b")
        assertEquals("Munarah", partial.stops.first().name)
        assertNotNull(partial.edit(listOf(ImportStop(a), partial.stops.last())).plan())
    }

    @Test fun maliciousOrAmbiguousLinksCannotImport() {
        for (prefix in listOf("http://google.com", "https://google.com.evil.com", "https://user@google.com",
            "https://google.com:8080", "https://maps.app.goo.gl")) {
            assertNotNull(parseDirections("$prefix/maps/dir/$a/$b".toHttpUrl())!!.error)
        }
        assertNull(read("$a/$b?destination=$c").plan())
        assertNull(read("?origin=$a&origin=$c&destination=$b").plan())
        assertNull(parseDirections("https://www.google.com/maps/place/foo/@$b".toHttpUrl()))
    }

    @Test fun mirroredExportRoundTripsThroughPlanner() {
        val planner = TripDraft(null)
        planner.selectOrigin(ImportStop(a).point()!!)
        planner.selectVia(ImportStop(v).point()!!)
        planner.selectDestination(ImportStop(b).point()!!)
        planner.toggleRoundTrip(true)
        val result = parseDirections(planner.mapsUrl("TRUCK").toHttpUrl())!!
        assertEquals(listOf(a,v,b,v,a), result.stops.map { it.coordinates })
        assertEquals(2, inferTurn(result.stops))
    }

    @Test fun separateReturnUsesOnlyRequestedStopsAndActualFuelSplit() = runBlocking {
        val draft = read("$a/$v/$b/$c/$a").copy(turn = 2)
        val plan = draft.plan()!!
        val calls = mutableListOf<List<PlacePoint>>()
        val estimate = calculateJourney(plan, "TRUCK", true) { points, type, avoid ->
            calls.add(points)
            assertTrue(avoid)
            assertEquals("TRUCK", type)
            if (points.first().at(plan.points.first())) listOf(RouteEstimate(208.0, 220))
            else listOf(RouteEstimate(221.0, 240, hasTolls = true))
        }.single()
        assertTrue(calls.contains(plan.points.take(3)))
        assertTrue(calls.contains(plan.points.drop(2)))
        assertEquals(460, estimate.durationMinutes)
        assertEquals(true, estimate.hasTolls)
        val route = draft.copy(estimate = estimate).route()!!
        val planner = TripDraft(null)
        planner.useOffline(route, "TRUCK")
        assertEquals("429", planner.distance)
        assertEquals(plan.points, parseDirections(planner.mapsUrl("TRUCK").toHttpUrl())!!.stops.map { it.point() })
        val model = TripDraft(planner.value()).fuelModel(4.0, 250.0).copy(returnKmL = 5.0)
        val fuel = model.estimate(429.0, true)!!
        assertEquals(52.0, fuel.outbound, 0.0001)
        assertEquals(44.2, fuel.returning, 0.0001)
        assertEquals(24050.0, fuel.cost!!, 0.01)
    }

    @Test fun inlineLinkValidationDetectsSupportedFormatsAndBadInputs() {
        assertEquals(RouteLinkState.Empty, validateRouteLinkInput("").state)
        assertEquals(RouteLinkState.Empty, validateRouteLinkInput("   ").state)
        val dir = validateRouteLinkInput("$base$a/$b/$a/")
        assertEquals(RouteLinkState.Ready, dir.state)
        assertTrue(dir.message.contains("3 stops"))
        val api = validateRouteLinkInput("${base}?api=1&origin=$a&destination=$b&waypoints=$v")
        assertEquals(RouteLinkState.Ready, api.state)
        assertTrue(api.message.contains("3 stops"))
        assertEquals(RouteLinkState.Ready, validateRouteLinkInput("Check this https://maps.app.goo.gl/abc123").state)
        assertEquals(RouteLinkState.Warning, validateRouteLinkInput("http://www.google.com/maps/dir/$a/$b").state)
        assertEquals(RouteLinkState.Warning, validateRouteLinkInput("https://www.google.com/maps/place/Lahore/@$b").state)
        assertEquals(RouteLinkState.Warning, validateRouteLinkInput("random text").state)
        assertEquals(RouteLinkState.Warning, validateRouteLinkInput("x".repeat(16385)).state)
        assertEquals(RouteLinkState.Error, validateRouteLinkInput("${base}$a").state)

        val draft = ImportDraft(
            stops = listOf(ImportStop(a, "Munarah"), ImportStop(b, "Islamabad"), ImportStop(a, "Munarah")),
            turn = 1,
            vehicle = "TRUCK"
        )
        assertEquals("Truck · Round trip · 3 stops · Waiting for calculation", routeDraftSubtitle(draft))
        assertEquals("Car · Tap Review to expand link", routeDraftSubtitle(ImportDraft(link = "https://maps.app.goo.gl/x", vehicle = "CAR")))
    }

    @Test fun rankedStopSuggestionsSeparateExactFromNearbyAndKeepCoordinates() {
        val point = ImportStop(b).point()!!
        val fav = point.copy(title = "My Depot", subtitle = "Saved")
        val exactSeed = point.copy(title = "Islamabad", subtitle = "Capital")
        val nearbyPoi = PlacePoint("Metro Bus Terminal", "Islamabad", point.lat + 0.0008, point.lon)
        val ruralTown = PlacePoint("Talagang", "Chakwal", point.lat + 0.04, point.lon)

        val ranked = rankStopSuggestions(
            point = point,
            favorites = listOf(fav),
            seeds = listOf(exactSeed),
            dbMatches = listOf(exactSeed, nearbyPoi, ruralTown),
            urlLabel = "Peshawar Morr Stop"
        )
        assertEquals(
            listOf(
                StopSuggestionSource.Favorite,
                StopSuggestionSource.UrlLabel,
                StopSuggestionSource.ExactDb,
                StopSuggestionSource.Nearby,
                StopSuggestionSource.Nearby
            ),
            ranked.map { it.source }
        )
        assertTrue(ranked[0].isExact)
        assertEquals("Favorite", ranked[0].badge)
        assertTrue(ranked[2].isExact)
        assertEquals("Exact", ranked[2].badge)
        assertFalse(ranked[3].isExact)
        assertTrue(ranked[3].place.subtitle.startsWith("Nearby · ~"))
        assertTrue(ranked[3].badge.endsWith("m away"))
        assertTrue(ranked[4].badge.endsWith("km away"))
        assertTrue(ranked.all { it.place.at(point) })
    }

    @Test fun reverseJourneyReversesOrderAndPreservesAsymmetricTurnaround() {
        val oneWay = read("$a/$v/$b")
        assertEquals(listOf(b, v, a), oneWay.reversedJourney().stops.map { it.coordinates })
        assertNull(oneWay.reversedJourney().turn)

        val round = read("$a/$v/$b/$c/$a").copy(turn = 2)
        val reversed = round.reversedJourney()
        assertEquals(listOf(a, c, b, v, a), reversed.stops.map { it.coordinates })
        assertEquals(2, reversed.turn)
        assertNull(reversed.estimate)

        val asymmetric = read("$a/$v/$b/$a").copy(turn = 2) // Out: a->v->b, Return: b->a
        val revAsym = asymmetric.reversedJourney() // Out: a->b, Return: b->v->a
        assertEquals(listOf(a, b, v, a), revAsym.stops.map { it.coordinates })
        assertEquals(1, revAsym.turn)
    }

    @Test fun duplicateDetectionDistinguishesExactFromDifferentOptions() {
        val baseDraft = read("$a/$b/$a").copy(vehicle = "TRUCK", avoid = false)
        val est1 = RouteEstimate(208.0, 260, viaCode = "m2", viaLabel = "Via M-2", returnKm = 221.0)
        val est2 = RouteEstimate(215.0, 290, viaCode = "gt", viaLabel = "Via GT Road", returnKm = 225.0)
        val saved = baseDraft.copy(estimate = est1).route()!!
        val exactCopy = baseDraft.copy(estimate = est1).route()!!
        val differentVehicle = baseDraft.copy(vehicle = "CAR", estimate = est1).route()!!
        val differentAvoid = baseDraft.copy(avoid = true, estimate = est2).route()!!
        val differentStops = read("$a/$v/$a").copy(estimate = RouteEstimate(100.0, 120, returnKm = 100.0)).route()!!

        assertEquals(DuplicateRouteKind.None, detectDuplicateRoute(emptyList(), saved).kind)
        assertEquals(DuplicateRouteKind.Exact, detectDuplicateRoute(listOf(saved), exactCopy).kind)
        assertEquals(DuplicateRouteKind.SameStopsDifferentOptions, detectDuplicateRoute(listOf(saved), differentVehicle).kind)
        assertEquals(DuplicateRouteKind.SameStopsDifferentOptions, detectDuplicateRoute(listOf(saved), differentAvoid).kind)
        assertEquals(DuplicateRouteKind.None, detectDuplicateRoute(listOf(saved), differentStops).kind)
    }

    @Test fun unlockManualClearsImportedStateWhileKeepingTripFieldsAndDistance() {
        val route = read("$a/$b/$a").copy(
            estimate = RouteEstimate(208.0, 260, returnKm = 221.0)
        ).route()!!
        val planner = TripDraft(null)
        planner.useOffline(route, "TRUCK")
        assertNotNull(planner.imported)
        assertEquals("429", planner.distance)
        assertEquals(208.0, planner.outboundKm!!, 0.001)
        assertTrue(planner.isRoundTrip)

        planner.unlockManual()
        assertNull(planner.imported)
        assertNull(planner.outboundKm)
        assertEquals("429", planner.distance)
        assertTrue(planner.isRoundTrip)
        assertEquals(route.start.title, planner.from)
        planner.updateManualDistance("450")
        assertEquals("450", planner.distance)
    }

    @Test fun clearImportedAndToggleRoundTripNeverLeaveStaleOutboundKm() {
        val route = read("$a/$b/$a").copy(
            estimate = RouteEstimate(208.0, 260, returnKm = 221.0)
        ).route()!!
        val planner = TripDraft(null)
        planner.useOffline(route, "TRUCK")
        planner.unlockManual()
        planner.toggleRoundTrip(false)
        assertNull(planner.outboundKm)
        assertFalse(planner.isRoundTrip)
        assertEquals("214.5", planner.distance)

        val manualImported = read("$a/$b/$a").copy(
            estimate = RouteEstimate(208.0, null, viaLabel = "Manual distance", isApproximate = true, returnKm = 221.0)
        ).route()!!
        val planner2 = TripDraft(null)
        planner2.useOffline(manualImported, "TRUCK")
        planner2.clearImported()
        assertNull(planner2.imported)
        assertNull(planner2.outboundKm)
        assertEquals("", planner2.distance)
        assertEquals("", planner2.from)
        assertEquals("", planner2.to)
        assertFalse(planner2.isRoundTrip)
    }

    @Test fun noPartialRoundTripWhenReturnLookupFails() = runBlocking {
        val plan = read("$a/$b/$a").plan()!!
        assertTrue(calculateJourney(plan, "BIKE", false) { points, _, _ ->
            if (points == plan.outbound) listOf(RouteEstimate(12.0, 20)) else emptyList()
        }.isEmpty())
    }

    @Test fun editingNamesPreservesPinsAndDistancesButMovingStopsInvalidatesThem() {
        val draft = read("$a/$b").copy(estimate = RouteEstimate(20.0, 25))
        val named = draft.edit(listOf(ImportStop(a, "My gate"), ImportStop(b)))
        assertEquals("My gate", named.route()!!.start.title)
        assertEquals(32.66872, named.route()!!.start.lat, 0.0)
        assertNull(named.edit(named.stops.reversed()).route())
        assertEquals(named, Gson().fromJson(Gson().toJson(named), ImportDraft::class.java))
    }

    @Test fun orderedStopsRoundTripThroughFirestoreWithoutColliding() {
        val original = read("$a/$v/$c/$b/$a").copy(estimate = RouteEstimate(80.0, 99, returnKm = 90.0))
        val route = original.route()!!
        val other = read("$a/$c/$v/$b/$a").copy(estimate = original.estimate).route()!!
        assertNotEquals(savedRouteSyncId(route), savedRouteSyncId(other))
        val lib = TripLibrary().withRoute(route).withRoute(other).withRoute(route)
        assertEquals(2, lib.routes.size)
        val id = savedRouteSyncId(route)
        val payload = routeToFirestoreMap(lib, id, "DELETE")!!.filterValues { it != "DELETE" }
        val restored = applyRemoteRouteToLibrary(TripLibrary(), id, payload, 123L)!!.routes.single()
        assertEquals(route, restored)
        assertEquals(id, savedRouteSyncId(restored))
        for (bad in listOf(mapOf("turn" to 99), mapOf("returnKm" to -1.0), mapOf("stops" to emptyList<Any>()))) {
            assertNull(applyRemoteRouteToLibrary(TripLibrary(), id, payload + bad, 123L))
        }
    }

    @Test fun shortDirectionsResolveWithoutReadingHtmlOrCreatingAPin() = runBlocking {
        val client = mapsRedirectClient.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            val redirect = request.url.host != "www.google.com"
            val body = "".toResponseBody()
            if (!redirect) body.close()
            Response.Builder().protocol(Protocol.HTTP_1_1).request(request)
                .code(if (redirect) 302 else 200).message("fixture")
                .header("Location", base + "$a/$v/$b/$a/@$c,12z/data=!3d33!4d72")
                .body(body).build()
        }.build()
        for (link in listOf("https://maps.app.goo.gl/1RJUWpPGbfgEtaie6?g_st=ac", "https://goo.gl/maps/abcd")) {
            val result = resolveGoogleMapsLinkWithHint(link, true, client)
            assertNull(result.place)
            assertEquals(listOf(a,v,b,a), result.directions!!.stops.map { it.coordinates })
        }
        assertNull(parseMapsLocation(base + "$a/$b/@$c,13z/data=!3d33!4d72"))
        assertNull(resolveGoogleMapsLink(base + "?origin=$a&destination=$b"))
        assertNotNull(resolveGoogleMapsLinkWithHint("https://www.google.com/maps/@$a,12z", true).place)
    }

    @Test fun failedShortLinkCanBeRetriedWithoutLosingItsToken() = runBlocking {
        val client = mapsRedirectClient.newBuilder().addInterceptor { throw java.io.IOException("offline") }.build()
        val link = "https://maps.app.goo.gl/test123"
        assertEquals(link, resolveGoogleMapsLinkWithHint("Shared directions\n$link", true, client).retryLink)
    }

    @Test fun manualAndFinancialInputsSurviveReviewAndNeverBecomeRoadGeometry() {
        val preview = TripDraft(null)
        preview.transport.enabled = true
        preview.transport.tolls = "100"
        preview.transport.importPrice = "250"
        preview.fuelInputs.outward = "4"
        preview.fuelInputs.returning = "5"
        val draft = read("$a/$b/$a").copy(budget = preview.budget(),
            estimate = RouteEstimate(208.0, null, isApproximate = true, returnKm = 221.0))
        val trip = TripDraft(null)
        trip.acceptImport(draft, "CAR")
        assertFalse(trip.enabled)
        trip.acceptImport(Gson().fromJson(Gson().toJson(draft), ImportDraft::class.java), "TRUCK")
        assertTrue(trip.enabled)
        assertNull(trip.offlineRoute("TRUCK"))
        assertEquals("MANUAL", trip.value()!!.tripSource)
        val costs = trip.transport.snapshot(429.0, true, trip.fuelModel(0.0, null), "")!!
        assertEquals(24150.0, costs.total, 0.01)
    }

    @Test fun differentRoadsAndDifferentPinsHaveDistinctLibraryIdentities() {
        val draft = read("$a/$b").copy(estimate = RouteEstimate(90.0, 100))
        val original = draft.route()!!
        val alt = original.copy(route = original.route.copy(geometry = listOf(GeoPoint(33.0,72.0), GeoPoint(33.1,72.2))))
        assertFalse(original.samePath(alt))
        val near = draft.copy(stops = listOf(ImportStop("32.668721,72.51577"), ImportStop(b))).route()!!
        assertFalse(original.samePath(near))
        assertEquals(3, TripLibrary().withRoute(original).withRoute(alt).withRoute(near).routes.size)
    }
}
