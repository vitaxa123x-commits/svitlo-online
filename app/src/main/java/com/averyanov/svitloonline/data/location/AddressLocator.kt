package com.averyanov.svitloonline.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedAddress(
    val city: String,
    val street: String,
    val house: String
)

class AddressLocator(private val context: Context) {

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentAddress(): Result<ResolvedAddress> = withContext(Dispatchers.IO) {
        runCatching {
            val locationManager =
                context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            val provider = when {
                locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) ->
                    LocationManager.FUSED_PROVIDER
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                    LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                    LocationManager.NETWORK_PROVIDER
                else -> error("Увімкніть GPS або визначення місцеперебування за мережею")
            }

            val location = getCurrentLocationSuspend(locationManager, provider)
                ?: locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: error("Не вдалося отримати координати GPS/мережі")

            val geocoder = Geocoder(context, Locale("uk", "UA"))
            val addresses = reverseGeocode(geocoder, location.latitude, location.longitude)
            val addr = addresses.firstOrNull()
                ?: error("Не вдалося визначити адресу за координатами")

            val city = addr.locality
                ?: addr.subAdminArea
                ?: addr.adminArea
                ?: "Полтава"
            val street = addr.thoroughfare ?: ""
            val house = addr.subThoroughfare ?: ""

            ResolvedAddress(
                city = city,
                street = street,
                house = house
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun getCurrentLocationSuspend(
        locationManager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        val cancelSignal = CancellationSignal()
        cont.invokeOnCancellation { cancelSignal.cancel() }
        locationManager.getCurrentLocation(
            provider,
            cancelSignal,
            context.mainExecutor
        ) { location ->
            if (cont.isActive) {
                cont.resume(location)
            }
        }
    }

    private suspend fun reverseGeocode(
        geocoder: Geocoder,
        lat: Double,
        lon: Double
    ): List<Address> = suspendCancellableCoroutine { cont ->
        geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
            override fun onGeocode(addresses: MutableList<Address>) {
                if (cont.isActive) cont.resume(addresses)
            }

            override fun onError(errorMessage: String?) {
                if (cont.isActive) cont.resume(emptyList())
            }
        })
    }
}
