package com.krwind.wear.gps

import com.krwind.wear.data.BestSpeeds
import kotlin.math.max

/**
 * BestSpeedsCalculator.compute() 의 증분(실시간) 버전.
 *  점이 들어올 때마다 전체 트랙을 다시 훑지 않고, 새로 완성된 창만 계산한다.
 *  (3시간 기록에서도 1점당 처리량이 일정 → 워치 배터리 · 화면 끊김 방지. 결과는 전체 계산과 같다.)
 */
class RollingBest {
    private var t = LongArray(1024)
    private var cum = DoubleArray(1024)
    private var n = 0
    /** 화면에 '최고 속도'로 나오는 값과 같은 속도(다듬은 속도)의 최고 */
    private var maxShown = 0f

    private class Win(val size: Double) {
        var i = 0
        var j = 1
        var best: Float? = null
    }

    private val timeWins = arrayOf(Win(2.0), Win(5.0), Win(10.0), Win(20.0))
    private val distWins = arrayOf(Win(100.0), Win(500.0))

    private var paceI = 0
    /** 가장 빠른 30초 구간 페이스 (초/km) — 실시간 표시용 */
    var bestPaceSecPerKm: Float? = null
        private set

    private fun sec(k: Int): Double = (t[k] - t[0]) / 1000.0

    fun add(p: CleanPoint) {
        if (n == t.size) {
            t = t.copyOf(n * 2)
            cum = cum.copyOf(n * 2)
        }
        t[n] = p.tMs
        cum[n] = if (n == 0) 0.0 else cum[n - 1] + p.distM
        n++
        maxShown = max(maxShown, p.speedKts)
        if (n < 2) return
        val dur = sec(n - 1)

        for (w in timeWins) {
            while (w.i < n - 1) {
                val tEnd = sec(w.i) + w.size
                if (tEnd > dur) break
                if (w.j < w.i + 1) w.j = w.i + 1
                while (w.j < n - 1 && sec(w.j) < tEnd) w.j++
                val tA = sec(w.j - 1)
                val tB = sec(w.j)
                if (tB > tA) {
                    val f = ((tEnd - tA) / (tB - tA)).coerceIn(0.0, 1.0)
                    val dist = (cum[w.j - 1] - cum[w.i]) + f * (cum[w.j] - cum[w.j - 1])
                    keep(w, (max(0.0, dist) / w.size * KTS_FROM_MS).toFloat())
                }
                w.i++
            }
        }

        for (w in distWins) {
            while (w.i < n - 1 && cum[n - 1] - cum[w.i] >= w.size) {
                if (w.j <= w.i) w.j = w.i + 1
                while (w.j < n - 1 && cum[w.j] - cum[w.i] < w.size) w.j++
                val d0 = cum[w.j - 1] - cum[w.i]
                val d1 = cum[w.j] - cum[w.i]
                if (d1 > d0) {
                    val f = ((w.size - d0) / (d1 - d0)).coerceIn(0.0, 1.0)
                    val dt = sec(w.j - 1) + f * (sec(w.j) - sec(w.j - 1)) - sec(w.i)
                    if (dt > 0.0) keep(w, (w.size / dt * KTS_FROM_MS).toFloat())
                }
                w.i++
            }
        }

        while (paceI < n - 1 && sec(n - 1) - sec(paceI) > PACE_WIN_SEC) paceI++
        val pdt = sec(n - 1) - sec(paceI)
        val pdm = cum[n - 1] - cum[paceI]
        if (pdt >= PACE_WIN_SEC * 0.6 && pdm >= 20.0) {
            val pace = (pdt / (pdm / 1000.0)).toFloat()
            val b = bestPaceSecPerKm
            if (b == null || pace < b) bestPaceSecPerKm = pace
        }
    }

    private fun keep(w: Win, kts: Float) {
        val b = w.best
        if (b == null || kts > b) w.best = kts
    }

    /** 구간 평균이 화면의 최고 속도보다 빠를 수는 없다. 다듬기 전 속도로 막으면 최고 96.6 인데 2초 97.8 처럼 보인다 (2026-12-30 기록) */
    private fun cap(w: Win): Float? = w.best?.coerceAtMost(maxShown)

    fun result(): BestSpeeds = BestSpeeds(
        best2sKts = cap(timeWins[0]),
        best5sKts = cap(timeWins[1]),
        best10sKts = cap(timeWins[2]),
        best20sKts = cap(timeWins[3]),
        best100mKts = cap(distWins[0]),
        best500mKts = cap(distWins[1])
    )

    companion object {
        private const val PACE_WIN_SEC = 30.0
    }
}
