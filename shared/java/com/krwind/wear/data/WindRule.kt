package com.krwind.wear.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 바람 알림에서 "타기 좋은 시간"을 찾는 계산. 화면(assets/www/alerts.js 의 runOf)과 똑같은 답을 내야 한다.
 * 방향 칸은 북 0 · 북동 1 · 동 2 … 북서 7, 바람이 불어오는 쪽이다.
 */
object WindRule {
    /** 아침 7시부터 저녁 7시까지만 본다 (18 = 18시부터 19시까지) */
    const val FROM = 7
    const val TO = 18

    /** [a]시부터 [b]시까지. 세기는 m/s, 방향은 도 */
    data class Run(val a: Int, val b: Int, val lo: Double, val hi: Double, val dir: Int, val gust: Double?)

    fun sector(deg: Double): Int = (((deg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8

    /** 조건에 맞게 이어서 부는 가장 긴 시간. [hours]시간이 안 되면 null. 길이가 같으면 이른 쪽 */
    fun find(w: List<Double?>, d: List<Double?>, g: List<Double?>, ms: Int, hours: Int, secs: Set<Int>): Run? {
        var best: IntRange? = null
        var s = -1
        for (h in FROM..TO + 1) {
            val v = if (h <= TO) w.getOrNull(h) else null
            val x = if (h <= TO) d.getOrNull(h) else null
            val ok = v != null && v >= ms && (secs.size >= 8 || x != null && sector(x) in secs)
            if (ok) {
                if (s < 0) s = h
            } else if (s >= 0) {
                if (best == null || h - s > best.last - best.first + 1) best = s until h
                s = -1
            }
        }
        val r = best ?: return null
        if (r.last - r.first + 1 < hours) return null
        val ws = r.map { w[it]!! }
        val ds = r.mapNotNull { d.getOrNull(it) }.map { Math.toRadians(it) }
        val dir = if (ds.isEmpty()) -1 else ((Math.toDegrees(atan2(ds.sumOf { sin(it) }, ds.sumOf { cos(it) })) + 360) % 360).roundToInt() % 360
        return Run(r.first, r.last + 1, ws.min(), ws.max(), dir, r.mapNotNull { g.getOrNull(it) }.maxOrNull())
    }

    private val DIR = listOf("북", "북북동", "북동", "동북동", "동", "동남동", "남동", "남남동", "남", "남남서", "남서", "서남서", "서", "서북서", "북서", "북북서")
    fun dirName(deg: Int): String = if (deg < 0) "" else DIR[((deg + 11.25) / 22.5).toInt() % 16] + "풍"

    private fun part(h: Int) = when {
        h < 12 -> "오전"
        h == 12 -> "낮"
        h < 18 -> "오후"
        else -> "저녁"
    }

    private fun num(h: Int) = (if (h > 12) h - 12 else h).toString() + "시"

    /** "오후 1시~4시", "오전 10시~오후 2시" */
    fun span(a: Int, b: Int): String = "${part(a)} ${num(a)}~" + (if (part(a) == part(b)) "" else part(b) + " ") + num(b)

    fun speed(r: Run): String = r.lo.roundToInt().let { lo -> r.hi.roundToInt().let { hi -> if (lo == hi) "$lo m/s" else "$lo~$hi m/s" } }

    /** 아주 센 날은 "좋아요"라고 하지 않는다 */
    fun fierce(r: Run): Boolean = r.hi >= 14 || (r.gust ?: 0.0) >= 17

    /** 바다 높이(시간별)에서 [near]시에 가장 가까운 만조. 차이가 30cm 도 안 되는 바다는 null. "오후 2시 40분" */
    fun highTide(sea: List<Double?>, near: Double): String? {
        val all = sea.filterNotNull()
        if (all.size < 20 || all.max() - all.min() < .3) return null
        var best: Double? = null
        for (i in 1 until sea.size - 1) {
            val a = sea[i - 1] ?: continue
            val b = sea[i] ?: continue
            val c = sea[i + 1] ?: continue
            if (b <= a || b < c) continue
            val k = a - 2 * b + c
            val h = i + if (k == 0.0) 0.0 else (a - c) / (2 * k)
            if (best == null || abs(h - near) < abs(best - near)) best = h
        }
        val m = ((best ?: return null) * 60).roundToInt().coerceIn(0, 1439)
        val h = m / 60
        return "${if (h < 12) "오전" else "오후"} ${if (h % 12 == 0) 12 else h % 12}시" + (if (m % 60 == 0) "" else " ${m % 60}분")
    }
}
