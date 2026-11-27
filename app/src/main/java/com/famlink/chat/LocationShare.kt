package com.famlink.chat

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** A one-off "here I am" point. No tracking: we ask for the location once, when the user taps. */
data class SharedLocation(val lat: Double, val lng: Double, val accuracyM: Int) {
    fun toJson(): String = JSONObject().put("lat", lat).put("lng", lng).put("acc", accuracyM).toString()

    /** Opens Google Maps (or any maps app) with a pin. */
    fun openInMaps(context: Context, label: String) {
        val geo = Intent(Intent.ACTION_VIEW, "geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})".toUri())
        val web = Intent(Intent.ACTION_VIEW, "https://maps.google.com/?q=$lat,$lng".toUri())
        runCatching { context.startActivity(geo) }.onFailure { runCatching { context.startActivity(web) } }
    }

    companion object {
        fun fromJson(s: String?): SharedLocation? = runCatching {
            val o = JSONObject(s!!)
            val lat = o.getDouble("lat"); val lng = o.getDouble("lng")
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            SharedLocation(lat, lng, o.optInt("acc", 0).coerceIn(0, 100_000))
        }.getOrNull()

        /** Caller must have checked location permission. Gives up after 20 s. */
        @SuppressLint("MissingPermission")
        suspend fun current(context: Context): SharedLocation? = withTimeoutOrNull(20_000) {
            val cts = CancellationTokenSource()
            val loc = runCatching {
                LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }.getOrNull() ?: return@withTimeoutOrNull null
            SharedLocation(loc.latitude, loc.longitude, loc.accuracy.toInt())
        }
    }
}
