package com.example.awancoalledger.ui.screens

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.awancoalledger.workers.SyncWorker
import com.google.firebase.auth.FirebaseAuth
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToLong

internal const val SAVED_PLACES_COLLECTION = "saved_places"
internal const val SAVED_ROUTES_COLLECTION = "saved_routes"
// Keep route documents comfortably below Firestore's 1 MiB document size limit.
internal const val MAX_FIRESTORE_SHAPE_LENGTH = 200_000

private fun sha256Prefix(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(24)
    for (i in 0 until 12) {
        sb.append(String.format(Locale.US, "%02x", digest[i]))
    }
    return sb.toString()
}

private fun roundScaled(value: Double, factor: Long): Long =
    if (value.isFinite()) (value * factor).roundToLong() else 0L

internal fun savedPlaceSyncId(place: PlacePoint): String {
    val key = "${roundScaled(place.lat, 100_000L)}|${roundScaled(place.lon, 100_000L)}|${place.title.trim().lowercase(Locale.ROOT)}"
    return "p_${sha256Prefix(key)}"
}

internal fun savedRouteSyncId(route: OfflineRoute): String {
    val viaKey = route.via?.let { "${roundScaled(it.lat, 10_000L)},${roundScaled(it.lon, 10_000L)}" }.orEmpty()
    val key = listOf(
        "${roundScaled(route.start.lat, 10_000L)},${roundScaled(route.start.lon, 10_000L)}",
        "${roundScaled(route.end.lat, 10_000L)},${roundScaled(route.end.lon, 10_000L)}",
        viaKey,
        route.vehicleType.trim().uppercase(Locale.ROOT),
        route.avoid.toString(),
        route.roundTrip.toString(),
        roundScaled(route.route.oneWayKm, 10L).toString(),
        route.route.viaCode.trim().lowercase(Locale.ROOT)
    ).joinToString("|")
    return "r_${sha256Prefix(key)}"
}

internal data class TripLibraryDiff(
    val updated: TripLibrary,
    val changedPlaceIds: Set<String>,
    val changedRouteIds: Set<String>
)

internal fun recordTripLibraryDiff(old: TripLibrary, next: TripLibrary, now: Long): TripLibraryDiff {
    val oldPlacesById = old.places.associateBy(::savedPlaceSyncId)
    val nextPlacesById = next.places.associateBy(::savedPlaceSyncId)
    val placeUpdated = old.placeUpdated.orEmpty().toMutableMap()
    val deletedPlaces = old.deletedPlaces.orEmpty().toMutableMap()
    val changedPlaces = mutableSetOf<String>()

    for ((id, place) in nextPlacesById) {
        val prev = oldPlacesById[id]
        if (prev == null || prev != place) {
            placeUpdated[id] = maxOf(now, (placeUpdated[id] ?: 0L) + 1L, (deletedPlaces[id] ?: 0L) + 1L)
            deletedPlaces.remove(id)
            changedPlaces.add(id)
        }
    }
    for (id in oldPlacesById.keys) {
        if (id !in nextPlacesById) {
            val ts = maxOf(now, (placeUpdated[id] ?: 0L) + 1L, (deletedPlaces[id] ?: 0L) + 1L)
            placeUpdated.remove(id)
            deletedPlaces[id] = ts
            changedPlaces.add(id)
        }
    }

    val oldRoutesById = old.routes.associateBy(::savedRouteSyncId)
    val nextRoutesById = next.routes.associateBy(::savedRouteSyncId)
    val routeUpdated = old.routeUpdated.orEmpty().toMutableMap()
    val deletedRoutes = old.deletedRoutes.orEmpty().toMutableMap()
    val changedRoutes = mutableSetOf<String>()

    for ((id, route) in nextRoutesById) {
        val prev = oldRoutesById[id]
        if (prev == null || prev != route) {
            routeUpdated[id] = maxOf(now, (routeUpdated[id] ?: 0L) + 1L, (deletedRoutes[id] ?: 0L) + 1L)
            deletedRoutes.remove(id)
            changedRoutes.add(id)
        }
    }
    for (id in oldRoutesById.keys) {
        if (id !in nextRoutesById) {
            val ts = maxOf(now, (routeUpdated[id] ?: 0L) + 1L, (deletedRoutes[id] ?: 0L) + 1L)
            routeUpdated.remove(id)
            deletedRoutes[id] = ts
            changedRoutes.add(id)
        }
    }

    val merged = next.copy(
        placeUpdated = placeUpdated.takeIf { it.isNotEmpty() },
        routeUpdated = routeUpdated.takeIf { it.isNotEmpty() },
        deletedPlaces = deletedPlaces.takeIf { it.isNotEmpty() },
        deletedRoutes = deletedRoutes.takeIf { it.isNotEmpty() }
    )
    return TripLibraryDiff(merged, changedPlaces, changedRoutes)
}

internal fun placeToFirestoreMap(library: TripLibrary, syncId: String): Map<String, Any>? {
    val active = library.places.firstOrNull { savedPlaceSyncId(it) == syncId }
    if (active != null) {
        if (!active.lat.isFinite() || !active.lon.isFinite()) return null
        if (active.lat !in -90.0..90.0 || active.lon !in -180.0..180.0) return null
        val lastUpdated = (library.placeUpdated?.get(syncId) ?: 1L).coerceAtLeast(1L)
        return mapOf(
            "schemaVersion" to 1,
            "syncId" to syncId,
            "isDeleted" to false,
            "lastUpdated" to lastUpdated,
            "title" to active.title,
            "subtitle" to active.subtitle,
            "lat" to active.lat,
            "lon" to active.lon
        )
    }
    val deletedAt = library.deletedPlaces?.get(syncId) ?: return null
    return mapOf(
        "schemaVersion" to 1,
        "syncId" to syncId,
        "isDeleted" to true,
        "lastUpdated" to deletedAt.coerceAtLeast(1L)
    )
}

internal fun routeToFirestoreMap(
    library: TripLibrary,
    syncId: String,
    deleteFieldValue: Any
): Map<String, Any>? {
    val active = library.routes.firstOrNull { savedRouteSyncId(it) == syncId }
    if (active != null) {
        if (!isValidCoord(active.start) || !isValidCoord(active.end)) return null
        if (active.via != null && !isValidCoord(active.via)) return null
        if (!active.route.oneWayKm.isFinite() || active.route.oneWayKm <= 0.0) return null
        val fallbackTs = active.savedAt.takeIf { it > 0L } ?: 1L
        val lastUpdated = (library.routeUpdated?.get(syncId) ?: fallbackTs).coerceAtLeast(1L)
        val encodedShape = encodeShape(active.route.geometry)
            .takeIf { it.isNotEmpty() && it.length <= MAX_FIRESTORE_SHAPE_LENGTH }
        val data = mutableMapOf<String, Any>(
            "schemaVersion" to 1,
            "syncId" to syncId,
            "isDeleted" to false,
            "lastUpdated" to lastUpdated,
            "startTitle" to active.start.title,
            "startSubtitle" to active.start.subtitle,
            "startLat" to active.start.lat,
            "startLon" to active.start.lon,
            "endTitle" to active.end.title,
            "endSubtitle" to active.end.subtitle,
            "endLat" to active.end.lat,
            "endLon" to active.end.lon,
            "hasVia" to (active.via != null),
            "vehicleType" to active.vehicleType,
            "avoid" to active.avoid,
            "roundTrip" to active.roundTrip,
            "savedAt" to active.savedAt,
            "oneWayKm" to active.route.oneWayKm,
            "viaCode" to active.route.viaCode,
            "viaLabel" to active.route.viaLabel,
            "isApproximate" to active.route.isApproximate
        )
        if (active.via != null) {
            data["viaTitle"] = active.via.title
            data["viaSubtitle"] = active.via.subtitle
            data["viaLat"] = active.via.lat
            data["viaLon"] = active.via.lon
        } else {
            data["viaTitle"] = deleteFieldValue
            data["viaSubtitle"] = deleteFieldValue
            data["viaLat"] = deleteFieldValue
            data["viaLon"] = deleteFieldValue
        }
        data["durationMinutes"] = active.route.durationMinutes ?: deleteFieldValue
        data["isMotorway"] = active.route.isMotorway ?: deleteFieldValue
        data["hasTolls"] = active.route.hasTolls ?: deleteFieldValue
        data["shape"] = encodedShape ?: deleteFieldValue
        return data
    }
    val deletedAt = library.deletedRoutes?.get(syncId) ?: return null
    return mapOf(
        "schemaVersion" to 1,
        "syncId" to syncId,
        "isDeleted" to true,
        "lastUpdated" to deletedAt.coerceAtLeast(1L)
    )
}

internal fun applyRemotePlaceToLibrary(
    library: TripLibrary,
    syncId: String,
    data: Map<String, Any>,
    lastUpdated: Long
): TripLibrary? {
    if (syncId.isBlank()) return null
    val localUpdated = library.placeUpdated?.get(syncId) ?: 0L
    val localDeleted = library.deletedPlaces?.get(syncId) ?: 0L
    if (lastUpdated <= maxOf(localUpdated, localDeleted) && (localUpdated > 0L || localDeleted > 0L)) {
        return null
    }
    val isDeleted = data["isDeleted"] as? Boolean ?: false
    val placeUpdated = library.placeUpdated.orEmpty().toMutableMap()
    val deletedPlaces = library.deletedPlaces.orEmpty().toMutableMap()
    if (isDeleted) {
        val nextPlaces = library.places.filterNot { savedPlaceSyncId(it) == syncId }
        placeUpdated.remove(syncId)
        deletedPlaces[syncId] = lastUpdated.coerceAtLeast(1L)
        return library.copy(
            places = nextPlaces,
            placeUpdated = placeUpdated.takeIf { it.isNotEmpty() },
            deletedPlaces = deletedPlaces.takeIf { it.isNotEmpty() }
        )
    }
    val lat = (data["lat"] as? Number)?.toDouble() ?: return null
    val lon = (data["lon"] as? Number)?.toDouble() ?: return null
    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    val title = (data["title"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val subtitle = data["subtitle"] as? String ?: ""
    val incoming = PlacePoint(title = title, subtitle = subtitle, lat = lat, lon = lon)
    val canonicalId = savedPlaceSyncId(incoming)
    val nextPlaces = listOf(incoming) + library.places.filterNot {
        val id = savedPlaceSyncId(it)
        id == syncId || id == canonicalId
    }
    placeUpdated[syncId] = lastUpdated.coerceAtLeast(1L)
    if (canonicalId != syncId) placeUpdated[canonicalId] = lastUpdated.coerceAtLeast(1L)
    deletedPlaces.remove(syncId)
    deletedPlaces.remove(canonicalId)
    return library.copy(
        places = nextPlaces,
        placeUpdated = placeUpdated.takeIf { it.isNotEmpty() },
        deletedPlaces = deletedPlaces.takeIf { it.isNotEmpty() }
    )
}

internal fun applyRemoteRouteToLibrary(
    library: TripLibrary,
    syncId: String,
    data: Map<String, Any>,
    lastUpdated: Long
): TripLibrary? {
    if (syncId.isBlank()) return null
    val localUpdated = library.routeUpdated?.get(syncId) ?: 0L
    val localDeleted = library.deletedRoutes?.get(syncId) ?: 0L
    if (lastUpdated <= maxOf(localUpdated, localDeleted) && (localUpdated > 0L || localDeleted > 0L)) {
        return null
    }
    val isDeleted = data["isDeleted"] as? Boolean ?: false
    val routeUpdated = library.routeUpdated.orEmpty().toMutableMap()
    val deletedRoutes = library.deletedRoutes.orEmpty().toMutableMap()
    if (isDeleted) {
        val nextRoutes = library.routes.filterNot { savedRouteSyncId(it) == syncId }
        routeUpdated.remove(syncId)
        deletedRoutes[syncId] = lastUpdated.coerceAtLeast(1L)
        return library.copy(
            routes = nextRoutes,
            routeUpdated = routeUpdated.takeIf { it.isNotEmpty() },
            deletedRoutes = deletedRoutes.takeIf { it.isNotEmpty() }
        )
    }
    val start = decodePoint(data, "start") ?: return null
    val end = decodePoint(data, "end") ?: return null
    val hasVia = data["hasVia"] as? Boolean ?: false
    val via = if (hasVia) decodePoint(data, "via") else null
    if (hasVia && via == null) return null
    val vehicleType = (data["vehicleType"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val oneWayKm = (data["oneWayKm"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    val savedAt = (data["savedAt"] as? Number)?.toLong()?.takeIf { it > 0L } ?: lastUpdated.coerceAtLeast(1L)
    val shape = (data["shape"] as? String)?.takeIf { it.isNotEmpty() }
    val geometry = shape?.let(::decodeShape).orEmpty()
    val route = OfflineRoute(
        start = start,
        end = end,
        via = via,
        vehicleType = vehicleType,
        avoid = data["avoid"] as? Boolean ?: false,
        roundTrip = data["roundTrip"] as? Boolean ?: false,
        route = RouteEstimate(
            oneWayKm = oneWayKm,
            durationMinutes = (data["durationMinutes"] as? Number)?.toInt(),
            viaCode = data["viaCode"] as? String ?: "",
            viaLabel = data["viaLabel"] as? String ?: "",
            isMotorway = data["isMotorway"] as? Boolean,
            isApproximate = data["isApproximate"] as? Boolean ?: false,
            geometry = geometry,
            hasTolls = data["hasTolls"] as? Boolean
        ),
        savedAt = savedAt
    )
    val canonicalId = savedRouteSyncId(route)
    val nextRoutes = listOf(route) + library.routes.filterNot {
        val id = savedRouteSyncId(it)
        id == syncId || id == canonicalId
    }
    routeUpdated[syncId] = lastUpdated.coerceAtLeast(1L)
    if (canonicalId != syncId) routeUpdated[canonicalId] = lastUpdated.coerceAtLeast(1L)
    deletedRoutes.remove(syncId)
    deletedRoutes.remove(canonicalId)
    return library.copy(
        routes = nextRoutes,
        routeUpdated = routeUpdated.takeIf { it.isNotEmpty() },
        deletedRoutes = deletedRoutes.takeIf { it.isNotEmpty() }
    )
}

internal fun removeRemotePlaceFromLibrary(library: TripLibrary, syncId: String): TripLibrary? {
    val nextPlaces = library.places.filterNot { savedPlaceSyncId(it) == syncId }
    val hasMeta = library.placeUpdated?.containsKey(syncId) == true || library.deletedPlaces?.containsKey(syncId) == true
    if (nextPlaces.size == library.places.size && !hasMeta) return null
    val placeUpdated = library.placeUpdated?.minus(syncId)?.takeIf { it.isNotEmpty() }
    val deletedPlaces = library.deletedPlaces?.minus(syncId)?.takeIf { it.isNotEmpty() }
    return library.copy(places = nextPlaces, placeUpdated = placeUpdated, deletedPlaces = deletedPlaces)
}

internal fun removeRemoteRouteFromLibrary(library: TripLibrary, syncId: String): TripLibrary? {
    val nextRoutes = library.routes.filterNot { savedRouteSyncId(it) == syncId }
    val hasMeta = library.routeUpdated?.containsKey(syncId) == true || library.deletedRoutes?.containsKey(syncId) == true
    if (nextRoutes.size == library.routes.size && !hasMeta) return null
    val routeUpdated = library.routeUpdated?.minus(syncId)?.takeIf { it.isNotEmpty() }
    val deletedRoutes = library.deletedRoutes?.minus(syncId)?.takeIf { it.isNotEmpty() }
    return library.copy(routes = nextRoutes, routeUpdated = routeUpdated, deletedRoutes = deletedRoutes)
}

private fun isValidCoord(point: PlacePoint): Boolean =
    point.lat.isFinite() && point.lon.isFinite() &&
        point.lat in -90.0..90.0 && point.lon in -180.0..180.0

private fun decodePoint(data: Map<String, Any>, prefix: String): PlacePoint? {
    val lat = (data["${prefix}Lat"] as? Number)?.toDouble() ?: return null
    val lon = (data["${prefix}Lon"] as? Number)?.toDouble() ?: return null
    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    val title = (data["${prefix}Title"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val subtitle = data["${prefix}Subtitle"] as? String ?: ""
    return PlacePoint(title = title, subtitle = subtitle, lat = lat, lon = lon)
}

internal fun enqueueTripLibrarySync(context: Context, collection: String, syncId: String) {
    if (FirebaseAuth.getInstance().currentUser?.uid == null) return
    val workManager = WorkManager.getInstance(context.applicationContext)
    val workData = workDataOf("collection" to collection, "syncId" to syncId)
    val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    val request = OneTimeWorkRequestBuilder<SyncWorker>()
        .setConstraints(constraints)
        .setInputData(workData)
        .build()
    workManager.enqueueUniqueWork(
        "sync_${collection}_${syncId}",
        ExistingWorkPolicy.REPLACE,
        request
    )
}
