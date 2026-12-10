package com.atharvafinvisor.crm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Base64
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/** One office where attendance can be marked. */
data class Office(val name: String, val lat: Double, val lng: Double, val radius: Double)

object Attend {
    /** Default offices. Indore is set from the C21 Mall area; Shahdol is set from the app by the admin. */
    val DEFAULT_OFFICES = listOf(Office("Indore office", 22.7441181, 75.8940227, 300.0))

    val OFFICE_ADDRESS = mapOf(
        "Indore office" to "Ground Floor, PU4 Commercial, 296, Behind C21 Mall, Vijay Nagar, Indore, MP 452010",
        "Shahdol office" to "Ward No 23, Navalpur House, Shahdol, MP 484001"
    )

    val LOCATION_PERMS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasLocation(ctx: Context) = LOCATION_PERMS.any { CallHelper.has(ctx, it) }

    /** Current position, preferring GPS; waits up to 25 s, then falls back to the last known fix. */
    @Suppress("MissingPermission", "DEPRECATION")
    suspend fun currentLocation(ctx: Context): Location? {
        if (!hasLocation(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        val fresh = withTimeoutOrNull(25_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                var done = false
                val listeners = mutableListOf<LocationListener>()
                fun finish(l: Location?) {
                    if (done) return
                    done = true
                    listeners.forEach { runCatching { lm.removeUpdates(it) } }
                    cont.resume(l)
                }
                providers.forEach { p ->
                    val ll = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            // Take GPS straight away; take network only if it is reasonably accurate.
                            if (p == LocationManager.GPS_PROVIDER || location.accuracy <= 100f) finish(location)
                        }
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    listeners += ll
                    runCatching { lm.requestLocationUpdates(p, 1000L, 0f, ll, Looper.getMainLooper()) }
                }
                cont.invokeOnCancellation { listeners.forEach { runCatching { lm.removeUpdates(it) } } }
            }
        }
        if (fresh != null) return fresh
        return providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 10 * 60_000 }
            .minByOrNull { it.accuracy }
    }

    @Suppress("DEPRECATION")
    fun isMock(l: Location): Boolean =
        if (Build.VERSION.SDK_INT >= 31) l.isMock else l.isFromMockProvider

    fun distance(l: Location, o: Office): Double {
        val r = FloatArray(1)
        Location.distanceBetween(l.latitude, l.longitude, o.lat, o.lng, r)
        return r[0].toDouble()
    }

    /** Nearest office and the distance to it in metres. */
    fun nearest(l: Location, offices: List<Office>): Pair<Office, Double>? =
        offices.map { it to distance(l, it) }.minByOrNull { it.second }

    /** Small JPEG for Firestore (about 15–30 KB). */
    fun toBase64(bmp: Bitmap, maxSide: Int = 360): String {
        val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height)
        val b = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, 60, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun fromBase64(s: String): Bitmap? = runCatching {
        val bytes = Base64.decode(s, Base64.DEFAULT)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

/** Camera preview photo that asks the camera app to open the front (selfie) camera. */
class FrontSelfie : ActivityResultContracts.TakePicturePreview() {
    override fun createIntent(context: Context, input: Void?): Intent =
        super.createIntent(context, input).apply {
            putExtra("android.intent.extras.CAMERA_FACING", 1)
            putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
            putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            putExtra("camerafacing", "front")
            putExtra("default_camera", "1")
        }
}
