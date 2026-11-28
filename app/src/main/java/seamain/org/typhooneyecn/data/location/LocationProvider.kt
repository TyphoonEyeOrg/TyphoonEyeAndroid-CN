package seamain.org.typhooneyecn.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import seamain.org.typhooneyecn.domain.model.UserLocation
import java.util.Locale
import kotlin.coroutines.resume

/**
 * 系统定位（LocationManager）。中国大陆机型普遍没有 Google Play 服务，
 * 这里直接使用系统网络 / GPS / Fused provider，不接入任何第三方定位 SDK。
 *
 * Never throws — returns null when permission is missing, providers are off, or on timeout.
 */
class LocationProvider(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager: LocationManager? =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    fun hasLocationPermission(): Boolean =
        granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    fun isLocationEnabled(): Boolean =
        locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } == true

    /** Prefer a fresh fix; fall back to last-known. Hard timeout so UI / worker never hang. */
    suspend fun getLocation(timeoutMs: Long = 12_000L): UserLocation? {
        if (!hasLocationPermission()) return null
        val fresh = withTimeoutOrNull(timeoutMs) { currentLocation() }
        val location = fresh ?: lastKnownLocation() ?: return null
        return UserLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            updatedAtEpochMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        ).takeIf { it.isValid }?.withOptionalLabel()
    }

    private fun providers(): List<String> {
        val lm = locationManager ?: return emptyList()
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
        }
        return wanted.filter { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): Location? {
        val lm = locationManager ?: return null
        for (provider in providers()) {
            val fix = suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        lm,
                        provider,
                        signal,
                        ContextCompat.getMainExecutor(appContext)
                    ) { location -> if (cont.isActive) cont.resume(location) }
                } catch (e: Exception) {
                    Log.w(TAG, "getCurrentLocation($provider) failed: ${e.message}")
                    if (cont.isActive) cont.resume(null)
                }
            }
            if (fix != null) return fix
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(): Location? {
        val lm = locationManager ?: return null
        return providers()
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Reverse geocoding is optional: many mainland ROMs ship without a Geocoder backend. */
    private suspend fun UserLocation.withOptionalLabel(): UserLocation {
        if (!Geocoder.isPresent()) return this
        val label = withTimeoutOrNull(4_000L) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val geocoder = Geocoder(appContext, Locale.SIMPLIFIED_CHINESE)
                    val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        suspendCancellableCoroutine { cont ->
                            geocoder.getFromLocation(latitude, longitude, 1) { cont.resume(it) }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(latitude, longitude, 1)
                    }
                    val a = list?.firstOrNull() ?: return@runCatching ""
                    listOfNotNull(a.adminArea, a.locality ?: a.subAdminArea)
                        .distinct()
                        .joinToString("")
                }.getOrDefault("")
            }
        }.orEmpty()
        return if (label.isBlank()) this else copy(label = label)
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "LocationProvider"
    }
}
