package com.example.awancoalledger.ui.screens

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaceImportTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun interruptedExtractionLeavesOldFileAndCanRetry() {
        val db = folder.newFile("places.db")
        db.writeText("original")
        val bytes = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write("replacement".toByteArray()) }
        }.toByteArray()
        folder.newFile("pakistan_places_v1.db.tmp").writeText("interrupted")
        fun extractGzip(data: ByteArray) = extractPlacesDb(db) { name ->
            if (name != "pakistan_places.db.gz") throw java.io.FileNotFoundException(name)
            data.inputStream()
        }
        try {
            extractGzip(bytes.copyOf(bytes.size - 3))
            fail("Expected truncated gzip to fail")
        } catch (_: IOException) {
            assertEquals("original", db.readText())
            assertEquals(1, folder.root.listFiles()!!.size)
        }
        extractGzip(bytes)
        assertEquals("replacement", db.readText())
    }

    @Test fun readsUncompressedAndroidAsset() {
        val db = folder.newFile("places.db")
        extractPlacesDb(db) { name ->
            assertEquals("pakistan_places.db", name)
            "SQLite format 3".byteInputStream()
        }
        assertEquals("SQLite format 3", db.readText())
    }

    @Test fun createsMissingParentDirectoryBeforeExtracting() {
        val nestedDir = java.io.File(folder.root, "missing/nested")
        val db = java.io.File(nestedDir, "pakistan_places_v1.db")
        assertFalse(nestedDir.exists())
        extractPlacesDb(db) { name ->
            assertEquals("pakistan_places.db", name)
            "SQLite format 3".byteInputStream()
        }
        assertTrue(nestedDir.isDirectory)
        assertEquals("SQLite format 3", db.readText())
        assertEquals(1, nestedDir.listFiles()!!.size)
    }

    @Test fun fetchOnlySupportedMapsLinks() {
        assertNotNull(mapsFetchUrl("https://maps.app.goo.gl/abc"))
        assertNotNull(mapsFetchUrl("https://www.google.com.pk/maps/place/example"))
        assertNull(mapsFetchUrl("geo:invalid"))
        assertNull(mapsFetchUrl("https://google.invalid/maps"))
        assertNull(mapsFetchUrl("http://maps.google.com/maps"))
    }

    @Test fun redirectsAreCheckedBeforeTheNextRequest() {
        val seen = mutableListOf<String>()
        var destination = "https://www.google.com/maps/place/example"
        val client = mapsRedirectClient.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            seen.add(request.url.host)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (request.url.host == "maps.app.goo.gl") 302 else 200)
                .message("fixture").header("Location", destination).body("".toResponseBody()).build()
        }.build()
        val start = Request.Builder().url("https://maps.app.goo.gl/abc").build()
        client.newCall(start).execute().use { assertEquals(200, it.code) }
        assertEquals(listOf("maps.app.goo.gl", "www.google.com"), seen)
        assertEquals(15_000, client.callTimeoutMillis)
        seen.clear()
        destination = "https://invalid.example/maps"
        try {
            client.newCall(start).execute().close()
            fail("Expected unsupported destination to be rejected")
        } catch (_: IOException) {
            assertEquals(listOf("maps.app.goo.gl"), seen)
        }
    }
}
