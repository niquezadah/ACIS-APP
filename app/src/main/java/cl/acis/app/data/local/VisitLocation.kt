package cl.acis.app.data.local

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface VisitLocation {
    data class Found(val latitude: Double, val longitude: Double, val accuracy: Float) : VisitLocation
    data object Disabled : VisitLocation
    data object TimedOut : VisitLocation
}

@SuppressLint("MissingPermission")
internal suspend fun readVisitLocation(context: Context): VisitLocation {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val precise = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val provider = if (precise && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        LocationManager.GPS_PROVIDER
    } else LocationManager.NETWORK_PROVIDER
    if (!manager.isProviderEnabled(provider)) return VisitLocation.Disabled

    return withTimeoutOrNull(20_000) {
        suspendCancellableCoroutine<VisitLocation.Found> { continuation ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    manager.removeUpdates(this)
                    if (continuation.isActive) {
                        continuation.resume(VisitLocation.Found(location.latitude, location.longitude, location.accuracy))
                    }
                }

                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit

                @Deprecated("Solo se usa en versiones antiguas de Android")
                override fun onStatusChanged(provider: String, status: Int, extras: Bundle?) = Unit
            }
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
        }
    } ?: VisitLocation.TimedOut
}
