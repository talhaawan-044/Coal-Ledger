package com.example.awancoalledger.ui.screens

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.InputStream
import java.io.FileNotFoundException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.abs
import kotlin.math.cos

private const val PLACES_ASSET_NAME = "pakistan_places.db"
private const val PLACES_DB_FILE = "pakistan_places_v1.db"
private const val PLACES_DB_TMP_FILE = "pakistan_places_v1.db.tmp"

private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
private val COMBINING_MARKS_REGEX = Regex("\\p{M}+")
private val REPEAT_CHARS_REGEX = Regex("([a-z])\\1+")

private val PK_TOKEN_ALIASES = mapOf(
    "cantonment" to "cantt",
    "jehlum" to "jhelum",
    "gawadar" to "gwadar",
    "rd" to "road",
    "st" to "street",
    "hwy" to "highway",
    "mwy" to "motorway",
    "ave" to "avenue",
    "bazar" to "bazaar",
    "addah" to "adda",
    "chok" to "chowk",
    "chack" to "chak",
    "mohr" to "mor",
    "kote" to "kot",
    "lyallpur" to "faisalabad",
    "campbellpur" to "attock",
    "sahiwaal" to "sahiwal",
    "gujrat" to "gujrat",
    "benazirabad" to "nawabshah"
)

internal fun normalizePakistanToken(raw: String): String {
    val token = PK_TOKEN_ALIASES[raw] ?: raw
    if (token.length <= 2) return token
    var s = token
        .replace("ph", "f")
        .replace("kh", "k")
        .replace("gh", "g")
        .replace("bh", "b")
        .replace("dh", "d")
        .replace("th", "t")
        .replace("jh", "j")
        .replace("zh", "z")
        .replace("q", "k")
        .replace("w", "v")
        .replace("oo", "u")
        .replace("ee", "i")
        .replace("aa", "a")
        .replace("ou", "u")
        .replace("ei", "i")
    s = REPEAT_CHARS_REGEX.replace(s, "$1")
    return s
}

internal fun normalizePakistanPlaceText(input: String): String {
    if (input.isBlank()) return ""
    val stripped = Normalizer.normalize(input, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS_REGEX, "")
        .lowercase(Locale.ENGLISH)
    val tokens = stripped.split(NON_ALNUM_REGEX).filter { it.isNotEmpty() }
    return tokens.joinToString(" ") { normalizePakistanToken(it) }
}

internal fun cleanPlaceSearchText(input: String): String {
    if (input.isBlank()) return ""
    return Normalizer.normalize(input, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS_REGEX, "")
        .lowercase(Locale.ENGLISH)
        .replace(NON_ALNUM_REGEX, " ")
        .trim()
}

internal data class OfflinePlaceCandidate(
    val place: PlacePoint,
    val pop: Int,
    val kind: String,
    val aliases: String
)

internal fun extractPlacesDb(target: File, openAsset: (String) -> InputStream) {
    target.parentFile?.let { if (!it.exists()) it.mkdirs() }
    val temp = File(target.parentFile, PLACES_DB_TMP_FILE)
    try {
        // The Android asset merger expands .gz files and strips the suffix.
        val plain = try { openAsset(PLACES_ASSET_NAME) } catch (_: FileNotFoundException) { null }
        fun copy(input: InputStream) {
            temp.outputStream().buffered(32 * 1024).use { input.copyTo(it) }
        }
        if (plain != null) {
            plain.use(::copy)
        } else {
            openAsset("$PLACES_ASSET_NAME.gz").use { compressed ->
                GZIPInputStream(compressed, 32 * 1024).use(::copy)
            }
        }
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        temp.delete()
    }
}

internal object PakistanPlacesDb {
    private val lock = Any()
    @Volatile
    private var database: SQLiteDatabase? = null
    private var retryAt = 0L

    private fun ensureOpen(context: Context): SQLiteDatabase? {
        database?.let { if (it.isOpen) return it }
        synchronized(lock) {
            database?.let { if (it.isOpen) return it }
            if (android.os.SystemClock.elapsedRealtime() < retryAt) return null
            val app = context.applicationContext
            val target = File(app.noBackupFilesDir, PLACES_DB_FILE)
            fun open() = SQLiteDatabase.openDatabase(
                target.absolutePath, null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            return try {
                val cached = if (target.length() >= 1024L) runCatching { open() }.getOrNull() else null
                val db = cached ?: run {
                    extractPlacesDb(target) { app.assets.open(it) }
                    open()
                }
                database = db
                db
            } catch (_: Exception) {
                // Avoid repeated extraction on every keystroke while storage is full.
                retryAt = android.os.SystemClock.elapsedRealtime() + 30_000L
                null
            }
        }
    }

    /** Names only. Never snap a shared pin to a nearby settlement. */
    fun nearby(context: Context, point: PlacePoint): List<PlacePoint> {
        val db = ensureOpen(context) ?: return emptyList()
        val cosLat = cos(Math.toRadians(point.lat)).coerceAtLeast(0.2)
        val cosSq = cosLat * cosLat

        fun queryWithin(radiusKm: Double, latPad: Double, limitOut: Int): List<PlacePoint> {
            val lonPad = latPad / cosLat
            val args = arrayOf(
                point.lat - latPad,
                point.lat + latPad,
                point.lon - lonPad,
                point.lon + lonPad,
                point.lat,
                point.lat,
                point.lon,
                point.lon,
                cosSq
            ).map { String.format(Locale.US, "%.7f", it) }.toTypedArray()
            val sql = """
                SELECT name, subtitle, lat, lon
                FROM places
                WHERE lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?
                ORDER BY ((lat - ?) * (lat - ?) + (lon - ?) * (lon - ?) * ?) ASC
                LIMIT 15
            """.trimIndent()
            return db.rawQuery(sql, args).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val name = c.getString(0) ?: continue
                        val subtitle = c.getString(1).orEmpty()
                        add(PlacePoint(name, subtitle, c.getDouble(2), c.getDouble(3)))
                    }
                }
                    .filter { haversineKm(point, it) <= radiusKm }
                    .sortedBy { haversineKm(point, it) }
                    .take(limitOut)
            }
        }

        return try {
            val close = queryWithin(radiusKm = 1.0, latPad = 0.01, limitOut = 5)
            close.ifEmpty {
                // Rural mines, weighbridges, and highway stops often sit > 1 km from a mapped settlement.
                queryWithin(radiusKm = 10.0, latPad = 0.095, limitOut = 3)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun search(
        context: Context,
        rawQuery: String,
        limit: Int = 8,
        biasLat: Double? = null,
        biasLon: Double? = null
    ): List<PlacePoint> {
        val cleaned = cleanPlaceSearchText(rawQuery)
        if (cleaned.length < 2) return emptyList()
        val norm = normalizePakistanPlaceText(rawQuery)
        if (norm.length < 2) return emptyList()

        val db = ensureOpen(context) ?: return emptyList()
        val collected = LinkedHashMap<String, OfflinePlaceCandidate>()

        fun addFromCursor(sql: String, args: Array<String>) {
            try {
                db.rawQuery(sql, args).use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(0) ?: continue
                        val subtitle = c.getString(1).orEmpty()
                        val lat = c.getDouble(2)
                        val lon = c.getDouble(3)
                        val pop = c.getInt(4)
                        val kind = c.getString(5).orEmpty()
                        val aliases = c.getString(6).orEmpty()
                        val key = "$name|${"%.4f".format(Locale.US, lat)}|${"%.4f".format(Locale.US, lon)}"
                        if (!collected.containsKey(key)) {
                            collected[key] = OfflinePlaceCandidate(
                                place = PlacePoint(name, subtitle, lat, lon),
                                pop = pop,
                                kind = kind,
                                aliases = aliases
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Keep partial results if any query fails.
            }
        }

        val normTokens = norm.split(' ').filter { it.length >= 2 }

        // 1) Fast exact/prefix match on original lowercase name.
        addFromCursor(
            """
            SELECT name, subtitle, lat, lon, pop, kind, norm
            FROM places
            WHERE raw_name LIKE ? ESCAPE '\'
            ORDER BY pop DESC, length(name) ASC
            LIMIT 40
            """.trimIndent(),
            arrayOf("${escapeLike(cleaned)}%")
        )

        // 2) Fast prefix match on Roman-Urdu normalized text (handles Kalar/Kallar, Jehlum/Jhelum, etc.).
        if (norm != cleaned || collected.size < 20) {
            addFromCursor(
                """
                SELECT name, subtitle, lat, lon, pop, kind, norm
                FROM places
                WHERE norm LIKE ? ESCAPE '\'
                ORDER BY pop DESC, length(name) ASC
                LIMIT 40
                """.trimIndent(),
                arrayOf("${escapeLike(norm)}%")
            )
        }

        // 3) FTS4 token prefix search for multi-word queries, alternate names, or mid-string matches (e.g. "Kahar" -> "Kallar Kahar").
        if (normTokens.isNotEmpty() && collected.size < 30) {
            val ftsQuery = normTokens.joinToString(" ") { "$it*" }
            addFromCursor(
                """
                SELECT p.name, p.subtitle, p.lat, p.lon, p.pop, p.kind, p.norm
                FROM places_fts f
                JOIN places p ON p.id = f.docid
                WHERE places_fts MATCH ?
                ORDER BY p.pop DESC, length(p.name) ASC
                LIMIT 50
                """.trimIndent(),
                arrayOf(ftsQuery)
            )
        }

        // 4) Typo rescue: if very few hits and query is >= 4 chars, grab candidates sharing first 3 chars of raw/norm.
        if (collected.size < 6 && normTokens.size == 1 && norm.length >= 4) {
            val stem = norm.take(3)
            addFromCursor(
                """
                SELECT name, subtitle, lat, lon, pop, kind, norm
                FROM places
                WHERE norm LIKE ? ESCAPE '\'
                ORDER BY pop DESC, length(name) ASC
                LIMIT 60
                """.trimIndent(),
                arrayOf("${escapeLike(stem)}%")
            )
        }

        // 5) Final fallback: substring scan for unusual spellings when still empty.
        if (collected.isEmpty() && norm.length >= 4) {
            addFromCursor(
                """
                SELECT name, subtitle, lat, lon, pop, kind, norm
                FROM places
                WHERE norm LIKE ? ESCAPE '\'
                ORDER BY pop DESC, length(name) ASC
                LIMIT 40
                """.trimIndent(),
                arrayOf("%${escapeLike(norm)}%")
            )
        }

        if (collected.isEmpty()) return emptyList()

        return collected.values.mapNotNull { candidate ->
            val aliasList = candidate.aliases.split(' ').filter { it.length >= 2 }
            val score = placeMatchScore(
                query = rawQuery,
                title = candidate.place.title,
                subtitle = candidate.place.subtitle,
                aliases = aliasList
            ) ?: return@mapNotNull null

            val popRank = when {
                candidate.pop >= 500_000 -> 0
                candidate.pop >= 100_000 -> 1
                candidate.pop >= 25_000 -> 2
                candidate.pop >= 5_000 -> 3
                candidate.pop > 0 -> 4
                else -> 5
            }
            val kindRank = when (candidate.kind) {
                "city" -> 0
                "town" -> 1
                "coal", "industrial", "junction", "toll" -> 2
                "suburb" -> 3
                "village" -> 4
                else -> 5
            }
            val distBucket = if (biasLat != null && biasLon != null) {
                val d = abs(candidate.place.lat - biasLat) + abs(candidate.place.lon - biasLon)
                (d * 2.0).toInt().coerceAtMost(20)
            } else 0
            ScoredOfflinePlace(score, popRank, kindRank, distBucket, candidate.place)
        }
            .sortedWith(
                compareBy(
                    { it.score },
                    { it.popRank },
                    { it.kindRank },
                    { it.distBucket },
                    { it.place.title.length }
                )
            )
            .map { it.place }
            .let { dedupePlaces(it, thresholdDeg = 0.002) }
            .take(limit)
    }

    private data class ScoredOfflinePlace(
        val score: Int,
        val popRank: Int,
        val kindRank: Int,
        val distBucket: Int,
        val place: PlacePoint
    )

    private fun escapeLike(value: String): String =
        value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
