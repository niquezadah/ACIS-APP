package cl.acis.app.data.local

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

internal data class AddressCoordinates(val latitude: Double, val longitude: Double)

internal suspend fun locateAddress(context: Context, address: String): AddressCoordinates? {
    if (address.isBlank() || !Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.forLanguageTag("es-CL"))
    val query = if (address.contains(Regex("\\bChile\\b", RegexOption.IGNORE_CASE))) address else "$address, Chile"
    return withTimeoutOrNull(8_000L) {
        val results = try {
            requestAddresses(geocoder, query)
        } catch (_: IOException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
        results.firstNotNullOfOrNull { match ->
            if (match.countryCode == "CL" && match.hasLatitude() && match.hasLongitude()) {
                AddressCoordinates(match.latitude, match.longitude).takeIf {
                    it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
                }
            } else null
        }
    }
}

@Suppress("DEPRECATION")
private suspend fun requestAddresses(geocoder: Geocoder, query: String): List<Address> =
    if (Build.VERSION.SDK_INT >= 33) {
        suspendCancellableCoroutine { continuation ->
            geocoder.getFromLocationName(query, 3, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    continuation.resume(addresses)
                }

                override fun onError(errorMessage: String?) {
                    continuation.resume(emptyList())
                }
            })
        }
    } else {
        runInterruptible(Dispatchers.IO) { geocoder.getFromLocationName(query, 3).orEmpty() }
    }
