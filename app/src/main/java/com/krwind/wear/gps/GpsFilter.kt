package com.krwind.wear.gps

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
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
    val hrBpm: Int? = null,
    /** GNSS 칩이 스스로 밝힌 속도 오차 (m/s). 모르면 null */
    val speedAccMs: Float? = null
)

/** 5단계 필터를 통과해 기록에 남는 포인트. */
data class CleanPoint(
    val tMs: Long,
    val lat: Double,
    val lon: Double,
    val speedKts: Float,       // L4 평활 후 속도 (표시 · 베스트 계산용)
    val rawKts: Float,         // 평활 전 속도 (Doppler 우선)
    val distM: Double,         // 직전 통과 포인트와의 거리 (공백 뒤 첫 점은 직선 거리, 일시정지 뒤는 0)
    val headingDeg: Float,
    val accM: Float,
    val hrBpm: Int?,
    /** 앞 점과 이어지지 않는 점 (신호가 끊겼거나 위치가 늦게 따라온 자리) — 경로 선도 여기서 끊는다 */
    val gap: Boolean = false,
    /** GPS 칩이 잰 그대로의 속도 (다듬기 전). 모르면 null */
    val chipKts: Float? = null
)

/** 미니앱 SET_DEFS 기본값과 동일: 정확도 15m · 최대 45kts · 가속 5.5kts/s · 평활 0.4 · 포일링 8.0kts */
data class FilterConfig(
    val accGateM: Float = 15f,
    val maxSpeedKts: Float = 45f,
    val maxAccelKtsPerSec: Float = 5.5f,
    val smoothingAlpha: Float = 0.4f,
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
 * 실시간(online) GPS 안티 스파이크 필터.
 *
 *  속도의 기준은 GNSS 칩이 직접 재는 Doppler 속도다. 위치가 튀어도 속도는 튀지 않는다.
 *
 *  L1  정확도 게이트   오차가 15m 를 넘거나 알 수 없는 점, 직전 점과 0.8초 안에 겹친 점,
 *                      움직이는 중인데 좌표가 그대로인(옛 위치가 다시 온) 점은 버린다
 *  L2  위치 튐         칩 속도로 갈 수 없는 거리를 건너뛰면 최대 3번까지 버리고, 계속 그 자리면 거기서 다시 시작한다
 *                      (튄 거리는 더하지 않고 "속도 × 시간" 만큼만 더한다)
 *                      달리는 중에 위치가 늦게 따라온 것이면 새 자리는 맞으므로 남기고, 앞 점과의 선만 끊는다
 *  L3  속도 확인       칩 속도가 최근 몇 초 동안 실제로 움직인 거리와 맞지 않게 크면 움직인 거리로 구한 속도를 쓴다
 *                      칩 속도가 없으면 한 점 사이가 아니라 3~6초 동안 움직인 거리로 구한다
 *  L4  이동평균 평활   EMA(alpha 0.4)
 *
 * 1샘플(≈1초) 늦게 커밋한다. flush() 로 마지막 포인트를 확정한다.
 */
class GpsFilter(private val cfg: FilterConfig = FilterConfig()) {

    private var prev: GpsPoint? = null
    private var pending: GpsPoint? = null
    private var lastRaw = 0f
    private var jumps = 0

    /** 최근 6초 동안 통과한 점 (같은 자리에서 이어진 것만) — 실제로 움직인 속도를 확인하는 데 쓴다 */
    private val window = ArrayDeque<GpsPoint>()

    /** 버린 점까지 포함한 최근 6초 — 꾸준히 움직이는지 판단하는 데만 쓴다 */
    private val seen = ArrayDeque<GpsPoint>()
    private var smoothedInit = false
    private var smoothedKts: Float = 0f

    /** 통과한 클린 트랙 (GPX · 베스트 속도 계산에 사용) */
    val acceptedPoints: MutableList<CleanPoint> = ArrayList()

    var rejectedAccuracy: Int = 0
        private set
    var rejectedSpike: Int = 0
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
            if (movingSteadily()) {
                stillBroken = true
                return false
            }
            // 서 있는데 위치만 튄 것 → 새 자리를 기준으로 계속 정지로 본다
            stillAnchor = q
        }
        return true
    }

    /** 이 점을 새 기준점으로 삼는다 (첫 점 · 긴 공백 뒤 · 다시 시작). */
    private fun anchorAt(q: GpsPoint) {
        prev = q
        lastRaw = min(trustedDoppler(q) ?: 0f, cfg.maxSpeedKts)
        jumps = 0
        window.clear()
        window.addLast(q)
        seen.clear()
        seen.addLast(q)
    }

    /** 칩이 스스로 부정확하다고 밝힌 속도는 쓰지 않는다. */
    private fun trustedDoppler(q: GpsPoint): Float? {
        val d = q.dopplerKts ?: return null
        val a = q.speedAccMs
        return if (d < 0f || d.isNaN() || (a != null && a > MAX_SPEED_ACC_MS)) null else d
    }

    /**
     * 최근 몇 초 동안 지나온 길로 구한 속도. 가장 크게 움직인 한 구간은 빼고 계산해서
     * 위치가 한 번 튀어도 흔들리지 않는다.
     */
    private fun windowKts(): Float? {
        if (window.size < 4) return null
        var m = 0.0
        var big = 0.0
        var bigSec = 0.0
        for (i in 1 until window.size) {
            val d = haversineM(window[i - 1].lat, window[i - 1].lon, window[i].lat, window[i].lon)
            m += d
            if (d > big) {
                big = d
                bigSec = (window[i].tMs - window[i - 1].tMs) / 1000.0
            }
        }
        val sec = (window.last().tMs - window.first().tMs) / 1000.0 - bigSec
        return if (sec < 1.9) null else ((m - big) / sec * KTS_FROM_MS).toFloat()
    }

    /** 칩 속도가 없을 때 쓰는 속도: 위 값과 처음~끝 직선 속도 중 작은 쪽 (제자리 떨림을 속도로 보지 않게). */
    private fun steadyKts(): Float? {
        val path = windowKts() ?: return null
        val a = window.first()
        val b = window.last()
        val net = (haversineM(a.lat, a.lon, b.lat, b.lon) / ((b.tMs - a.tMs) / 1000.0) * KTS_FROM_MS).toFloat()
        return min(path, net)
    }

    /** 한 번 튄 것이 아니라 한 방향으로 꾸준히 움직이고 있는지 (칩 속도가 0 에 붙어 버린 기기를 가려낸다). */
    private fun movingSteadily(): Boolean {
        if (seen.size < 5) return false
        val a = seen.first()
        val b = seen.last()
        val net = haversineM(a.lat, a.lon, b.lat, b.lon)
        var path = 0.0
        var big = 0.0
        for (i in 1 until seen.size) {
            val d = haversineM(seen[i - 1].lat, seen[i - 1].lon, seen[i].lat, seen[i].lon)
            path += d
            big = max(big, d)
        }
        return net > 6.0 && net > path * 0.8 && big < net * 0.4
    }

    /**
     * 새 측정값을 넣는다. 보관 중이던 직전 샘플 1개에 대한 판정 결과(0~2개)를 돌려준다.
     */
    fun add(point: GpsPoint): List<FilterEvent> {
        val events = ArrayList<FilterEvent>(2)

        // ---- L1: accuracy gate ----
        if (point.accM > cfg.accGateM || point.accM <= 0f) {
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
            anchorAt(q)
            smoothedKts = lastRaw
            smoothedInit = true
            val base = CleanPoint(
                tMs = q.tMs, lat = q.lat, lon = q.lon,
                speedKts = 0f, rawKts = 0f, distM = 0.0,
                headingDeg = q.bearingDeg ?: 0f,
                accM = q.accM, hrBpm = q.hrBpm, gap = false, chipKts = q.dopplerKts
            )
            return FilterEvent.Accepted(base)
        }

        val dtMs = q.tMs - last.tMs
        if (dtMs <= 0L) {
            rejectedSpike++
            return FilterEvent.Rejected("dt<=0", 0f, q.accM)
        }
        if (dtMs < MIN_DT_MS) return FilterEvent.Rejected("too-close", 0f, q.accM)
        val dt = dtMs / 1000.0
        val segM = haversineM(last.lat, last.lon, q.lat, q.lon)
        val vImpl = (segM / dt * KTS_FROM_MS).toFloat()

        // 움직이는 중인데 좌표가 똑같다 = 옛 위치를 다시 받은 것. 남기면 다음 구간이 두 배로 빨라 보인다
        if (dtMs <= 3_000L && segM < 0.05 && (trustedDoppler(q) ?: 0f) > 2f) {
            rejectedSpike++
            return FilterEvent.Rejected("stale", 0f, q.accM)
        }

        // 긴 공백 (터널 · 수신 두절): 속도 계산은 새로 시작
        if (dt > cfg.gapSec || breakNext) {
            // 일시정지가 아니라 신호만 끊겼던 것이면, 말이 되는 속도일 때 직선 거리만큼은 더한다
            val bridge = if (!breakNext && dt <= BRIDGE_MAX_SEC && vImpl <= max(lastRaw * 1.6f + 4f, 6f)) segM else 0.0
            breakNext = false
            anchorAt(q)
            val dKts = lastRaw
            smoothedKts = dKts
            smoothedInit = true
            val gapPoint = CleanPoint(
                tMs = q.tMs, lat = q.lat, lon = q.lon,
                speedKts = dKts, rawKts = dKts, distM = bridge,
                headingDeg = q.bearingDeg ?: bearingDeg(last.lat, last.lon, q.lat, q.lon),
                accM = q.accM, hrBpm = q.hrBpm, gap = true, chipKts = q.dopplerKts
            )
            return FilterEvent.Accepted(gapPoint)
        }

        seen.addLast(q)
        while (seen.size > 1 && q.tMs - seen.first().tMs > WINDOW_MS) seen.removeFirst()
        val still = isStill(q)

        val doppler = trustedDoppler(q)
        val dtS = dt.toFloat()

        // ---- L2: 위치 튐 — 지금 속도로는 갈 수 없는 거리를 건너뛴 점 ----
        val base = if (doppler != null && !stillBroken) max(doppler, lastRaw) else lastRaw + 6f
        val reachKts = reachKts(base)
        val reachM = reachKts / KTS_FROM_MS * dt + q.accM * 0.6
        var distAdd = segM
        var lateFix = false
        if (segM > reachM) {
            jumps++
            // 칩 속도는 믿을 수 있으므로 화면 속도는 계속 따라간다
            if (doppler != null) smoothedKts += cfg.smoothingAlpha * (min(doppler, lastRaw + cfg.maxAccelKtsPerSec * dtS) - smoothedKts)
            // 여러 번 이어져도 그 자리면 진짜 그 자리다 → 튄 거리는 빼고 거기서 다시 시작한다
            val settled = next != null && haversineM(q.lat, q.lon, next.lat, next.lon) <=
                reachKts / KTS_FROM_MS * ((next.tMs - q.tMs) / 1000.0).coerceAtLeast(0.0) + q.accM * 0.6
            // 칩 속도로 이미 달리고 있고 다음 점도 거기서 이어지면, 튄 것이 아니라 위치가 늦게 따라온 것이다
            lateFix = settled && doppler != null && doppler >= LATE_FIX_KTS
            if ((jumps <= MAX_JUMPS && !lateFix) || !settled) {
                rejectedSpike++
                return FilterEvent.Rejected("jump", vImpl, q.accM)
            }
            window.clear()
            stillAnchor = null
            stillBroken = false
            distAdd = if (lateFix) min(segM, doppler!! / KTS_FROM_MS * dt) else min(doppler ?: lastRaw, lastRaw + 3f) / KTS_FROM_MS * dt
            lateFix = true
        }
        jumps = 0
        window.addLast(q)
        while (window.size > 1 && q.tMs - window.first().tMs > WINDOW_MS) window.removeFirst()

        // ---- L3: 칩 속도를 실제 움직인 거리로 확인 ----
        val moved = windowKts()
        val net = steadyKts()
        val rawKts: Float = when {
            still && doppler != null -> doppler
            // 칩 속도가 0 에 붙어 버린 기기
            doppler != null && stillBroken -> net ?: doppler
            doppler != null -> {
                val ramp = lastRaw + cfg.maxAccelKtsPerSec * dtS
                var limit = if (moved != null) moved * 1.4f + 3f else ramp
                // 막 출발했을 때는 6초 평균이 아직 느리다 → 이번 구간에서도 그만큼 움직였으면 가속으로 본다
                val moving = vImpl >= doppler * 0.5f
                if (moving) limit = max(limit, ramp)
                if (lateFix) limit = max(limit, doppler)
                when {
                    doppler <= limit -> doppler
                    // 실제로도 움직이고 있으면 한도까지는 바로 따라간다. 여기서 6초 평균(거의 0)을 쓰면
                    // 멈췄다 출발할 때 3~5초 동안 0 으로 보인다 (2026-12-28 차량 기록에서 15번)
                    moving -> limit
                    else -> min(moved ?: lastRaw, limit)
                }
            }
            else -> net ?: lastRaw
        }

        // 떨림 · 튐 때문에 거리가 늘어나지 않게, 속도 × 시간에서 크게 벗어나지 않는 만큼만 더한다
        val expectM = (rawKts + lastRaw) / 2.0 / KTS_FROM_MS * dt
        if (!lateFix) distAdd = if (doppler != null && !stillBroken) {
            distAdd.coerceIn(expectM * 0.85, expectM * 1.1)
        } else {
            min(distAdd, expectM * 1.25 + 0.5 * dt)
        }

        // ---- L4: 이동평균(EMA) 평활 ----
        // 칩이 속도를 정확히 쟀다고 하면 덜 다듬어 화면이 1초쯤 빨리 따라오게 한다
        val sAcc = q.speedAccMs
        val alpha = if (doppler != null && sAcc != null && sAcc in 0.01f..0.6f) max(0.6f, cfg.smoothingAlpha) else cfg.smoothingAlpha
        val smoothed = if (!smoothedInit) rawKts else smoothedKts + alpha * (rawKts - smoothedKts)
        smoothedInit = true
        smoothedKts = smoothed

        val heading = q.bearingDeg ?: bearingDeg(last.lat, last.lon, q.lat, q.lon)
        prev = q
        lastRaw = rawKts

        val clean = CleanPoint(
            tMs = q.tMs, lat = q.lat, lon = q.lon,
            speedKts = smoothed, rawKts = rawKts, distM = if (still) 0.0 else distAdd,
            headingDeg = heading, accM = q.accM, hrBpm = q.hrBpm, gap = lateFix, chipKts = q.dopplerKts
        )
        return FilterEvent.Accepted(clean)
    }

    /** 이 속도일 때 위치만 보고 "말이 된다"고 여기는 가장 빠른 속도 (칩 속도보다 10kt 넘게 빠르면 안 된다) */
    private fun reachKts(base: Float): Double = min(base * 1.6 + 4.0, base + 10.0)

    private companion object {
        const val MAX_JUMPS = 3

        /** 이보다 짧은 간격은 속도를 믿을 수 없다 (1초마다 받으므로 정상 점은 버려지지 않는다) */
        const val MIN_DT_MS = 800L
        const val LATE_FIX_KTS = 8f
        const val BRIDGE_MAX_SEC = 180.0
        const val WINDOW_MS = 6_000L
        const val MAX_SPEED_ACC_MS = 2.5f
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
