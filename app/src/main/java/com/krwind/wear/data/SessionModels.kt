package com.krwind.wear.data

/** 롤링 베스트 (시간 창 4종 + 거리 창 2종) — 아직 기록이 없으면 null. */
data class BestSpeeds(
    val best2sKts: Float? = null,
    val best5sKts: Float? = null,
    val best10sKts: Float? = null,
    val best20sKts: Float? = null,
    val best100mKts: Float? = null,
    val best500mKts: Float? = null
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
    val gpxFileName: String
) {
    val distNm: Double get() = distM / 1852.0
    val distKm: Double get() = distM / 1000.0
}
