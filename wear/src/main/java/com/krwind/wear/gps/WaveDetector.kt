package com.krwind.wear.gps

import com.krwind.wear.data.SurfStats
import kotlin.math.max

/** 파도 라이딩 1구간 (시작 · 끝 시각, 이동거리, 지속시간, 구간 최고 속도 km/h). */
data class WaveRide(
    val startMs: Long,
    val endMs: Long,
    val distM: Double,
    val durSec: Float,
    val peakKmh: Float
)

/**
 * 서핑/파도 계열(Surf · SUPFoil · ProneFoil · Wakesurf) 파도 라이딩 자동 감지.
 *  미니앱 water-speed 의 detectSurfRuns() 를 실시간으로 돌리는 버전이다.
 *   - 상한 임계값 hi = max(7.5, 지금까지의 최고 속도 × 0.42) km/h
 *   - 하한(히스테리시스) lo = hi × 0.78 — 속도가 lo 아래로 2샘플 연속 떨어지면 구간 종료
 *   - 5초 미만 또는 25 m 미만 구간은 파도로 세지 않는다
 *   - 세션 최고 속도가 8 km/h 미만이면 파도 없음
 *  GpsFilter 가 확정한 CleanPoint 순서대로 1개씩 들어온다.
 */
class WaveDetector(
    private val ratioHi: Float = 0.42f,
    private val minHiKmh: Float = 7.5f,
    private val loFactor: Float = 0.78f,
    private val gapToleranceSamples: Int = 2,
    private val minDurSec: Float = 5f,
    private val minDistM: Double = 25.0,
    private val minSessionMaxKmh: Float = 8f
) {
    private var maxKmh = 0f
    private var inRun = false
    private var startMs = 0L
    private var lastGoodMs = 0L
    private var runDistM = 0.0
    private var runPeakKmh = 0f
    private var belowCount = 0

    private val rides = ArrayList<WaveRide>()

    var totalWaves: Int = 0
        private set
    var longestWaveM: Double = 0.0
        private set
    var longestWaveSec: Float = 0f
        private set
    var surfMs: Long = 0L
        private set
    val inWave: Boolean get() = inRun
    val sessionMaxKmh: Float get() = maxKmh
    val currentRunMs: Long get() = if (inRun) (lastGoodMs - startMs).coerceAtLeast(0L) else 0L
    val currentRunDistM: Double get() = if (inRun) runDistM else 0.0
    val ridesSnapshot: List<WaveRide> get() = rides

    /** 확정 포인트 1개. distFromPrevM 은 직전 확정 포인트와의 거리, gap 은 GPS 공백 뒤 첫 점. */
    fun onPoint(tMs: Long, kmh: Float, distFromPrevM: Double, gap: Boolean) {
        if (kmh > maxKmh) maxKmh = kmh
        if (gap) {
            closeRun()
            return
        }
        val hi = max(minHiKmh, maxKmh * ratioHi)
        val lo = hi * loFactor
        if (!inRun) {
            if (kmh >= hi) {
                inRun = true
                startMs = tMs
                lastGoodMs = tMs
                runDistM = 0.0
                runPeakKmh = kmh
                belowCount = 0
            }
            return
        }
        if (kmh >= lo) {
            runDistM += max(0.0, distFromPrevM)
            lastGoodMs = tMs
            if (kmh > runPeakKmh) runPeakKmh = kmh
            belowCount = 0
        } else {
            belowCount++
            if (belowCount > gapToleranceSamples) closeRun()
        }
    }

    /** 진행 중인 구간을 닫고, 5초 · 25m 조건을 통과하면 파도 1개로 확정한다. */
    fun closeRun() {
        if (!inRun) return
        inRun = false
        val durMs = (lastGoodMs - startMs).coerceAtLeast(0L)
        val durSec = durMs / 1000f
        if (durSec >= minDurSec && runDistM >= minDistM) {
            rides.add(WaveRide(startMs, lastGoodMs, runDistM, durSec, runPeakKmh))
            totalWaves = rides.size
            surfMs += durMs
            if (runDistM > longestWaveM) {
                longestWaveM = runDistM
                longestWaveSec = durSec
            }
        }
        runDistM = 0.0
        runPeakKmh = 0f
        belowCount = 0
    }

    fun finish() {
        closeRun()
    }

    /** finish = false 면 타고 있는 파도를 닫지 않고 지금까지의 값만 돌려준다 (중간 저장용). */
    fun buildStats(sessionSec: Long, finish: Boolean = true): SurfStats {
        if (finish) closeRun()
        if (maxKmh < minSessionMaxKmh) {
            return SurfStats(maxKmh = maxKmh, sessionSec = sessionSec)
        }
        return SurfStats(
            waves = totalWaves,
            longestWaveM = longestWaveM,
            longestWaveSec = longestWaveSec,
            maxKmh = maxKmh,
            surfSec = surfMs / 1000f,
            sessionSec = sessionSec
        )
    }
}
