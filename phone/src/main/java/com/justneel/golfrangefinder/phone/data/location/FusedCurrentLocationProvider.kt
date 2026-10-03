package com.justneel.golfrangefinder.phone.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.justneel.golfrangefinder.shared.geo.LatLng
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

class FusedCurrentLocationProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : CurrentLocationProvider {

    @SuppressLint("MissingPermission")
    override suspend fun currentPosition(): LatLng? {
        val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        // A fresh fix can take a long time indoors, so give up after a few seconds and use the last known position.
        val fresh = withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            runCatching { client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await() }.getOrNull()
        }
        val location = fresh ?: runCatching { client.lastLocation.await() }.getOrNull()
        return location?.let { LatLng(it.latitude, it.longitude) }
    }

    private companion object {
        const val FRESH_FIX_TIMEOUT_MS = 6_000L
    }
}
