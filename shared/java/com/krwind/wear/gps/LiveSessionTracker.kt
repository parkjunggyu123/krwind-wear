package com.krwind.wear.gps

import android.location.Location
import android.os.SystemClock
import com.krwind.wear.data.BestSpeeds
import com.krwind.wear.data.PaddleStats
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.data.Sports
import com.krwind.wear.data.SurfStats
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
    val pointsCount: Int,
    // ---- 패들 종목 (SUP · Kayak · Surfski · Rowing) ----
    val strokes: Int = 0,
    val spm: Int = 0,
    val avgSpm: Int = 0,
    val distPerStrokeM: Double = 0.0,
    val paceSecPerKm: Float? = null,
    val avgPaceSecPerKm: Float? = null,
    val movingPaceSecPerKm: Float? = null,
    val bestPaceSecPerKm: Float? = null,
    val movingKts: Float = 0f,
    // ---- 서핑/파도 종목 (Surf · SUPFoil · ProneFoil · Wakesurf) ----
    val waves: Int = 0,
    val longestWaveM: Double = 0.0,
    val surfSec: Long = 0L,
    val inWave: Boolean = false,
    val isPaddle: Boolean = false,
    val isSurf: Boolean = false,
    /** 쓸 만한 GPS 가 한동안 안 들어옴 → 옛 속도를 계속 보여 주지 않는다 */
    val gpsLost: Boolean = false
)

/**
 * 한 세션의 실시간 계산기 (순수 Kotlin — 서비스가 소유).
 *  - GpsFilter 로 클린 포인트를 받아 거리 · 포일링 시간 · 최고 속도 · PB · 진동 트리거 · 베스트 속도를 갱신
 *  - 패들 종목이면 가속도 · 자이로 피크로 스트로크(총 스트로크 · spm · 스트로크당 거리)와 페이스(평균 · 이동 · 최고)를 계산
 *  - 서핑 종목이면 속도 급상승(최고 속도 대비 42% 임계값 + 히스테리시스)으로 파도 라이딩 구간을 감지
 *  - 윈드포일 · 윈드서핑 · 윙포일 등 나머지 종목의 계산은 이전과 완전히 동일하다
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

    /** 패들 종목(SUP · Kayak · Surfski · Rowing)인지 */
    val isPaddle: Boolean = Sports.isPaddle(sportKey)

    /** 서핑/파도 종목(Surf · SUPFoil · ProneFoil · Wakesurf)인지 */
    val isSurf: Boolean = Sports.isSurfWave(sportKey)

    private val strokeDetector: StrokeDetector? = if (isPaddle) StrokeDetector() else null
    private val waveDetector: WaveDetector? = if (isSurf) WaveDetector() else null

    private var pausedAccumMs = 0L
    private var pausedAtMs: Long? = null
    private var lastCommitTMs = 0L
    private var firstCommit = true
    private var sustainedFastMs = 0L
    private var lastBuzzAtElapsed = Long.MIN_VALUE / 2
    private var lastBuzzKts = 0f
    private var cachedBest: BestSpeeds = BestSpeeds()
    private val rolling = RollingBest()
    private var lastGoodFixElapsed = startElapsedMs

    /** 저장 파일 이름과 같은 세션 id (시작 시각 + 종목) */
    val sessionId: String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(startedAtWallMs)) + "-" + sportKey

    // 패들 전용
    private var movingMs = 0L
    private var movingDistM = 0.0
    private var clockBaseMs: Long? = null
    private var maxSpmSeen = 0
    private val recentSpeeds = ArrayDeque<Float>()
    private var cachedBestPaceSecPerKm: Float? = null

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
        if (pausedAtMs != null) return
        // 보류 중이던 점까지 확정하고 구간을 끊는다 → 쉬는 동안 움직인 거리는 더하지 않는다
        val tail = filter.flush()
        if (tail != null) registerCommit(tail, ArrayList(1))
        filter.markBreak()
        pausedAtMs = elapsedProvider()
    }

    @Synchronized
    fun resume() {
        val p = pausedAtMs ?: return
        pausedAccumMs += elapsedProvider() - p
        pausedAtMs = null
        lastGoodFixElapsed = elapsedProvider()
    }

    @Synchronized
    fun setHr(bpm: Int) {
        hrBpm = bpm
    }

    // ------------------------------------------------------------------ 센서 (패들 스트로크)

    /** 가속도계 샘플 1개 (m/s²). 패들 종목일 때만 스트로크로 센다. true = 이번 샘플로 스트로크 1회 확정. */
    @Synchronized
    fun onAccel(ax: Float, ay: Float, az: Float, tMs: Long): Boolean {
        if (paused) return false
        val d = strokeDetector ?: return false
        val counted = d.onAccel(ax, ay, az, tMs)
        if (counted) afterStroke(tMs)
        return counted
    }

    /** 자이로 샘플 1개 (rad/s). 패들 종목일 때만 스트로크로 센다. */
    @Synchronized
    fun onGyro(gx: Float, gy: Float, gz: Float, tMs: Long): Boolean {
        if (paused) return false
        val d = strokeDetector ?: return false
        val counted = d.onGyro(gx, gy, gz, tMs)
        if (counted) afterStroke(tMs)
        return counted
    }

    private fun afterStroke(tMs: Long) {
        val d = strokeDetector ?: return
        val spmNow = d.currentSpm(tMs)
        if (spmNow > maxSpmSeen) maxSpmSeen = spmNow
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
        if (acc > 0f && acc <= cfg.accGateM) lastGoodFixElapsed = elapsedProvider()

        val point = GpsPoint(
            tMs = fixTimeMs(location),
            lat = location.latitude,
            lon = location.longitude,
            accM = acc,
            dopplerKts = if (location.hasSpeed()) (location.speed * KTS_FROM_MS).toFloat() else null,
            bearingDeg = if (location.hasBearing()) location.bearing else null,
            hrBpm = if (hrBpm > 0) hrBpm else null,
            speedAccMs = if (location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else null
        )
        val events = filter.add(point)
        for (ev in events) {
            if (ev is FilterEvent.Accepted) registerCommit(ev.point, buzzes)
        }
        return buzzes
    }

    /**
     * 측정 시각. location.time 은 위성 시각과 기기 시각이 섞여 들어와 1초 가까이 어긋날 수 있고,
     * 그러면 속도가 튄다. 그래서 간격은 항상 일정하게 흐르는 부팅 후 시각으로 잰다.
     */
    private fun fixTimeMs(location: Location): Long {
        val e = location.elapsedRealtimeNanos / 1_000_000L
        if (e <= 0L) return location.time
        val base = clockBaseMs ?: (location.time - e).also { clockBaseMs = it }
        return base + e
    }

    /** 기록 종료 직전에 호출 — lookahead 로 보류 중이던 마지막 포인트를 확정한다. */
    @Synchronized
    fun finish(): List<BuzzEvent> {
        val buzzes = ArrayList<BuzzEvent>(1)
        val tail = filter.flush()
        if (tail != null) registerCommit(tail, buzzes)
        waveDetector?.finish()
        return buzzes
    }

    @Synchronized
    fun snapshot(): TrackerSnapshot {
        val el = elapsedMs()
        val avgKts = if (el > 0L) (distM / (el / 1000.0) * KTS_FROM_MS).toFloat() else 0f
        val foilPct = if (el > 0L) (foilMs * 100.0 / el).roundToInt().coerceIn(0, 100) else 0

        // ---- 패들 종목 ----
        val sd = strokeDetector
        val strokes = sd?.totalStrokes ?: 0
        val spm = if (isPaddle && !paused) sd?.currentSpm(elapsedProvider()) ?: 0 else 0
        val avgSpm = if (isPaddle && movingMs > 0L && strokes > 0) (strokes / (movingMs / 60000.0)).roundToInt() else 0
        val distPerStroke = if (isPaddle && strokes > 0) distM / strokes else 0.0
        val livePace = if (isPaddle && !paused && recentSpeeds.isNotEmpty()) {
            PaddleStatsCalculator.paceFromKts(recentSpeeds.average().toFloat())
        } else null
        val avgPace = if (isPaddle) PaddleStatsCalculator.avgPaceSecPerKm(el, distM) else null
        val movingPace = if (isPaddle) PaddleStatsCalculator.movingPaceSecPerKm(movingMs, movingDistM) else null
        val movingKts = if (movingMs > 0L) (movingDistM / (movingMs / 1000.0) * KTS_FROM_MS).toFloat() else 0f

        // ---- 서핑 종목 ----
        val wd = waveDetector
        val waves = wd?.totalWaves ?: 0
        val longestWaveM = wd?.longestWaveM ?: 0.0
        val surfMs = (wd?.surfMs ?: 0L) + (wd?.currentRunMs ?: 0L)

        val gpsLost = !paused && elapsedProvider() - lastGoodFixElapsed > GPS_LOST_MS

        return TrackerSnapshot(
            speedKts = if (paused || gpsLost) 0f else filter.currentSpeedKts,
            maxKts = maxKts,
            avgKts = avgKts,
            distM = distM,
            elapsedSec = el / 1000L,
            headingDeg = filter.headingDeg,
            foilPct = foilPct,
            best = cachedBest,
            gpsAccM = lastAccM,
            pointsCount = filter.acceptedPoints.size,
            strokes = strokes,
            spm = spm,
            avgSpm = avgSpm,
            distPerStrokeM = distPerStroke,
            paceSecPerKm = livePace,
            avgPaceSecPerKm = avgPace,
            movingPaceSecPerKm = movingPace,
            bestPaceSecPerKm = cachedBestPaceSecPerKm,
            movingKts = movingKts,
            waves = waves,
            longestWaveM = longestWaveM,
            surfSec = surfMs / 1000L,
            inWave = wd?.inWave ?: false,
            isPaddle = isPaddle,
            isSurf = isSurf,
            gpsLost = gpsLost
        )
    }

    @Synchronized
    fun snapshotPoints(): List<CleanPoint> = ArrayList(filter.acceptedPoints)

    /** 중간 저장용: from 번째부터 새로 확정된 점들만 */
    @Synchronized
    fun pointsSince(from: Int): List<CleanPoint> {
        val all = filter.acceptedPoints
        return if (from >= all.size) emptyList() else ArrayList(all.subList(from, all.size))
    }

    /** final = false 면 진행 중인 파도를 닫지 않는다 (기록 도중 중간 저장). */
    @Synchronized
    fun buildSummary(final: Boolean = true): SessionSummary {
        val el = elapsedMs()
        val elSec = (el / 1000L).coerceAtLeast(1L)
        val avgKts = if (el > 0L) (distM / (el / 1000.0) * KTS_FROM_MS).toFloat() else 0f
        val foilPct = if (el > 0L) (foilMs * 100.0 / el).roundToInt().coerceIn(0, 100) else 0
        val id = sessionId
        val note = if (autoTrimNote && trimSuggested) "차량 이동 등 지속 고속 구간이 감지됨 · 트림 권장" else null

        val paddleStats: PaddleStats? = if (isPaddle) {
            val strokes = strokeDetector?.totalStrokes ?: 0
            PaddleStats(
                strokes = strokes,
                avgSpm = if (movingMs > 0L && strokes > 0) (strokes * 60000.0 / movingMs).toFloat() else 0f,
                maxSpm = maxSpmSeen.toFloat(),
                distPerStrokeM = if (strokes > 0) distM / strokes else 0.0,
                movingSec = movingMs / 1000L,
                movingDistM = movingDistM,
                avgPaceSecPerKm = PaddleStatsCalculator.avgPaceSecPerKm(el, distM),
                movingPaceSecPerKm = PaddleStatsCalculator.movingPaceSecPerKm(movingMs, movingDistM),
                bestPaceSecPerKm = PaddleStatsCalculator.bestPaceSecPerKm(filter.acceptedPoints),
                avgKmh = avgKts * KMH_FROM_KTS.toFloat(),
                movingKmh = if (movingMs > 0L) (movingDistM / (movingMs / 1000.0) * 3.6).toFloat() else 0f,
                maxKmh = maxKts * KMH_FROM_KTS.toFloat()
            )
        } else null

        val surfStats: SurfStats? = if (isSurf) waveDetector?.buildStats(elSec, final) else null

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
            gpxFileName = "$id.gpx",
            paddle = paddleStats,
            surf = surfStats
        )
    }

    private fun registerCommit(cp: CleanPoint, buzzes: MutableList<BuzzEvent>) {
        // 서핑 종목: 확정 포인트마다 파도 라이딩 구간 감지 (다른 종목은 waveDetector 가 null 이라 아무 일 없음)
        rolling.add(cp)
        waveDetector?.onPoint(cp.tMs, cp.speedKts * KMH_FROM_KTS.toFloat(), cp.distM, cp.gap)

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
            // 패들: 1.0 km/h 이상 움직인 시간 · 거리 (평균 이동 페이스 · 평균 spm 의 분모)
            if (cp.speedKts * KMH_FROM_KTS.toFloat() >= PaddleStatsCalculator.PADDLE_STOP_KMH) {
                movingMs += pdtMs
                movingDistM += cp.distM
            }
            // 자동 트림 감지: 34kts(≈62km/h) 이상이 20초 넘게 이어지면 차량 이동으로 본다
            if (cp.speedKts >= cfg.maxSpeedKts * 0.75f) {
                sustainedFastMs += pdtMs
                if (sustainedFastMs >= 20_000L) trimSuggested = true
            } else {
                sustainedFastMs = 0L
            }
        } else {
            sustainedFastMs = 0L
            if (cp.gap) distM += cp.distM
        }

        // 최근 5개 속도 (실시간 페이스 = 5점 평균 속도로 계산)
        recentSpeeds.addLast(cp.speedKts)
        while (recentSpeeds.size > 5) recentSpeeds.removeFirst()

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

        cachedBest = rolling.result()
        if (isPaddle) cachedBestPaceSecPerKm = rolling.bestPaceSecPerKm
    }

    companion object {
        private const val BUZZ_HYSTERESIS_KTS = 0.3f
        private const val GPS_LOST_MS = 8_000L
    }
}
