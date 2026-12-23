package com.example.myapplication

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A WGS-84 coordinate. */
data class GeoPoint(val latitude: Double, val longitude: Double)

/** Kind of driving maneuver, used to pick the arrow shown on the HUD. */
enum class ManeuverType {
    DEPART,
    STRAIGHT,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    UTURN,
    ROUNDABOUT,
    MERGE,
    RAMP,
    ARRIVE,
    UNKNOWN,
}

/**
 * One maneuver on a route. [distanceFromStartMeters] is the distance along the
 * route at which the maneuver must be performed, so guidance only needs the
 * driver's progress along the geometry to know what comes next.
 */
data class NavManeuver(
    val instruction: String,
    val roadName: String,
    val type: ManeuverType,
    val distanceFromStartMeters: Double,
    val location: GeoPoint,
)

/** A planned driving route. */
data class NavRoute(
    val maneuvers: List<NavManeuver>,
    val geometry: List<GeoPoint>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val destinationName: String,
)

/** What the HUD should display right now. */
data class NavigationGuidance(
    val instruction: String,
    val roadName: String,
    val maneuver: ManeuverType,
    val distanceToManeuverMeters: Double,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    val stepIndex: Int,
    val arrived: Boolean,
    val offRoute: Boolean,
)

/** A destination picked from a place search. */
data class NavPlace(
    val name: String,
    val address: String,
    val point: GeoPoint,
)

/** Search for destinations. Returns an empty list when nothing is found. */
expect suspend fun searchNavPlaces(query: String): List<NavPlace>

/** Plan a driving route between [origin] and [destination]. */
expect suspend fun planNavRoute(origin: GeoPoint, destination: NavPlace): NavRoute?

/* --------------------------- guidance calculation -------------------------- */

private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val METERS_PER_DEGREE_LATITUDE = 111_194.9

/** Great-circle distance in meters between two points. */
fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
    val dLat = (b.latitude - a.latitude) * PI / 180.0
    val dLon = (b.longitude - a.longitude) * PI / 180.0
    val lat1 = a.latitude * PI / 180.0
    val lat2 = b.latitude * PI / 180.0
    val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
    return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(h)))
}

/**
 * Tracks a driver along a [NavRoute]. Feed it GPS fixes; it returns the next
 * maneuver, the distance left before it and the arrival/off-route state.
 */
class RouteProgress(private val route: NavRoute) {

    private val geometry: List<GeoPoint> = route.geometry.ifEmpty {
        route.maneuvers.map { it.location }
    }

    private val cumulative: DoubleArray = DoubleArray(geometry.size)

    private val totalDistance: Double

    private var lastAlongMeters: Double = 0.0

    init {
        for (index in 1 until geometry.size) {
            cumulative[index] =
                cumulative[index - 1] + distanceMeters(geometry[index - 1], geometry[index])
        }
        totalDistance = cumulative.lastOrNull() ?: 0.0
    }

    /** Distance travelled along the route for [position], plus its offset from the line. */
    private fun project(position: GeoPoint): Pair<Double, Double> {
        if (geometry.size == 1) {
            return 0.0 to distanceMeters(position, geometry.first())
        }
        val metersPerDegreeLongitude = 111_320.0 * cos(position.latitude * PI / 180.0)
        var bestAlong = 0.0
        var bestOffset = Double.MAX_VALUE

        for (index in 0 until geometry.size - 1) {
            val a = geometry[index]
            val b = geometry[index + 1]
            val ax = (a.longitude - position.longitude) * metersPerDegreeLongitude
            val ay = (a.latitude - position.latitude) * METERS_PER_DEGREE_LATITUDE
            val bx = (b.longitude - position.longitude) * metersPerDegreeLongitude
            val by = (b.latitude - position.latitude) * METERS_PER_DEGREE_LATITUDE
            val abx = bx - ax
            val aby = by - ay
            val lengthSquared = abx * abx + aby * aby
            val t = if (lengthSquared <= 1e-9) {
                0.0
            } else {
                ((-ax * abx - ay * aby) / lengthSquared).coerceIn(0.0, 1.0)
            }
            val cx = ax + abx * t
            val cy = ay + aby * t
            val offset = hypot(cx, cy)
            if (offset < bestOffset) {
                bestOffset = offset
                val segmentLength = cumulative[index + 1] - cumulative[index]
                bestAlong = cumulative[index] + segmentLength * t
            }
        }
        return bestAlong to bestOffset
    }

    /** Guidance for the current [position]. Safe to call repeatedly. */
    fun update(position: GeoPoint): NavigationGuidance {
        val (rawAlong, offset) = project(position)

        // Ignore small backwards jumps caused by GPS noise, but still allow
        // the driver to reverse a little (e.g. after a missed turn).
        val along = maxOf(rawAlong, lastAlongMeters - 30.0).coerceIn(0.0, totalDistance)
        lastAlongMeters = along

        val target = route.maneuvers.firstOrNull { it.distanceFromStartMeters > along + 5.0 }
        val remaining = (totalDistance - along).coerceAtLeast(0.0)
        val arrived = target == null ||
            (target.type == ManeuverType.ARRIVE && target.distanceFromStartMeters - along <= 25.0) ||
            remaining <= 20.0

        val next = target ?: route.maneuvers.lastOrNull()
        val distanceToManeuver =
            (next?.distanceFromStartMeters?.minus(along) ?: 0.0).coerceAtLeast(0.0)
        val fraction = if (totalDistance > 0.0) remaining / totalDistance else 0.0

        return NavigationGuidance(
            instruction = when {
                next == null -> "Continue"
                arrived -> "Arrive at ${route.destinationName}"
                else -> next.instruction
            },
            roadName = next?.roadName.orEmpty(),
            maneuver = when {
                next == null -> ManeuverType.UNKNOWN
                arrived -> ManeuverType.ARRIVE
                else -> next.type
            },
            distanceToManeuverMeters = if (arrived) 0.0 else distanceToManeuver,
            remainingMeters = remaining,
            remainingSeconds = route.durationSeconds * fraction,
            stepIndex = if (next == null) -1 else route.maneuvers.indexOf(next),
            arrived = arrived,
            offRoute = offset > 70.0,
        )
    }
}

/* ------------------------------- manoeuvres ------------------------------- */

/** Maps an OSRM `maneuver.type` / `maneuver.modifier` pair to a [ManeuverType]. */
fun maneuverTypeFromOsrm(type: String?, modifier: String?): ManeuverType {
    val normalizedType = type.orEmpty().lowercase()
    val normalizedModifier = modifier.orEmpty().lowercase()
    return when (normalizedType) {
        "depart" -> ManeuverType.DEPART
        "arrive" -> ManeuverType.ARRIVE
        "roundabout", "rotary", "roundabout turn" -> ManeuverType.ROUNDABOUT
        "merge" -> ManeuverType.MERGE
        "on ramp", "off ramp" -> ManeuverType.RAMP
        "fork", "end of road", "continue", "new name", "turn", "use lane" ->
            maneuverFromModifier(normalizedModifier)
        else -> maneuverFromModifier(normalizedModifier)
    }
}

/** Maps an Apple Maps style instruction ("Turn right onto ...") to a [ManeuverType]. */
fun maneuverTypeFromInstruction(instruction: String): ManeuverType {
    val text = instruction.lowercase()
    return when {
        text.startsWith("arrive") || "destination" in text -> ManeuverType.ARRIVE
        "u-turn" in text || "uturn" in text || "u turn" in text -> ManeuverType.UTURN
        "roundabout" in text || "rotary" in text -> ManeuverType.ROUNDABOUT
        "merge" in text -> ManeuverType.MERGE
        "ramp" in text -> ManeuverType.RAMP
        "slight left" in text || "keep left" in text -> ManeuverType.SLIGHT_LEFT
        "slight right" in text || "keep right" in text -> ManeuverType.SLIGHT_RIGHT
        "sharp left" in text -> ManeuverType.SHARP_LEFT
        "sharp right" in text -> ManeuverType.SHARP_RIGHT
        "turn left" in text || "left onto" in text -> ManeuverType.LEFT
        "turn right" in text || "right onto" in text -> ManeuverType.RIGHT
        "head " in text || "continue" in text || "depart" in text -> ManeuverType.STRAIGHT
        else -> ManeuverType.STRAIGHT
    }
}

private fun maneuverFromModifier(modifier: String): ManeuverType = when (modifier) {
    "uturn", "u-turn", "u turn" -> ManeuverType.UTURN
    "sharp left" -> ManeuverType.SHARP_LEFT
    "left" -> ManeuverType.LEFT
    "slight left" -> ManeuverType.SLIGHT_LEFT
    "sharp right" -> ManeuverType.SHARP_RIGHT
    "right" -> ManeuverType.RIGHT
    "slight right" -> ManeuverType.SLIGHT_RIGHT
    "straight" -> ManeuverType.STRAIGHT
    else -> ManeuverType.STRAIGHT
}

/** Builds a readable instruction for providers that only expose a maneuver type. */
fun describeManeuver(type: ManeuverType, roadName: String): String {
    val road = roadName.trim()
    val suffix = road.takeIf { it.isNotEmpty() }?.let { " onto $it" } ?: ""
    return when (type) {
        ManeuverType.DEPART -> if (road.isEmpty()) "Start navigation" else "Head out on $road"
        ManeuverType.STRAIGHT -> if (road.isEmpty()) "Continue straight" else "Continue on $road"
        ManeuverType.SLIGHT_LEFT -> "Keep left$suffix"
        ManeuverType.LEFT -> "Turn left$suffix"
        ManeuverType.SHARP_LEFT -> "Sharp left$suffix"
        ManeuverType.SLIGHT_RIGHT -> "Keep right$suffix"
        ManeuverType.RIGHT -> "Turn right$suffix"
        ManeuverType.SHARP_RIGHT -> "Sharp right$suffix"
        ManeuverType.UTURN -> "Make a U-turn"
        ManeuverType.ROUNDABOUT -> "Take the roundabout$suffix"
        ManeuverType.MERGE -> "Merge$suffix"
        ManeuverType.RAMP -> "Take the ramp$suffix"
        ManeuverType.ARRIVE -> "Arrive at destination"
        ManeuverType.UNKNOWN -> "Continue$suffix"
    }
}

/* ------------------------------- formatting ------------------------------- */

/** Rounds for navigation distances, e.g. "350 m", "1.2 km", "0.4 mi". */
fun formatNavDistance(meters: Double, imperial: Boolean): String {
    if (meters.isNaN() || meters < 0.0) return ""
    return if (imperial) {
        val feet = meters * 3.28084
        if (feet < 1000.0) {
            val rounded = if (feet < 100.0) feet.roundToInt() else (feet / 10).roundToInt() * 10
            "$rounded ft"
        } else {
            "${oneDecimal(meters / 1609.344)} mi"
        }
    } else {
        if (meters < 1000.0) {
            val rounded = if (meters < 100.0) meters.roundToInt() else (meters / 10).roundToInt() * 10
            "$rounded m"
        } else {
            "${oneDecimal(meters / 1000.0)} km"
        }
    }
}

/** Rounds a duration, e.g. "8 min" or "1 h 12 min". */
fun formatNavDuration(seconds: Double): String {
    val minutes = ceil(seconds / 60.0).toInt().coerceAtLeast(0)
    return when {
        minutes >= 60 -> {
            val hours = minutes / 60
            val rest = minutes % 60
            if (rest == 0) "$hours h" else "$hours h $rest min"
        }
        minutes <= 1 -> "1 min"
        else -> "$minutes min"
    }
}

private fun oneDecimal(value: Double): String {
    val tenths = (value * 10).roundToInt()
    return "${tenths / 10}.${tenths % 10}"
}
