package com.personal.photocoach.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 대략적인 위치를 한 번만 묻는다. 계속 따라가지 않고, 저장하지 않는다.
 * '대략적인 위치' 권한만 쓰므로 몇 km 어긋날 수 있다. 도시를 알아보는 데는 충분하다.
 */
object Whereabouts {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION
    private const val FRESH_NS = 20 * 60 * 1_000_000_000L

    fun allowed(context: Context) = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** 폰의 위치 기능이 켜져 있는지 */
    fun enabled(context: Context) = context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    @SuppressLint("MissingPermission")
    suspend fun once(context: Context): Location? {
        if (!allowed(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return try {
            val source = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .firstOrNull { lm.isProviderEnabled(it) } ?: return null
            lm.getLastKnownLocation(source)
                ?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < FRESH_NS }
                ?: withTimeoutOrNull(10_000) {
                    suspendCancellableCoroutine { cont ->
                        val stop = CancellationSignal()
                        cont.invokeOnCancellation { stop.cancel() }
                        lm.getCurrentLocation(source, stop, context.mainExecutor) { if (cont.isActive) cont.resume(it) }
                    }
                }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
