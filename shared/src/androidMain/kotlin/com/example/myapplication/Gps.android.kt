package com.example.myapplication

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper

private var appContext: Context? = null

/** Called from the Android entry point so the shared code can reach LocationManager. */
fun initAndroidGps(context: Context) {
    appContext = context.applicationContext
}

/** Application context shared with other Android implementations (geocoding, routing). */
internal fun androidAppContext(): Context? = appContext

private class AndroidGpsSpeedSource(private val context: Context?) : GpsSpeedSource {

    private var locationManager: LocationManager? = null
    private var callback: ((GpsReading) -> Unit)? = null

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val speed = if (location.hasSpeed()) location.speed.toDouble() else null
            val heading = if (location.hasBearing()) location.bearing.toDouble() else null
            callback?.invoke(
                GpsReading(
                    speedMetersPerSecond = speed,
                    headingDegrees = heading,
                    status = GpsStatus.READY,
                    latitude = location.latitude,
                    longitude = location.longitude,
                ),
            )
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun start(onReading: (GpsReading) -> Unit) {
        callback = onReading

        val ctx = context ?: run {
            onReading(GpsReading(null, null, GpsStatus.UNAVAILABLE))
            return
        }

        val fineGranted =
            ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted =
            ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            onReading(GpsReading(null, null, GpsStatus.PERMISSION_DENIED))
            return
        }

        val manager = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: run {
            onReading(GpsReading(null, null, GpsStatus.UNAVAILABLE))
            return
        }
        locationManager = manager

        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        } ?: run {
            onReading(GpsReading(null, null, GpsStatus.UNAVAILABLE))
            return
        }

        onReading(GpsReading(null, null, GpsStatus.SEARCHING))
        try {
            manager.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
            manager.getLastKnownLocation(provider)?.let(listener::onLocationChanged)
        } catch (_: SecurityException) {
            onReading(GpsReading(null, null, GpsStatus.PERMISSION_DENIED))
        }
    }

    override fun stop() {
        locationManager?.removeUpdates(listener)
        locationManager = null
        callback = null
    }
}

actual fun createGpsSpeedSource(): GpsSpeedSource = AndroidGpsSpeedSource(appContext)
