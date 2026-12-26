package com.example.awancoalledger.ui.screens

import org.junit.Assert.*
import org.junit.Test

class PakistanPlacesSearchTest {

    @Test fun romanUrduNormalizationEquatesCommonPakistanSpellings() {
        assertEquals(normalizePakistanPlaceText("Kallar Kahar"), normalizePakistanPlaceText("Kalar Kahar"))
        assertEquals(normalizePakistanPlaceText("Jhelum"), normalizePakistanPlaceText("Jehlum"))
        assertEquals(normalizePakistanPlaceText("Gwadar"), normalizePakistanPlaceText("Gawadar"))
        assertEquals(normalizePakistanPlaceText("Sargodha"), normalizePakistanPlaceText("Sargoda"))
        assertEquals(normalizePakistanPlaceText("Shikarpur"), normalizePakistanPlaceText("Shikarpoor"))
        assertEquals(normalizePakistanPlaceText("Kasur"), normalizePakistanPlaceText("Qasoor"))
        assertEquals(normalizePakistanPlaceText("Bazaar"), normalizePakistanPlaceText("Bazar"))
        assertEquals(normalizePakistanPlaceText("Adda"), normalizePakistanPlaceText("Addah"))
        assertEquals(normalizePakistanPlaceText("Chak 12"), normalizePakistanPlaceText("Chack 12"))
        assertEquals(normalizePakistanPlaceText("Kot Addu"), normalizePakistanPlaceText("Kote Addu"))
        assertEquals(normalizePakistanPlaceText("Gwādar"), normalizePakistanPlaceText("Gwadar"))
    }

    @Test fun placeMatchScoreMatchesRomanUrduVariants() {
        assertEquals(0, placeMatchScore("Kalar Kahar", "Kallar Kahar", "Chakwal, Punjab, Pakistan"))
        assertEquals(0, placeMatchScore("Jehlum", "Jhelum", "Punjab, Pakistan"))
        assertEquals(0, placeMatchScore("Gawadar", "Gwadar", "Balochistan, Pakistan"))
        assertEquals(0, placeMatchScore("Sargoda", "Sargodha", "Punjab, Pakistan"))
        assertEquals(0, placeMatchScore("Dandot coal", "Dandot", "Jhelum, Punjab, Pakistan", listOf("dandot coal")))
    }

    @Test fun parsesGoogleMapsUrlsCoordinatesAndSharedText() {
        val raw = coordinatePlace("32.7805, 72.7056")!!
        assertEquals(32.7805, raw.lat, 1e-5)
        assertEquals(72.7056, raw.lon, 1e-5)

        val dms = parseMapsLocation("""32°46'50"N 72°42'20"E""")!!
        assertEquals(32.78055, dms.lat, 1e-3)
        assertEquals(72.70555, dms.lon, 1e-3)

        val geo = parseMapsLocation("geo:0,0?q=33.6844,73.0479(Depot+Gate)")!!
        assertEquals("Depot Gate", geo.title)
        assertEquals(33.6844, geo.lat, 1e-5)

        // Prefers !3d...!4d... exact pin over @lat,lon viewport center.
        val pinUrl = "https://www.google.com/maps/place/Kallar+Kahar/@32.8000,72.7200,14z/data=!3m1!4b1!4m5!3m4!1s0x0:0x0!8m2!3d32.7805!4d72.7056"
        val pin = parseMapsLocation(pinUrl)!!
        assertEquals("Kallar Kahar", pin.title)
        assertEquals(32.7805, pin.lat, 1e-5)
        assertEquals(72.7056, pin.lon, 1e-5)

        val queryUrl = "https://www.google.com/maps/search/?api=1&query=31.5204%2C74.3587"
        val qPlace = parseMapsLocation(queryUrl)!!
        assertEquals(31.5204, qPlace.lat, 1e-5)
        assertEquals(74.3587, qPlace.lon, 1e-5)

        val shared = "Coal Yard Gate 3\nhttps://www.google.com/maps/@32.6462,72.9574,17z"
        val sharedPlace = parseMapsLocation(shared)!!
        assertEquals("Coal Yard Gate 3", sharedPlace.title)
        assertEquals(32.6462, sharedPlace.lat, 1e-5)

        // Rejects coordinates outside Pakistan.
        assertNull(parseMapsLocation("51.5074, -0.1278"))
        assertNull(parseMapsLocation("https://www.google.com/maps/@51.5074,-0.1278,12z"))
    }

    @Test fun detectsShortLinksWithoutMatchingPlainText() {
        assertTrue(containsMapsLinkOrCoords("https://maps.app.goo.gl/XyZ123"))
        assertTrue(containsMapsLinkOrCoords("Pin\nhttps://goo.gl/maps/abc987"))
        assertTrue(containsMapsLinkOrCoords("32.78, 72.70"))
        assertFalse(containsMapsLinkOrCoords("just a normal note"))
        assertFalse(containsMapsLinkOrCoords("https://example.com/hello"))
    }

    @Test fun parsesNominatimResponseScopedToPakistan() {
        val json = """
            [
              {
                "name": "Dandot",
                "lat": "32.6462",
                "lon": "72.9574",
                "display_name": "Dandot, Jhelum, Punjab, Pakistan",
                "address": {"village": "Dandot", "county": "Jhelum", "state": "Punjab"}
              },
              {
                "name": "London",
                "lat": "51.5074",
                "lon": "-0.1278",
                "display_name": "London, UK",
                "address": {"city": "London"}
              }
            ]
        """.trimIndent()
        val parsed = parseNominatimPlaces(json)
        assertEquals(1, parsed.size)
        assertEquals("Dandot", parsed[0].title)
        assertEquals("Jhelum, Punjab, Pakistan", parsed[0].subtitle)
    }

    @Test fun rankPlaceCandidatesAppliesMatchQualityAndProximityBias() {
        val karachiChak = PlacePoint("Chak 1", "Sindh, Pakistan", 25.0, 67.0)
        val rawalpindiChak = PlacePoint("Chak 1", "Punjab, Pakistan", 33.5, 73.0)
        val weak = PlacePoint("Other Town", "Chak 1 Road, Punjab, Pakistan", 33.6, 73.0)
        val ranked = rankPlaceCandidates(
            query = "Chak 1",
            candidates = listOf(weak, karachiChak, rawalpindiChak),
            biasLat = 33.68,
            biasLon = 73.04,
            limit = 5
        )
        assertEquals(rawalpindiChak, ranked[0])
        assertEquals(karachiChak, ranked[1])
        assertEquals(weak, ranked[2])
    }

    @Test fun rejectsIpBasedStaticMapCenterAndAcceptsOnlyExactPins() {
        // Full 8+2 Plus Code decodes offline without any reference center.
        val full = parseMapsLocation("8J4JMH52+PP Noori peera")!!
        assertEquals("Noori peera", full.title)
        assertEquals(32.6593125, full.lat, 1e-4)
        assertEquals(72.5518125, full.lon, 1e-4)

        // Real Noori peera redirect shape with ONLY IP-based staticmap?center= (NO markers=).
        // Must return null instead of shifting by +1°/+1° or saving the IP city center!
        val nooriRedirect =
            "https://www.google.com/maps/place/MH52%2BPP+Noori+peera,+Noorpur/data=!4m2!3m1!1s0x3920fb39d277e255:0xb6e7307253315213!18m1!1e1?g_st=ac"
        val ipStaticMapHtml =
            """<meta content="https://maps.google.com/maps/api/staticmap?center=32.6795264%2C72.6204416&amp;zoom=10&amp;size=900x900">"""
        assertNull(parseResolvedMapsPage(nooriRedirect, ipStaticMapHtml))

        // Real Pumli redirect shape with IP-only staticmap?center= must also return null.
        val pumliRedirect =
            "https://www.google.com/maps/place/Pumli/data=!4m2!3m1!1s0x38dff3fb24cdb905:0xaafa31e1aec5fc70!18m1!1e1?g_st=ac"
        assertNull(parseResolvedMapsPage(pumliRedirect, ipStaticMapHtml))

        // staticmap WITH markers=LAT,LON IS an exact pin and should be accepted.
        val markerHtml =
            """<meta content="https://maps.google.com/maps/api/staticmap?center=33.4446716%2C73.1740294&amp;zoom=16&amp;markers=33.4446716%2C73.1740294&amp;sensor=false">"""
        val pumliPinned = parseResolvedMapsPage(pumliRedirect, markerHtml)!!
        assertEquals("Pumli", pumliPinned.title)
        assertEquals(33.4446716, pumliPinned.lat, 1e-5)
        assertEquals(73.1740294, pumliPinned.lon, 1e-5)

        // Exact !3d...!4d... inside HTML is also accepted.
        val htmlPin = """"url":"https://www.google.com/maps/@32.65,72.55,15z/data=!3d32.6594412!4d72.5517328""""
        val nooriExact = parseResolvedMapsPage(nooriRedirect, htmlPin)!!
        assertEquals("Noori peera, Noorpur", nooriExact.title)
        assertEquals(32.6594412, nooriExact.lat, 1e-5)
        assertEquals(72.5517328, nooriExact.lon, 1e-5)
    }
}
