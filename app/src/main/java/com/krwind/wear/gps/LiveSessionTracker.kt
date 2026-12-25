package com.krwind.wear.gps

import android.location.Location
import android.os.SystemClock
import com.krwind.wear.data.BestSpeeds
import com.krwind.wear.data.SessionSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** 진동 알림 1회분 — isPb 면 "PB 갱신", 아니면 "세션 최고 갱신". */
data class BuzzEvent(val isPb: Boolean, val kts: Float)

/** UI 가 4Hz 로 읽어 가는 실시간 스냅샷. */
data class TrackerSnapshot(
    val speedKts: Float,
    val maxKts: Float,
    val avgKts: Float,
    val distM: Double,
    val elapsedSec: Long,
    val headingDeg: Float,
    val foilPct: Int,
    val best: BestSpeeds,
    val gpsAccM: Float,
    val pointsCount: Int
)

/**
 * 한 세션의 실시간 계산기 (순수 Kotlin — 서비스가 소유).
 *  - GpsFilter 로 클린 포인트를 받아 거리 · 포일링 시간 · 최고 속도 · PB · 진동 트리거 · 베스트 속도를 갱신
 *  - 시간은 SystemClock.elapsedRealtime 기준(일시정지 시간 제외)
 *  - LocationCallback(메인 스레드)과 250ms 티커(Dispatchers.Default)가 함께 쓰므로 모든 공개 메서드는 @Synchronized
 */
class LiveSessionTracker(
    val sportKey: String,
    val sportName: String,
    val pbAtStartKts: Float,
    private val buzzMinKts: Float = 10f,
    private val autoTrimNote: Boolean = true,
    private val buzzCooldownMs: Long = 5000L,
    private val cfg: FilterConfig = FilterConfig(),
    private val elapsedProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val filter = GpsFilter(cfg)
    private val startElapsedMs = elapsedProvider()
    private val startedAtWallMs = System.currentTimeMillis()

    private var pausedAccumMs = 0L
    private var pausedAtMs: Long? = null
    private var lastCommitTMs = 0L
    private var firstCommit = true
    private var sustainedFastMs = 0L
    private var lastBuzzAtElapsed = Long.MIN_VALUE / 2
    private var lastBuzzKts = 0f
    private var cachedBest: BestSpeeds = BestSpeeds()

    var maxKts = 0f
        private set
    var distM = 0.0
        private set
    var foilMs = 0L
        private set
    var hrBpm = 0
        private set
    var lastAccM = 0f
        private set
    var trimSuggested = false
        private set
    var pbBroken = false
        private set
    var buzzCount = 0
        private set
    var lastBuzz: BuzzEvent? = null
        private set

    val paused: Boolean get() = pausedAtMs != null

    @Synchronized
    fun elapsedMs(now: Long = elapsedProvider()): Long {
        val p = pausedAtMs
        val pauseNow = if (p != null) (now - p) else 0L
        return (now - startElapsedMs - pausedAccumMs - pauseNow).coerceAtLeast(0L)
    }

    @Synchronized
    fun pause() {
        if (pausedAtMs == null) pausedAtMs = elapsedProvider()
    }

    @Synchronized
    fun resume() {
        val p = pausedAtMs ?: return
        pausedAccumMs += elapsedProvider() - p
        pausedAtMs = null
    }

    @Synchronized
    fun setHr(bpm: Int) {
        hrBpm = bpm
    }

    /**
     * 새 Location 을 필터에 넣고, 이번에 새로 확정된 포인트로 통계를 갱신한다.
     * 이번 호출에서 울려야 할 진동 이벤트(0~1개)를 돌려준다.
     */
    @Synchronized
    fun onLocation(location: Location): List<BuzzEvent> {
        val buzzes = ArrayList<BuzzEvent>(1)
        val acc = if (location.hasAccuracy()) location.accuracy else 0f
        lastAccM = acc
        if (paused) return buzzes

        val point = GpsPoint(
            tMs = location.time,
            lat = location.latitude,
            lon = location.longitude,
            accM = acc,
            dopplerKts = if (location.hasSpeed()) (location.speed * KTS_FROM_MS).toFloat() else null,
            bearingDeg = if (location.hasBearing()) location.bearing else null,
            hrBpm = if (hrBpm > 0) hrBpm else null
        )
        val events = filter.add(point)
        for (ev in events) {
            if (ev is FilterEvent.Accepted) registerCommit(ev.point, buzzes)
        }
        return buzzes
    }

    /** 기록 종료 직전에 호출 — lookahead 로 보류 중이던 마지막 포인트를 확정한다. */
    @Synchronized
    fun finish(): List<BuzzEvent> {
        val buzzes = ArrayList<BuzzEvent>(1)
        val tail = filter.flush()
        if (tail != null) registerCommit(tail, buzzes)
        return buzzes
    }

    @Synchronized
    fun snapshot(): TrackerSnapshot {
        val el = elapsedMs()
        val avgKts = if (el > 0L) (distM / (el / 1000.0) * KTS_FROM_MS).toFloat() else 0f
        val foilPct = if (el > 0L) (foilMs * 100.0 / el).roundToInt().coerceIn(0, 100) else 0
        return TrackerSnapshot(
            speedKts = if (paused) 0f else filter.currentSpeedKts,
            maxKts = maxKts,
            avgKts = avgKts,
            distM = distM,
            elapsedSec = el / 1000L,
            headingDeg = filter.headingDeg,
            foilPct = foilPct,
            best = cachedBest,
            gpsAccM = lastAccM,
            pointsCount = filter.acceptedPoints.size
        )
    }

    @Synchronized
    fun snapshotPoints(): List<CleanPoint> = ArrayList(filter.acceptedPoints)

    @Synchronized
    fun buildSummary(): SessionSummary {
        val el = elapsedMs()
        val elSec = (el / 1000L).coerceAtLeast(1L)
        val avgKts = if (el > 0L) (distM / (el / 1000.0) * KTS_FROM_MS).toFloat() else 0f
        val foilPct = if (el > 0L) (foilMs * 100.0 / el).roundToInt().coerceIn(0, 100) else 0
        val id = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(startedAtWallMs)) + "-" + sportKey
        val note = if (autoTrimNote && trimSuggested) "차량 이동 등 지속 고속 구간이 감지됨 · 트림 권장" else null
        return SessionSummary(
            id = id,
            sportKey = sportKey,
            sportName = sportName,
            startTs = startedAtWallMs,
            elapsedSec = elSec,
            distM = distM,
            maxKts = maxKts,
            avgKts = avgKts,
            foilPct = foilPct,
            pbBroken = maxKts > pbAtStartKts && maxKts > 0f,
            pbAtStartKts = pbAtStartKts,
            trimSuggested = trimSuggested,
            trimNote = note,
            best = cachedBest,
            pointCount = filter.acceptedPoints.size,
            gpxFileName = "$id.gpx"
        )
    }

    private fun registerCommit(cp: CleanPoint, buzzes: MutableList<BuzzEvent>) {
        if (firstCommit) {
            firstCommit = false
            lastCommitTMs = cp.tMs
            return
        }
        val pdtMs = cp.tMs - lastCommitTMs
        lastCommitTMs = cp.tMs

        if (!cp.gap && pdtMs > 0L && pdtMs <= (cfg.gapSec * 1000.0).toLong()) {
            distM += cp.distM
            if (cp.speedKts >= cfg.foilKts) foilMs += pdtMs
            // 자동 트림 감지: 34kts(≈62km/h) 이상이 20초 넘게 이어지면 차량 이동으로 본다
            if (cp.speedKts >= cfg.maxSpeedKts * 0.75f) {
                sustainedFastMs += pdtMs
                if (sustainedFastMs >= 20_000L) trimSuggested = true
            } else {
                sustainedFastMs = 0L
            }
        } else {
            sustainedFastMs = 0L
        }

        if (cp.speedKts > maxKts) {
            maxKts = cp.speedKts
            val isPb = cp.speedKts > pbAtStartKts
            if (isPb) pbBroken = true

            val nowElapsed = elapsedMs()
            val aboveMin = cp.speedKts >= buzzMinKts
            val improved = lastBuzzKts <= 0f || cp.speedKts >= lastBuzzKts + BUZZ_HYSTERESIS_KTS
            val cooled = (nowElapsed - lastBuzzAtElapsed) >= buzzCooldownMs
            if (aboveMin && improved && cooled) {
                lastBuzzAtElapsed = nowElapsed
                lastBuzzKts = cp.speedKts
                val ev = BuzzEvent(isPb, cp.speedKts)
                lastBuzz = ev
                buzzCount++
                buzzes.add(ev)
            }
        }

        cachedBest = BestSpeedsCalculator.compute(filter.acceptedPoints)
    }

    companion object {
        private const val BUZZ_HYSTERESIS_KTS = 0.3f
    }
}
