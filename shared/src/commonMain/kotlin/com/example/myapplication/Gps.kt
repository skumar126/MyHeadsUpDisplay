package com.example.myapplication

/** State of the platform location feed. */
enum class GpsStatus {
    SEARCHING,
    READY,
    PERMISSION_DENIED,
    UNAVAILABLE,
}

/** One reading from the device's GPS. Values are null when the fix lacks them. */
data class GpsReading(
    val speedMetersPerSecond: Double?,
    val headingDegrees: Double?,
    val status: GpsStatus,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/** Streams location-based speed/heading updates. Callbacks arrive on the main thread. */
interface GpsSpeedSource {
    fun start(onReading: (GpsReading) -> Unit)
    fun stop()
}

expect fun createGpsSpeedSource(): GpsSpeedSource
