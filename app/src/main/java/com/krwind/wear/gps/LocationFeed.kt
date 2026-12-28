package com.krwind.wear.gps

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * 위치를 받아 오는 곳. **워치에 든 GPS 칩을 먼저** 쓴다.
 *
 * 통합 위치(Fused)는 배터리를 아끼려고 폰의 위치를 대신 주기도 한다. 그러면 6~7초마다 늦은 위치가 오거나
 * 출발한 뒤에도 잠시 멈춰 있는 것으로 나와, 위치가 한꺼번에 건너뛴다. (2026-12-28 차량 시험에서 확인)
 * 그래서 통합 위치는 워치 GPS 가 [FALLBACK_MS] 동안 조용할 때만 대신 쓴다.
 */
class LocationFeed(context: Context, private val onLocation: (Location) -> Unit) {

    private val app = context.applicationContext
    private val manager = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val fused = LocationServices.getFusedLocationProviderClient(app)
    private var lastGpsMs = Long.MIN_VALUE / 2

    private val gps = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            lastGpsMs = SystemClock.elapsedRealtime()
            onLocation(location)
        }

        // Android 10 이하 기기에서 빠져 있으면 앱이 꺼지는 함수들
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit

        @Deprecated("오래된 기기용")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    private val backup = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            for (l in result.locations) {
                if (SystemClock.elapsedRealtime() - lastGpsMs > FALLBACK_MS) onLocation(l)
            }
        }
    }

    /** 위치 권한이 없으면 SecurityException */
    @SuppressLint("MissingPermission")
    fun start() {
        val m = manager
        if (m != null && LocationManager.GPS_PROVIDER in m.allProviders) {
            m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gps, Looper.getMainLooper())
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(1000L)
            .setMaxUpdateDelayMillis(2000L)
            .setWaitForAccurateLocation(false)
            .build()
        try {
            fused.requestLocationUpdates(request, backup, Looper.getMainLooper())
        } catch (e: SecurityException) {
            throw e
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            manager?.removeUpdates(gps)
        } catch (_: Exception) {
        }
        try {
            fused.removeLocationUpdates(backup)
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val FALLBACK_MS = 8_000L
    }
}
