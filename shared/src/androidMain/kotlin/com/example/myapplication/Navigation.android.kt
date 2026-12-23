package com.example.myapplication

import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Android destination search uses the platform geocoder, so no API key is
 * needed. Routing uses the public OSRM demo server; swap [OSRM_BASE_URL] for
 * your own OSRM/Valhalla instance or a keyed provider for production traffic.
 */
actual suspend fun searchNavPlaces(query: String): List<NavPlace> = withContext(Dispatchers.IO) {
    val context = androidAppContext() ?: return@withContext emptyList()
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return@withContext emptyList()
    try {
        @Suppress("DEPRECATION")
        val addresses = Geocoder(context, Locale.getDefault()).getFromLocationName(trimmed, 8)
        addresses.orEmpty().map { address ->
            NavPlace(
                name = address.featureName ?: address.getAddressLine(0) ?: trimmed,
                address = address.getAddressLine(0) ?: "",
                point = GeoPoint(address.latitude, address.longitude),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

actual suspend fun planNavRoute(
    origin: GeoPoint,
    destination: NavPlace,
): NavRoute? = withContext(Dispatchers.IO) {
    try {
        fetchOsrmRoute(origin, destination)
    } catch (_: Exception) {
        null
    }
}

private const val OSRM_BASE_URL = "https://router.project-osrm.org"

private fun fetchOsrmRoute(origin: GeoPoint, destination: NavPlace): NavRoute? {
    val coordinates = buildString {
        append(formatCoordinate(origin.longitude))
        append(',')
        append(formatCoordinate(origin.latitude))
        append(';')
        append(formatCoordinate(destination.point.longitude))
        append(',')
        append(formatCoordinate(destination.point.latitude))
    }
    val url = buildString {
        append(OSRM_BASE_URL)
        append("/route/v1/driving/")
        append(coordinates)
        append("?overview=full&geometries=geojson&steps=true&alternatives=false")
    }

    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", "HeadsUpDisplay/1.0 (Android)")
    }
    try {
        if (connection.responseCode !in 200..299) return null
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        return parseOsrmRoute(JSONObject(body), destination.name)
    } finally {
        connection.disconnect()
    }
}

private fun formatCoordinate(value: Double): String = String.format(Locale.US, "%.6f", value)

private fun parseOsrmRoute(root: JSONObject, destinationName: String): NavRoute? {
    val route = root.optJSONArray("routes")?.optJSONObject(0) ?: return null
    val geometry = route.optJSONObject("geometry")
        ?.optJSONArray("coordinates")
        ?.toGeoPoints()
        .orEmpty()

    val steps = route.optJSONArray("legs")
        ?.optJSONObject(0)
        ?.optJSONArray("steps")

    val maneuvers = mutableListOf<NavManeuver>()
    var along = 0.0
    if (steps != null) {
        for (index in 0 until steps.length()) {
            val step = steps.optJSONObject(index) ?: continue
            val maneuver = step.optJSONObject("maneuver")
            val type = maneuverTypeFromOsrm(
                type = maneuver?.optString("type"),
                modifier = maneuver?.optString("modifier"),
            )
            val roadName = step.optString("name")
            val point = step.optJSONObject("geometry")
                ?.optJSONArray("coordinates")
                ?.optJSONArray(0)
                ?.let { coordinate ->
                    GeoPoint(coordinate.optDouble(1), coordinate.optDouble(0))
                }
                ?: geometry.firstOrNull()
                ?: continue

            maneuvers += NavManeuver(
                instruction = describeManeuver(type, roadName),
                roadName = roadName,
                type = type,
                distanceFromStartMeters = along,
                location = point,
            )
            along += step.optDouble("distance", 0.0)
        }
    }

    val distance = route.optDouble("distance", along)
    val duration = route.optDouble("duration", 0.0)
    if (geometry.isEmpty() || maneuvers.isEmpty()) return null

    return NavRoute(
        maneuvers = maneuvers,
        geometry = geometry,
        distanceMeters = distance,
        durationSeconds = duration,
        destinationName = destinationName,
    )
}

private fun JSONArray.toGeoPoints(): List<GeoPoint> = buildList {
    for (index in 0 until length()) {
        val coordinate = optJSONArray(index) ?: continue
        add(GeoPoint(latitude = coordinate.optDouble(1), longitude = coordinate.optDouble(0)))
    }
}
