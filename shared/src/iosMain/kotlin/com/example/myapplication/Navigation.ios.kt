package com.example.myapplication

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.useContents
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.Foundation.NSMakeRange
import platform.MapKit.MKDirections
import platform.MapKit.MKDirectionsRequest
import platform.MapKit.MKDirectionsTransportTypeAutomobile
import platform.MapKit.MKLocalSearch
import platform.MapKit.MKLocalSearchRequest
import platform.MapKit.MKMapItem
import platform.MapKit.MKPlacemark
import platform.MapKit.MKPolyline
import platform.MapKit.MKRoute
import platform.MapKit.MKRouteStep
import platform.MapKit.setRequestsAlternateRoutes
import platform.MapKit.setTransportType
import kotlin.coroutines.resume

/**
 * MapKit keeps route/search objects alive only while they are referenced. The
 * completion handlers run asynchronously, so hold on to each request until it
 * finishes.
 */
private val retainedDirections = mutableSetOf<MKDirections>()
private val retainedSearches = mutableSetOf<MKLocalSearch>()

/**
 * iOS destination search and routing use MapKit, which works without an API
 * key on devices signed in to iCloud.
 */
@OptIn(ExperimentalForeignApi::class)
actual suspend fun searchNavPlaces(query: String): List<NavPlace> =
    suspendCancellableCoroutine { continuation ->
        val request = MKLocalSearchRequest().apply { naturalLanguageQuery = query }
        val search = MKLocalSearch(request = request)
        retainedSearches += search
        search.startWithCompletionHandler { response, error ->
            retainedSearches -= search
            if (error != null || response == null) {
                if (continuation.isActive) continuation.resume(emptyList())
                return@startWithCompletionHandler
            }
            val places = response.mapItems.orEmpty().mapNotNull { element ->
                val item = element as? MKMapItem ?: return@mapNotNull null
                val placemark = item.placemark
                val coordinate = placemark.coordinate
                val latitude = coordinate.useContents { latitude }
                val longitude = coordinate.useContents { longitude }
                val detail = listOfNotNull(
                    placemark.thoroughfare?.takeIf { it.isNotBlank() },
                    placemark.locality?.takeIf { it.isNotBlank() },
                    placemark.administrativeArea?.takeIf { it.isNotBlank() },
                    placemark.country?.takeIf { it.isNotBlank() },
                ).joinToString(", ")
                NavPlace(
                    name = item.name ?: detail.ifBlank { "Destination" },
                    address = detail,
                    point = GeoPoint(latitude, longitude),
                )
            }
            if (continuation.isActive) continuation.resume(places)
        }
    }

@OptIn(ExperimentalForeignApi::class)
actual suspend fun planNavRoute(
    origin: GeoPoint,
    destination: NavPlace,
): NavRoute? = suspendCancellableCoroutine { continuation ->
    val request = MKDirectionsRequest().apply {
        source = navMapItem(origin)
        this.destination = navMapItem(destination.point)
        setTransportType(MKDirectionsTransportTypeAutomobile)
        setRequestsAlternateRoutes(false)
    }
    val directions = MKDirections(request = request)
    retainedDirections += directions
    directions.calculateDirectionsWithCompletionHandler { response, error ->
        retainedDirections -= directions
        val route = if (error == null) response?.routes?.firstOrNull() as? MKRoute else null
        val navRoute = route?.let { buildNavRoute(it, destination.name) }
        if (continuation.isActive) continuation.resume(navRoute)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun navMapItem(point: GeoPoint): MKMapItem {
    val coordinate = CLLocationCoordinate2DMake(point.latitude, point.longitude)
    return MKMapItem(placemark = MKPlacemark(coordinate = coordinate, addressDictionary = null))
}

@OptIn(ExperimentalForeignApi::class)
private fun buildNavRoute(route: MKRoute, destinationName: String): NavRoute? {
    val steps = route.steps.orEmpty().mapNotNull { it as? MKRouteStep }
    if (steps.isEmpty()) return null

    val maneuvers = mutableListOf<NavManeuver>()
    val geometry = mutableListOf<GeoPoint>()
    var along = 0.0

    steps.forEachIndexed { index, step ->
        val points = step.polyline.coordinates()
        points.forEach { point ->
            if (geometry.lastOrNull() != point) geometry += point
        }
        val start = points.firstOrNull() ?: maneuvers.lastOrNull()?.location
        if (start != null) {
            // ObjC may return nil even though the Kotlin binding is non-null.
            val rawInstruction: String? = step.instructions
            val instruction = rawInstruction.orEmpty().ifBlank {
                if (index == 0) "Start navigation" else "Continue straight"
            }
            val type = if (index == 0) {
                ManeuverType.DEPART
            } else {
                maneuverTypeFromInstruction(instruction)
            }
            maneuvers += NavManeuver(
                instruction = instruction,
                roadName = "",
                type = type,
                distanceFromStartMeters = along,
                location = start,
            )
        }
        along += step.distance
    }

    if (geometry.isEmpty() || maneuvers.isEmpty()) return null

    return NavRoute(
        maneuvers = maneuvers,
        geometry = geometry,
        distanceMeters = route.distance,
        durationSeconds = route.expectedTravelTime,
        destinationName = destinationName,
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun MKPolyline.coordinates(): List<GeoPoint> {
    val count = pointCount.toInt()
    if (count <= 0) return emptyList()
    return memScoped {
        val buffer = allocArray<CLLocationCoordinate2D>(count)
        getCoordinates(buffer, NSMakeRange(0uL, count.toULong()))
        (0 until count).map { index ->
            GeoPoint(buffer[index].latitude, buffer[index].longitude)
        }
    }
}
