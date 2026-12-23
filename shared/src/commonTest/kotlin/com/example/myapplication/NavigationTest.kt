package com.example.myapplication

import kotlin.math.PI
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationTest {

    private val baseLatitude = 12.97
    private val baseLongitude = 77.59

    /** A point [meters] north of the base coordinate. */
    private fun pointAt(meters: Double): GeoPoint =
        GeoPoint(baseLatitude + meters / 111_194.9, baseLongitude)

    /** 900 m straight route with turns at 300 m and 600 m. */
    private fun straightRoute(): NavRoute = NavRoute(
        maneuvers = listOf(
            NavManeuver("Start navigation", "", ManeuverType.DEPART, 0.0, pointAt(0.0)),
            NavManeuver("Turn right onto A Road", "A Road", ManeuverType.RIGHT, 300.0, pointAt(300.0)),
            NavManeuver("Turn left onto B Road", "B Road", ManeuverType.LEFT, 600.0, pointAt(600.0)),
            NavManeuver("Arrive at destination", "", ManeuverType.ARRIVE, 900.0, pointAt(900.0)),
        ),
        geometry = (0..100).map { pointAt(it * 9.0) },
        distanceMeters = 900.0,
        durationSeconds = 180.0,
        destinationName = "Test destination",
    )

    @Test
    fun pointsAtTheNextManeuver() {
        val guidance = RouteProgress(straightRoute()).update(pointAt(0.0))

        assertEquals(ManeuverType.RIGHT, guidance.maneuver)
        assertEquals("Turn right onto A Road", guidance.instruction)
        assertTrue(guidance.distanceToManeuverMeters in 290.0..310.0)
        assertFalse(guidance.arrived)
        assertFalse(guidance.offRoute)
    }

    @Test
    fun advancesPastCompletedManeuvers() {
        val progress = RouteProgress(straightRoute())
        progress.update(pointAt(320.0))
        val guidance = progress.update(pointAt(330.0))

        assertEquals(ManeuverType.LEFT, guidance.maneuver)
        assertTrue(guidance.distanceToManeuverMeters in 260.0..280.0)
    }

    @Test
    fun detectsArrivalNearTheEnd() {
        val guidance = RouteProgress(straightRoute()).update(pointAt(885.0))

        assertTrue(guidance.arrived)
        assertEquals(ManeuverType.ARRIVE, guidance.maneuver)
        assertTrue(guidance.instruction.startsWith("Arrive at"))
    }

    @Test
    fun flagsWhenTheDriverLeavesTheRoute() {
        val longitudeOffset = 150.0 / (111_320.0 * cos(baseLatitude * PI / 180.0))
        val position = GeoPoint(pointAt(450.0).latitude, baseLongitude + longitudeOffset)

        val guidance = RouteProgress(straightRoute()).update(position)

        assertTrue(guidance.offRoute)
        assertTrue(guidance.distanceToManeuverMeters in 140.0..160.0)
    }

    @Test
    fun ignoresSmallBackwardsJumps() {
        val progress = RouteProgress(straightRoute())
        progress.update(pointAt(500.0))
        val guidance = progress.update(pointAt(400.0))

        // Progress is clamped to at most 30 m of backwards movement, so the
        // turn at 600 m stays roughly 130 m away instead of jumping to 200 m.
        assertTrue(guidance.distanceToManeuverMeters in 125.0..135.0)
    }

    @Test
    fun formatsMetricAndImperialDistances() {
        assertEquals("350 m", formatNavDistance(350.0, imperial = false))
        assertEquals("1.2 km", formatNavDistance(1_234.0, imperial = false))
        assertEquals("330 ft", formatNavDistance(100.0, imperial = true))
        assertEquals("1.0 mi", formatNavDistance(1_609.344, imperial = true))
    }

    @Test
    fun formatsDurations() {
        assertEquals("1 min", formatNavDuration(30.0))
        assertEquals("2 min", formatNavDuration(90.0))
        assertEquals("1 h", formatNavDuration(3_600.0))
        assertEquals("1 h 15 min", formatNavDuration(4_500.0))
    }

    @Test
    fun mapsOsrmManeuvers() {
        assertEquals(ManeuverType.LEFT, maneuverTypeFromOsrm("turn", "left"))
        assertEquals(ManeuverType.SLIGHT_RIGHT, maneuverTypeFromOsrm("turn", "slight right"))
        assertEquals(ManeuverType.SHARP_LEFT, maneuverTypeFromOsrm("turn", "sharp left"))
        assertEquals(ManeuverType.ROUNDABOUT, maneuverTypeFromOsrm("roundabout", null))
        assertEquals(ManeuverType.ARRIVE, maneuverTypeFromOsrm("arrive", null))
        assertEquals(ManeuverType.DEPART, maneuverTypeFromOsrm("depart", null))
        assertEquals(ManeuverType.MERGE, maneuverTypeFromOsrm("merge", null))
        assertEquals(ManeuverType.RAMP, maneuverTypeFromOsrm("off ramp", null))
        assertEquals(ManeuverType.UTURN, maneuverTypeFromOsrm("continue", "uturn"))
    }

    @Test
    fun mapsAppleStyleInstructions() {
        assertEquals(ManeuverType.RIGHT, maneuverTypeFromInstruction("Turn right onto MG Road"))
        assertEquals(ManeuverType.LEFT, maneuverTypeFromInstruction("Turn left onto 5th Avenue"))
        assertEquals(ManeuverType.SLIGHT_LEFT, maneuverTypeFromInstruction("Slight left onto Broadway"))
        assertEquals(ManeuverType.UTURN, maneuverTypeFromInstruction("Make a U-turn"))
        assertEquals(ManeuverType.ROUNDABOUT, maneuverTypeFromInstruction("At the roundabout, take the 2nd exit"))
        assertEquals(ManeuverType.ARRIVE, maneuverTypeFromInstruction("Arrive at destination"))
    }

    @Test
    fun describesManeuversWithRoadNames() {
        assertEquals("Turn right onto Main Street", describeManeuver(ManeuverType.RIGHT, "Main Street"))
        assertEquals("Turn left", describeManeuver(ManeuverType.LEFT, ""))
        assertEquals("Arrive at destination", describeManeuver(ManeuverType.ARRIVE, "Somewhere"))
    }
}
