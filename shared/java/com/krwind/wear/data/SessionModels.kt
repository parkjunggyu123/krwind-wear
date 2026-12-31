package com.krwind.wear.data

/** 롤링 베스트 (시간 창 4종 + 거리 창 2종) — 아직 기록이 없으면 null. */
data class BestSpeeds(
    val best2sKts: Float? = null,
    val best5sKts: Float? = null,
    val best10sKts: Float? = null,
    val best20sKts: Float? = null,
    val best100mKts: Float? = null,
    val best500mKts: Float? = null
) {
    /** 예전 버전이 저장한 기록을 보여 줄 때: 구간 최고가 최고 속도를 넘지 않게 (저장값은 그대로 둔다) */
    fun upTo(maxKts: Float): BestSpeeds = if (maxKts <= 0f) this else BestSpeeds(
        best2sKts?.coerceAtMost(maxKts), best5sKts?.coerceAtMost(maxKts), best10sKts?.coerceAtMost(maxKts),
        best20sKts?.coerceAtMost(maxKts), best100mKts?.coerceAtMost(maxKts), best500mKts?.coerceAtMost(maxKts)
    )
}

/**
 * 패들 종목(SUP · Kayak · Surfski · Rowing) 전용 통계.
 *  페이스는 모두 초/km (5:58 → 358f), 속도는 km/h.
 *  스트로크는 워치 가속도 · 자이로 센서 피크 감지(0.3초 미만 노이즈 제외)로 센 값이다.
 */
data class PaddleStats(
    val strokes: Int = 0,
    val avgSpm: Float = 0f,
    val maxSpm: Float = 0f,
    val distPerStrokeM: Double = 0.0,
    val movingSec: Long = 0L,
    val movingDistM: Double = 0.0,
    val avgPaceSecPerKm: Float? = null,
    val movingPaceSecPerKm: Float? = null,
    val bestPaceSecPerKm: Float? = null,
    val avgKmh: Float = 0f,
    val movingKmh: Float = 0f,
    val maxKmh: Float = 0f
)

/**
 * 서핑/파도 종목(Surf · SUPFoil · ProneFoil · Wakesurf) 전용 통계.
 *  파도 = 최고 속도의 42% 이상(최소 7.5 km/h)으로 5초 · 25m 이상 이어진 구간.
 */
data class SurfStats(
    val waves: Int = 0,
    val longestWaveM: Double = 0.0,
    val longestWaveSec: Float = 0f,
    val maxKmh: Float = 0f,
    val surfSec: Float = 0f,
    val sessionSec: Long = 0L
)

/** 저장된 세션 1건의 요약 (tracks/index.json 에 들어간다). */
data class SessionSummary(
    val id: String,
    val sportKey: String,
    val sportName: String,
    val startTs: Long,
    val elapsedSec: Long,
    val distM: Double,
    val maxKts: Float,
    val avgKts: Float,
    val foilPct: Int,
    val pbBroken: Boolean,
    val pbAtStartKts: Float,
    val trimSuggested: Boolean,
    val trimNote: String?,
    val best: BestSpeeds,
    val pointCount: Int,
    val gpxFileName: String,
    val paddle: PaddleStats? = null,
    val surf: SurfStats? = null,
    /** 이 기록에 쓴 장비 (예: sail=6.0, board=115L/72cm). 예전 기록에는 없다. */
    val gear: Map<String, String>? = null,
    /** 기록하는 동안의 배터리. 예전 기록에는 없다. */
    val battery: BatteryUse? = null,
    /** 타는 중에 장비를 바꿨을 때만: 구간마다 쓴 장비 (첫 칸 = [gear]). 안 바꿨거나 예전 기록이면 비어 있다. */
    val gearLog: List<GearPart> = emptyList(),
    /** 물 위에서 탄 기록인지 (지도로 확인한 답). 아직 확인하지 않았으면 null */
    val water: Boolean? = null
) {
    val distNm: Double get() = distM / 1852.0
    val distKm: Double get() = distM / 1000.0
}
