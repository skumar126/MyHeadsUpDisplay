package com.example.myapplication

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLActivityTypeAutomotiveNavigation
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyBestForNavigation
import platform.Foundation.NSError
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
private class LocationDelegate(
    private val onReading: (GpsReading) -> Unit,
) : NSObject(), CLLocationManagerDelegateProtocol {

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        val location = didUpdateLocations.lastOrNull() as? CLLocation ?: return
        onReading(
            GpsReading(
                speedMetersPerSecond = if (location.speed >= 0.0) location.speed else null,
                headingDegrees = if (location.course >= 0.0) location.course else null,
                status = GpsStatus.READY,
                latitude = location.coordinate.useContents { latitude },
                longitude = location.coordinate.useContents { longitude },
            ),
        )
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        onReading(GpsReading(null, null, GpsStatus.UNAVAILABLE))
    }

    override fun locationManager(manager: CLLocationManager, didChangeAuthorizationStatus: CLAuthorizationStatus) {
        applyAuthorization(manager, didChangeAuthorizationStatus)
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        applyAuthorization(manager, manager.authorizationStatus)
    }

    private fun applyAuthorization(manager: CLLocationManager, status: CLAuthorizationStatus) {
        when (status) {
            kCLAuthorizationStatusAuthorizedWhenInUse,
            kCLAuthorizationStatusAuthorizedAlways -> {
                onReading(GpsReading(null, null, GpsStatus.SEARCHING))
                manager.startUpdatingLocation()
            }
            kCLAuthorizationStatusDenied,
            kCLAuthorizationStatusRestricted ->
                onReading(GpsReading(null, null, GpsStatus.PERMISSION_DENIED))
            else -> Unit
        }
    }
}

private class IosGpsSpeedSource : GpsSpeedSource {

    private var manager: CLLocationManager? = null
    private var delegate: LocationDelegate? = null

    override fun start(onReading: (GpsReading) -> Unit) {
        val manager = CLLocationManager()
        val delegate = LocationDelegate(onReading)
        manager.delegate = delegate
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.distanceFilter = 0.0
        manager.activityType = CLActivityTypeAutomotiveNavigation
        this.manager = manager
        this.delegate = delegate

        when (manager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse,
            kCLAuthorizationStatusAuthorizedAlways -> {
                onReading(GpsReading(null, null, GpsStatus.SEARCHING))
                manager.startUpdatingLocation()
            }
            kCLAuthorizationStatusNotDetermined -> manager.requestWhenInUseAuthorization()
            else -> onReading(GpsReading(null, null, GpsStatus.PERMISSION_DENIED))
        }
    }

    override fun stop() {
        manager?.stopUpdatingLocation()
        manager?.delegate = null
        manager = null
        delegate = null
    }
}

actual fun createGpsSpeedSource(): GpsSpeedSource = IosGpsSpeedSource()
