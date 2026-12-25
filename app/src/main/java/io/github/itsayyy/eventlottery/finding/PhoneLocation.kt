package io.github.itsayyy.eventlottery.finding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.firebase.firestore.GeoPoint
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Only roughly where someone is. That's all the organizer's map needs, so the app never asks for more. */
const val LOCATION_PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

/** Asks the phone where it is, once. */
class PhoneLocation(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)

    /** Null without permission, with location turned off, or when the phone can't tell in [LONGEST_SEARCH]. */
    suspend fun find(): GeoPoint? {
        if (ContextCompat.checkSelfPermission(context, LOCATION_PERMISSION) != PackageManager.PERMISSION_GRANTED) return null
        val turnedOn = manager.getProviders(true)
        val source = sources.firstOrNull { it in turnedOn } ?: return null
        return withTimeoutOrNull(LONGEST_SEARCH) { currentLocation(source) }?.let { GeoPoint(it.latitude, it.longitude) }
    }

    @SuppressLint("MissingPermission") // find() checks it first.
    private suspend fun currentLocation(source: String): Location? = suspendCancellableCoroutine { waiting ->
        val signal = CancellationSignal()
        waiting.invokeOnCancellation { signal.cancel() }
        LocationManagerCompat.getCurrentLocation(
            manager,
            source,
            signal,
            ContextCompat.getMainExecutor(context),
        ) { location -> if (waiting.isActive) waiting.resume(location) }
    }

    private companion object {
        val LONGEST_SEARCH = 15.seconds

        /**
         * The first picks the best way by itself, but only newer phones have it. The second uses Wi-Fi and
         * phone masts, which also work indoors.
         */
        val sources = listOf("fused", LocationManager.NETWORK_PROVIDER)
    }
}
