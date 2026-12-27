package com.krwind.wear.gps

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

const val KTS_FROM_MS = 1.9438444924406   // 1 m/s = 1.94384 kts (Waterspeed · Windguru 기준)
const val KMH_FROM_KTS = 1.852
const val NM_IN_M = 1852.0

/** FusedLocationProviderClient 가 넘겨준 원본 측정값 1개. */
data class GpsPoint(
    val tMs: Long,
    val lat: Double,
    val lon: Double,
    val accM: Float,
    val dopplerKts: Float? = null,
    val bearingDeg: Float? = null,
    val hrBpm: Int? = null
)

/** 5단계 필터를 통과해 기록에 남는 포인트. */
data class CleanPoint(
    val tMs: Long,
    val lat: Double,
    val lon: Double,
    val speedKts: Float,       // L4 평활 후 속도 (표시 · 베스트 계산용)
    val rawKts: Float,         // 평활 전 속도 (Doppler 우선)
    val distM: Double,         // 직전 통과 포인트와의 거리 (공백 뒤 첫 점은 0)
    val headingDeg: Float,
    val accM: Float,
    val hrBpm: Int?,
    val gap: Boolean = false
)

/** 미니앱 SET_DEFS 기본값과 동일: 정확도 15m · 최대 45kts · 가속 5.5kts/s · 평활 0.4 · 포일링 8.0kts */
data class FilterConfig(
    val accGateM: Float = 15f,
    val maxSpeedKts: Float = 45f,
    val maxAccelKtsPerSec: Float = 5.5f,
    val smoothingAlpha: Float = 0.4f,
    val outlierMarginKts: Float = 12f,
    val gapSec: Double = 30.0,
    val foilKts: Float = 8.0f,
    /** 이 속도(Doppler, kts)보다 느리면 "정지 후보" — GPS 떨림이 거리로 쌓이지 않게 한다 */
    val stillKts: Float = 0.8f
)

sealed class FilterEvent {
    data class Accepted(val point: CleanPoint) : FilterEvent()
    data class Rejected(val reason: String, val impliedKts: Float, val accM: Float) : FilterEvent()
    object Buffered : FilterEvent()
}

/**
 * 실시간(online) GPS 5단계 안티 스파이크 필터.
 *
 *  L1  정확도 게이트      accuracy > 15m 포인트 폐기
 *  L2  최대 속도 · 가속   직전 통과점 대비 함축속도 > 45kts 또는 |Δv|/Δt > 5.5kts/s → 튐 폐기
 *                         (한 샘플 lookahead 로 "지속 고속 구간"(차 타고 이동)은 살려 둔다)
 *  L3  Doppler 우선       GNSS 칩이 주는 location.speed 를 우선 사용, 거리/시간 계산값과 크게 어긋나면 계산값
 *  L4  이동평균 평활      EMA(alpha 0.4) 로 속도 흔들림 제거
 *  L5  속도 이상치 폐기   직전 평활값의 2.4배(+12kts)를 넘는 Doppler 글리치 폐기 (2연속이면 진짜로 인정)
 *
 * 스파이크 확정을 위해 1샘플(≈1초) 늦게 커밋한다. flush() 로 마지막 포인트를 확정한다.
 */
class GpsFilter(private val cfg: FilterConfig = FilterConfig()) {

    private var prev: GpsPoint? = null
    private var pending: GpsPoint? = null
    private var lastVImpl: Float? = null
    private var smoothedInit = false
    private var smoothedKts: Float = 0f
    private var consecutiveOutliers = 0
    private val recentRaw = ArrayDeque<Float>()

    /** 통과한 클린 트랙 (GPX · 베스트 속도 계산에 사용) */
    val acceptedPoints: MutableList<CleanPoint> = ArrayList()

    var rejectedAccuracy: Int = 0
        private set
    var rejectedSpike: Int = 0
        private set
    var rejectedOutlier: Int = 0
        private set

    val currentSpeedKts: Float get() = smoothedKts
    val headingDeg: Float get() = lastHeading
    private var lastHeading: Float = 0f

    // 정지 판정: Doppler 가 거의 0 이고 멈춘 자리 근처에 있으면 거리를 더하지 않는다
    private var stillAnchor: GpsPoint? = null
    private var stillBroken = false
    private var breakNext = false

    /** 일시정지 등으로 구간이 끊겼음을 알린다 — 다음 점은 공백 뒤 첫 점(gap)으로 처리한다. */
    fun markBreak() {
        breakNext = true
        stillAnchor = null
        stillBroken = false
    }

    private fun isStill(q: GpsPoint): Boolean {
        val d = q.dopplerKts
        if (d == null || d < 0f || d > cfg.stillKts) {
            stillAnchor = null
            stillBroken = false
            return false
        }
        if (stillBroken) return false
        val a = stillAnchor
        if (a == null) {
            stillAnchor = q
            return true
        }
        // Doppler 값이 0 에 붙어 버린 기기 대비: 실제로 자리를 벗어나면 정지로 보지 않는다
        if (haversineM(a.lat, a.lon, q.lat, q.lon) > max(12.0, q.accM * 2.5)) {
            stillBroken = true
            return false
        }
        return true
    }

    /**
     * 새 측정값을 넣는다. 보관 중이던 직전 샘플 1개에 대한 판정 결과(0~2개)를 돌려준다.
     */
    fun add(point: GpsPoint): List<FilterEvent> {
        val events = ArrayList<FilterEvent>(2)

        // ---- L1: accuracy gate ----
        if (point.accM > cfg.accGateM) {
            rejectedAccuracy++
            events.add(FilterEvent.Rejected("accuracy", 0f, point.accM))
            return events
        }

        val awaiting = pending
        if (awaiting == null) {
            pending = point
            events.add(FilterEvent.Buffered)
            return events
        }

        // 직전 pending 을 새 포인트를 lookahead 로 삼아 판정한다.
        val decision = decide(awaiting, point)
        events.add(decision)
        if (decision is FilterEvent.Accepted) {
            acceptedPoints.add(decision.point)
            lastHeading = decision.point.headingDeg
        }
        pending = point
        return events
    }

    /** 기록 종료 시 남아 있는 마지막 샘플을 lookahead 없이 판정한다. */
    fun flush(): CleanPoint? {
        val awaiting = pending ?: return null
        pending = null
        val decision = decide(awaiting, null)
        return if (decision is FilterEvent.Accepted) {
            acceptedPoints.add(decision.point)
            lastHeading = decision.point.headingDeg
            decision.point
        } else {
            null
        }
    }

    private fun decide(q: GpsPoint, next: GpsPoint?): FilterEvent {
        val last = prev

        // 첫 통과 포인트 = 기준점 (속도 0)
        if (last == null) {
            prev = q
            lastVImpl = null
            smoothedKts = (q.dopplerKts ?: 0f).coerceAtLeast(0f)
            smoothedInit = true
            val base = CleanPoint(
                tMs = q.tMs, lat = q.lat, lon = q.lon,
                speedKts = 0f, rawKts = 0f, distM = 0.0,
                headingDeg = q.bearingDeg ?: 0f,
                accM = q.accM, hrBpm = q.hrBpm, gap = false
            )
            return FilterEvent.Accepted(base)
        }

        val dtMs = q.tMs - last.tMs
        if (dtMs <= 0L) {
            rejectedSpike++
            return FilterEvent.Rejected("dt<=0", 0f, q.accM)
        }
        val dt = dtMs / 1000.0
        val segM = haversineM(last.lat, last.lon, q.lat, q.lon)
        val vImpl = (segM / dt * KTS_FROM_MS).toFloat()

        // 긴 공백 (터널 · 수신 두절): 거리 누적 없이 평활 리셋
        if (dt > cfg.gapSec || breakNext) {
            breakNext = false
            prev = q
            lastVImpl = null
            val dKts = ((q.dopplerKts ?: 0f).coerceAtLeast(0f)).coerceAtMost(cfg.maxSpeedKts)
            smoothedKts = dKts
            smoothedInit = true
            recentRaw.clear()
            consecutiveOutliers = 0
            val gapPoint = CleanPoint(
                tMs = q.tMs, lat = q.lat, lon = q.lon,
                speedKts = dKts, rawKts = dKts, distM = 0.0,
                headingDeg = q.bearingDeg ?: bearingDeg(last.lat, last.lon, q.lat, q.lon),
                accM = q.accM, hrBpm = q.hrBpm, gap = true
            )
            return FilterEvent.Accepted(gapPoint)
        }

        val still = isStill(q)

        // ---- L2: 최대 수상 속도 · 점프 제거 (lookahead 로 지속 고속 구간 판별) ----
        var sustainedFast = false
        if (vImpl > cfg.maxSpeedKts) {
            if (next != null) {
                val dt2 = (next.tMs - q.tMs) / 1000.0
                val dtTot = (next.tMs - last.tMs) / 1000.0
                if (dt2 > 0.0 && dtTot > 0.0 && dtTot <= 14.0) {
                    val vBack = (haversineM(last.lat, last.lon, next.lat, next.lon) / dtTot * KTS_FROM_MS).toFloat()
                    val v2 = (haversineM(q.lat, q.lon, next.lat, next.lon) / dt2 * KTS_FROM_MS).toFloat()
                    sustainedFast = vBack > cfg.maxSpeedKts * 0.6f && v2 > cfg.maxSpeedKts * 0.35f
                }
            }
            if (!sustainedFast) {
                rejectedSpike++
                return FilterEvent.Rejected("max-speed", vImpl, q.accM)
            }
        }

        // ---- L2b: 가속도 스파이크 ----
        val lv = lastVImpl
        if (!still && !sustainedFast && lv != null && cfg.maxAccelKtsPerSec > 0f &&
            abs(vImpl - lv) / dt.toFloat() > cfg.maxAccelKtsPerSec
        ) {
            rejectedSpike++
            return FilterEvent.Rejected("accel", vImpl, q.accM)
        }

        // ---- L3: Doppler 속도 우선 ----
        val doppler = q.dopplerKts
        val rawKts: Float = if (still && doppler != null) {
            doppler
        } else if (doppler != null && doppler >= 0f) {
            val bigger = max(doppler, vImpl)
            if (abs(doppler - vImpl) <= max(3f, bigger * 0.5f)) doppler else vImpl
        } else {
            vImpl
        }

        // ---- L5: 속도 이상치(Doppler 글리치) 폐기 ----
        val outlierCap = max(smoothedKts * 2.4f, smoothedKts + cfg.outlierMarginKts)
        if (recentRaw.size >= 2 && rawKts > outlierCap && rawKts > 12f && consecutiveOutliers < 2) {
            consecutiveOutliers++
            rejectedOutlier++
            return FilterEvent.Rejected("speed-outlier", rawKts, q.accM)
        }
        consecutiveOutliers = 0

        // ---- L4: 이동평균(EMA) 평활 ----
        val smoothed = if (!smoothedInit) rawKts else smoothedKts + cfg.smoothingAlpha * (rawKts - smoothedKts)
        smoothedInit = true
        smoothedKts = smoothed
        recentRaw.addLast(rawKts)
        while (recentRaw.size > 7) {
            recentRaw.removeFirst()
        }

        val heading = q.bearingDeg ?: bearingDeg(last.lat, last.lon, q.lat, q.lon)
        prev = q
        lastVImpl = if (still) rawKts else vImpl

        val clean = CleanPoint(
            tMs = q.tMs, lat = q.lat, lon = q.lon,
            speedKts = smoothed, rawKts = rawKts, distM = if (still) 0.0 else segM,
            headingDeg = heading, accM = q.accM, hrBpm = q.hrBpm, gap = false
        )
        return FilterEvent.Accepted(clean)
    }
}

/** 두 좌표 사이 거리 (m). 지구 반지름 6,371,008.8 m. */
fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371008.8
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dp = Math.toRadians(lat2 - lat1)
    val dl = Math.toRadians(lon2 - lon1)
    val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
    return 2 * r * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
}

/** (lat1,lon1) → (lat2,lon2) 방위각 (0..360°). */
fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dl = Math.toRadians(lon2 - lon1)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    val deg = Math.toDegrees(atan2(y, x))
    return (((deg % 360.0) + 360.0) % 360.0).toFloat()
}
