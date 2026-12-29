package com.krwind.wear.data

import com.krwind.wear.gps.CleanPoint

/** 기록 중 임시 저장용 한 줄 형식 (순수 Kotlin). 마지막 줄이 쓰다 끊겼으면 그 줄만 버린다. */
object TrackCsv {
    private const val COLS = 12

    fun encode(p: CleanPoint): String = listOf(
        p.tMs, p.lat, p.lon, p.speedKts, p.rawKts, p.distM, p.headingDeg, p.accM, p.hrBpm ?: "", if (p.gap) 1 else 0, p.chipKts ?: "", "e"
    ).joinToString(",")

    fun decode(line: String): CleanPoint? {
        val c = line.split(',')
        // 1.7.1 까지는 칩 속도 칸이 없는 11칸 — 업데이트 전에 끊긴 기록도 그대로 되살린다
        if ((c.size != COLS && c.size != COLS - 1) || c.last() != "e") return null
        return try {
            CleanPoint(
                tMs = c[0].toLong(), lat = c[1].toDouble(), lon = c[2].toDouble(),
                speedKts = c[3].toFloat(), rawKts = c[4].toFloat(), distM = c[5].toDouble(),
                headingDeg = c[6].toFloat(), accM = c[7].toFloat(),
                hrBpm = c[8].toIntOrNull(), gap = c[9] == "1",
                chipKts = if (c.size == COLS) c[10].toFloatOrNull() else null
            )
        } catch (_: NumberFormatException) {
            null
        }
    }
}
