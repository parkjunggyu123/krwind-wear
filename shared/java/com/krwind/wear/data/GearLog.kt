package com.krwind.wear.data

import com.krwind.wear.gps.CleanPoint
import com.krwind.wear.gps.FilterConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * 타는 중에 장비를 바꾼 기록의 한 구간: [tMs] 부터 [gear] 를 썼다.
 * 나머지 숫자는 저장할 때 이동 경로로 계산해 둔다 (워치에서 바로 보여 주려고).
 */
data class GearPart(
    val tMs: Long,
    val gear: Map<String, String>,
    val sec: Long = 0L,
    val distM: Double = 0.0,
    val maxKts: Float = 0f,
    val foilSec: Long = 0L
) {
    val foilPct: Int get() = if (sec > 0L) (foilSec * 100L / sec).toInt().coerceIn(0, 100) else 0
}

object GearLog {
    const val MAX = 12

    /** 바꾼 지 1분이 안 돼 또 바꾸면 잘못 눌러서 고친 것으로 본다 */
    private const val FIX_MS = 60_000L

    /** 기록 중에 [gear] 로 바꿨을 때의 새 구간 목록. 첫 칸은 시작할 때 쓴 장비다. */
    fun change(log: List<GearPart>, nowMs: Long, gear: Map<String, String>): List<GearPart> {
        val g = gear.filterValues { it.isNotEmpty() }
        val last = log.lastOrNull() ?: return listOf(GearPart(nowMs, g))
        if (last.gear == g) return log
        // 처음에 장비를 안 적었으면 지금 적은 것이 처음부터 쓴 장비다
        if (nowMs - last.tMs >= FIX_MS && last.gear.isNotEmpty() && log.size < MAX) return log + GearPart(nowMs, g)
        val before = log.dropLast(1)
        return if (before.lastOrNull()?.gear == g) before else before + last.copy(gear = g)
    }

    /** 구간마다 시간 · 거리 · 최고 속도 · 포일링을 채운다 */
    fun fill(log: List<GearPart>, points: List<CleanPoint>, cfg: FilterConfig = FilterConfig()): List<GearPart> {
        if (log.size < 2) return emptyList()
        val ms = LongArray(log.size)
        val foil = LongArray(log.size)
        val dist = DoubleArray(log.size)
        val top = FloatArray(log.size)
        var k = 0
        for ((i, p) in points.withIndex()) {
            while (k < log.size - 1 && p.tMs >= log[k + 1].tMs) k++
            if (p.speedKts > top[k]) top[k] = p.speedKts
            if (i == 0) continue
            dist[k] += p.distM
            val dt = p.tMs - points[i - 1].tMs
            if (p.gap || dt <= 0L) continue
            ms[k] += dt
            if (p.speedKts >= cfg.foilKts) foil[k] += dt
        }
        return log.mapIndexed { i, x -> x.copy(sec = ms[i] / 1000L, distM = dist[i], maxKts = top[i], foilSec = foil[i] / 1000L) }
    }

    /** 구간끼리 다른 장비만 남긴 이름: "세일 5.4", "배 118L". 서로 다른 것이 없으면 전부 적는다 */
    fun names(log: List<GearPart>): List<String> {
        val diff = Gear.KEYS.filter { k -> log.map { it.gear[k].orEmpty() }.distinct().size > 1 }
        return log.map { x -> diff.mapNotNull { k -> x.gear[k]?.takeIf { it.isNotEmpty() }?.let { Gear.named(k, it) } }.joinToString(" · ").ifEmpty { "안 적음" } }
    }

    fun toJson(log: List<GearPart>): JSONArray {
        val out = JSONArray()
        for (x in log) {
            val g = JSONObject()
            for ((k, v) in x.gear) if (v.isNotEmpty()) g.put(k, v)
            out.put(JSONObject().put("t", x.tMs).put("gear", g).put("sec", x.sec).put("m", x.distM).put("max", x.maxKts.toDouble()).put("foil", x.foilSec))
        }
        return out
    }

    fun fromJson(a: JSONArray?): List<GearPart> {
        if (a == null) return emptyList()
        val out = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optLong("t") > 0L }.map { o ->
            val g = o.optJSONObject("gear") ?: JSONObject()
            GearPart(
                o.optLong("t"), Gear.KEYS.filter { g.optString(it, "").isNotEmpty() }.associateWith { g.optString(it) },
                o.optLong("sec"), o.optDouble("m", 0.0), o.optDouble("max", 0.0).toFloat(), o.optLong("foil")
            )
        }.sortedBy { it.tMs }.take(MAX)
        return if (out.size < 2) emptyList() else out
    }
}
