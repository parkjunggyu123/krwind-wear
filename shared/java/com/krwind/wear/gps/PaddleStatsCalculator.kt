package com.krwind.wear.gps

import kotlin.math.max

/**
 * 패들(SUP · 카약 · 서프스키 · 조정) 페이스 계산 — 미니앱 water-speed ws-analysis.js paddleMetrics() 와 같은 식.
 *  페이스 단위는 초/km (5:58 = 358초).
 *   - 평균 페이스      = 경과 시간 ÷ 거리(km)
 *   - 평균 이동 페이스 = 1.0 km/h 이상 움직인 시간 ÷ 그때 이동한 거리(km)
 *   - 최고 페이스      = 가장 빠른 30초 롤링 창 (Garmin '베스트 페이스' 방식, 창이 60% 이상 차고 20m 이상일 때만)
 */
object PaddleStatsCalculator {

    const val PADDLE_STOP_KMH = 1.0f

    private const val BEST_WIN_SEC = 30.0
    private const val BEST_MIN_WIN_RATIO = 0.6
    private const val BEST_MIN_DIST_M = 20.0
    private const val LIVE_MIN_KMH = 0.8f

    /** 평균 페이스 (초/km). elapsedMs 는 ms, distM 은 m — (ms ÷ m) 가 곧 초/km 이다. */
    fun avgPaceSecPerKm(elapsedMs: Long, distM: Double): Float? {
        if (elapsedMs <= 0L || distM < 1.0) return null
        return (elapsedMs / distM).toFloat()
    }

    /** 평균 이동 페이스 (초/km) — 움직인 시간 · 거리만 사용. */
    fun movingPaceSecPerKm(movingMs: Long, movingDistM: Double): Float? {
        if (movingMs <= 0L || movingDistM < 1.0) return null
        return (movingMs / movingDistM).toFloat()
    }

    /** 순간 속도(kts) → 페이스(초/km). 0.8 km/h 미만이면 null. */
    fun paceFromKts(kts: Float): Float? {
        val kmh = kts * KMH_FROM_KTS.toFloat()
        if (kmh < LIVE_MIN_KMH) return null
        return 3600f / kmh
    }

    /** 최고 페이스 = 가장 빠른 30초 롤링 창 (초/km). 점이 부족하면 null. */
    fun bestPaceSecPerKm(points: List<CleanPoint>): Float? {
        val n = points.size
        if (n < 2) return null
        val t0 = points[0].tMs
        val cum = DoubleArray(n)
        for (i in 1 until n) cum[i] = cum[i - 1] + points[i].distM
        val dur = (points[n - 1].tMs - t0) / 1000.0
        if (dur <= 0.0) return null
        val win = minOf(BEST_WIN_SEC, dur)
        val minWin = win * BEST_MIN_WIN_RATIO
        var best: Float? = null
        var j = 0
        for (i in 0 until n) {
            while (j < n - 1 && (points[j + 1].tMs - points[i].tMs) / 1000.0 <= win) j++
            if (j <= i) continue
            val dt = (points[j].tMs - points[i].tMs) / 1000.0
            val dm = max(0.0, cum[j] - cum[i])
            if (dt >= minWin && dm >= BEST_MIN_DIST_M) {
                val pace = (dt / (dm / 1000.0)).toFloat()
                if (best == null || pace < best) best = pace
            }
        }
        return best
    }
}
