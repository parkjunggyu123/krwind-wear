package com.krwind.wear.gps

import com.krwind.wear.data.BestSpeeds
import kotlin.math.max

/**
 * 롤링 베스트 속도 — 미니앱 ws-analysis.js 의 bestSpeedWindows() 를 그대로 옮겼다.
 *  시간 창: 2초 / 5초 / 10초 / 20초  (창 길이 동안 이동거리 ÷ 창 길이)
 *  거리 창: 100m / 500m            (그 거리를 이동한 실제 시간으로 나눔, 마지막 구간은 선형 보간)
 */
object BestSpeedsCalculator {

    private val TIME_WINS = intArrayOf(2, 5, 10, 20)
    private val DIST_WINS = intArrayOf(100, 500)

    fun compute(points: List<CleanPoint>): BestSpeeds {
        val n = points.size
        if (n < 2) return BestSpeeds()

        val cum = DoubleArray(n)              // 누적 거리 (m)
        cum[0] = 0.0
        for (i in 1 until n) cum[i] = cum[i - 1] + points[i].distM

        val t0 = points[0].tMs
        fun relSec(i: Int): Double = (points[i].tMs - t0) / 1000.0

        val durSec = relSec(n - 1)
        val totalM = cum[n - 1] - cum[0]

        // ---- 시간 창 ----
        val timeBest = arrayOfNulls<Float>(TIME_WINS.size)
        for (wi in TIME_WINS.indices) {
            val w = TIME_WINS[wi].toDouble()
            if (durSec < w) continue
            var best: Float? = null
            var j = 1
            var i = 0
            while (i < n - 1) {
                val tEnd = relSec(i) + w
                if (tEnd > durSec) break
                if (j < i + 1) j = i + 1
                while (j < n - 1 && relSec(j) < tEnd) j++
                val tA = relSec(j - 1)
                val tB = relSec(j)
                if (tB > tA) {
                    val f = ((tEnd - tA) / (tB - tA)).coerceIn(0.0, 1.0)
                    val dist = (cum[j - 1] - cum[i]) + f * (cum[j] - cum[j - 1])
                    val kts = (max(0.0, dist) / w * KTS_FROM_MS).toFloat()
                    if (best == null || kts > best) best = kts
                }
                i++
            }
            timeBest[wi] = best ?: (totalM / max(0.001, durSec) * KTS_FROM_MS).toFloat()
        }

        // ---- 거리 창 ----
        val distBest = arrayOfNulls<Float>(DIST_WINS.size)
        for (wi in DIST_WINS.indices) {
            val d = DIST_WINS[wi].toDouble()
            if (totalM < d) continue
            var best: Float? = null
            var j = 1
            var i = 0
            while (i < n - 1) {
                if (cum[n - 1] - cum[i] < d) break
                if (j <= i) j = i + 1
                while (j < n - 1 && cum[j] - cum[i] < d) j++
                val d0 = cum[j - 1] - cum[i]
                val d1 = cum[j] - cum[i]
                if (d1 > d0) {
                    val f = ((d - d0) / (d1 - d0)).coerceIn(0.0, 1.0)
                    val tTop = relSec(j - 1) + f * (relSec(j) - relSec(j - 1))
                    val dt = tTop - relSec(i)
                    if (dt > 0.0) {
                        val kts = (d / dt * KTS_FROM_MS).toFloat()
                        if (best == null || kts > best) best = kts
                    }
                }
                i++
            }
            distBest[wi] = best
        }

        return BestSpeeds(
            best2sKts = timeBest[0],
            best5sKts = timeBest[1],
            best10sKts = timeBest[2],
            best20sKts = timeBest[3],
            best100mKts = distBest[0],
            best500mKts = distBest[1]
        )
    }
}
