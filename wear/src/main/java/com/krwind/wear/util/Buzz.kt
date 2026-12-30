package com.krwind.wear.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.krwind.wear.data.AppPrefs

/**
 * 최고 속도 · PB 진동 알림.
 *  - 진동 1회 길이 buzzDurationMs (200..1000ms), 횟수 buzzCount (1..3), 간격 120ms
 *  - 세기 buzzStrength (진폭 1..255)
 * VibrationEffect.createWaveform(timings, amplitudes, -1) → 홈페이지 buzzPatternMs() 와 같은 패턴.
 */
object Buzz {

    private const val GAP_MS = 120L

    /** 장비를 바꿨을 때처럼 확인용으로 짧게 한 번 */
    fun tick(context: Context) {
        try {
            legacyVibrate(resolveVibrator(context) ?: return, 80L)
        } catch (_: Exception) {
        }
    }

    fun vibrate(context: Context, prefs: AppPrefs) {
        val v: Vibrator? = resolveVibrator(context)
        if (v == null || !v.hasVibrator()) return

        val dur = prefs.buzzDurationMs.toLong().coerceIn(200L, 1000L)
        val count = prefs.buzzCount.coerceIn(1, 3)
        val amp = prefs.buzzStrength.coerceIn(1, 255)

        val timings = LongArray(count * 2)
        val amps = IntArray(count * 2)
        for (i in 0 until count) {
            timings[i * 2] = if (i == 0) 0L else GAP_MS
            timings[i * 2 + 1] = dur
            amps[i * 2] = 0
            amps[i * 2 + 1] = amp
        }
        try {
            v.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
        } catch (_: Exception) {
            // 일부 워치는 진폭 제어가 없을 수 있어 길이 기반 진동으로 대체
            try {
                legacyVibrate(v, dur * count + GAP_MS * (count - 1))
            } catch (_: Exception) {
            }
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                legacyVibrator(context)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyVibrator(context: Context): Vibrator? =
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    @Suppress("DEPRECATION")
    private fun legacyVibrate(v: Vibrator, ms: Long) {
        v.vibrate(ms)
    }
}
