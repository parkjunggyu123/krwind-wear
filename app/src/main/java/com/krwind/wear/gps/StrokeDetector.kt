package com.krwind.wear.gps

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 패들(SUP · 카약 · 서프스키 · 조정) 스트로크 감지기 — 가속도계 · 자이로 피크 감지.
 *
 *  - 가속도계 합성 크기 |a| 와 자이로 크기 |ω| 를 각각 "느린 EMA(기본 자세 · 중력 성분) 대비 편차" 로 바꿔
 *    피크를 찾는다. 두 채널은 독립적으로 피크를 찾고, 먼저 완성된 피크 하나만 스트로크 1회로 센다
 *    (같은 스트로크를 두 센서가 각각 잡아도 1회).
 *  - 0.3초(300 ms) 미만 간격의 피크는 손목 흔들림 · 물 튀김 노이즈로 보고 버린다 (최대 200 spm).
 *  - 피크 = 편차가 임계값(가속도 1.2 m/s² · 자이로 1.2 rad/s) 이상 올라간 뒤, 최고점의 절반 아래로
 *    내려오거나 1.2초가 지나면 "펄스 완성". 완성된 시점의 최고점 시각을 스트로크 시각으로 삼는다.
 *  - 실시간 spm = 최근 스트로크 간격(최대 5개)의 평균으로 60 / 간격. 3.5초 넘게 조용하면 0.
 *  - 6초 넘게 쉬면 새 구간(bout)으로 보고 간격 기록을 비운다.
 *
 * 순수 Kotlin (Android import 없음) — 시간은 모두 ms (SystemClock.elapsedRealtime / SensorEvent.timestamp).
 */
class StrokeDetector(
    private val minStrokeIntervalMs: Long = 300L,
    private val accelEnterMps2: Float = 1.2f,
    private val gyroEnterRadS: Float = 1.2f,
    private val baselineTauSec: Float = 1.4f,
    private val maxPulseMs: Long = 1200L
) {
    private inner class Channel(private val enter: Float) {
        private var baseline = Float.NaN
        private var lastTMs = Long.MIN_VALUE
        private var inPeak = false
        private var pulseStartMs = 0L
        private var peakVal = 0f
        private var peakTMs = 0L

        /** 새 크기 샘플을 먹이고, 펄스가 방금 완성됐으면 그 최고점 시각(ms), 아니면 Long.MIN_VALUE. */
        fun feed(mag: Float, tMs: Long): Long {
            if (baseline.isNaN()) {
                baseline = mag
                lastTMs = tMs
                return Long.MIN_VALUE
            }
            val dtMs = (tMs - lastTMs).coerceIn(0L, 500L)
            lastTMs = tMs
            if (dtMs > 0L) {
                val dt = dtMs / 1000f
                val a = dt / (baselineTauSec + dt)
                baseline += a * (mag - baseline)
            }
            val dev = mag - baseline
            if (!inPeak) {
                if (dev >= enter) {
                    inPeak = true
                    pulseStartMs = tMs
                    peakVal = dev
                    peakTMs = tMs
                }
                return Long.MIN_VALUE
            }
            if (dev > peakVal) {
                peakVal = dev
                peakTMs = tMs
            }
            if (dev <= peakVal * 0.5f || tMs - pulseStartMs > maxPulseMs) {
                inPeak = false
                return peakTMs
            }
            return Long.MIN_VALUE
        }
    }

    private val accel = Channel(accelEnterMps2)
    private val gyro = Channel(gyroEnterRadS)
    private val strokeTimes = ArrayDeque<Long>()
    private var lastStrokeTMs = Long.MIN_VALUE / 2
    private var lastActivityTMs = Long.MIN_VALUE / 2

    /** 이번 세션에서 확정된 총 스트로크 수 */
    var totalStrokes: Int = 0
        private set

    /** 0.3초 미만이라 버린 피크 수 (검증 · 디버그용) */
    var rejectedNoise: Int = 0
        private set

    @Synchronized
    fun onAccel(ax: Float, ay: Float, az: Float, tMs: Long): Boolean {
        val mag = sqrt(ax * ax + ay * ay + az * az)
        return confirm(accel.feed(mag, tMs), tMs)
    }

    @Synchronized
    fun onGyro(gx: Float, gy: Float, gz: Float, tMs: Long): Boolean {
        val mag = sqrt(gx * gx + gy * gy + gz * gz)
        return confirm(gyro.feed(mag, tMs), tMs)
    }

    private fun confirm(peakTMs: Long, nowTMs: Long): Boolean {
        if (nowTMs > lastActivityTMs) lastActivityTMs = nowTMs
        if (peakTMs == Long.MIN_VALUE) return false
        val gap = peakTMs - lastStrokeTMs
        if (gap < minStrokeIntervalMs) {
            rejectedNoise++
            return false
        }
        if (gap > BOUT_GAP_MS) strokeTimes.clear()
        lastStrokeTMs = peakTMs
        totalStrokes++
        strokeTimes.addLast(peakTMs)
        while (strokeTimes.size > MAX_INTERVALS + 1) strokeTimes.removeFirst()
        return true
    }

    /** 지금(nowMs) 기준 실시간 스트로크 율 (spm). 최근 스트로크가 3.5초 넘으면 0. */
    @Synchronized
    fun currentSpm(nowMs: Long = lastActivityTMs): Int {
        if (totalStrokes == 0 || strokeTimes.isEmpty()) return 0
        if (nowMs - lastStrokeTMs > IDLE_MS) return 0
        val n = strokeTimes.size
        if (n < 2) return 0
        val take = minOf(MAX_INTERVALS, n - 1)
        val first = strokeTimes[n - 1 - take]
        val last = strokeTimes[n - 1]
        val spanMs = last - first
        if (spanMs <= 0L) return 0
        val spm = 60000f * take / spanMs
        return spm.roundToInt().coerceIn(0, MAX_SPM)
    }

    companion object {
        private const val BOUT_GAP_MS = 6000L
        private const val IDLE_MS = 3500L
        private const val MAX_INTERVALS = 5
        private const val MAX_SPM = 200
    }
}
