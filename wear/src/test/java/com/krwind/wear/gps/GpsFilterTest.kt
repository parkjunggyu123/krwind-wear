package com.krwind.wear.gps

import com.krwind.wear.data.TrackCsv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos

/**
 * 실제 기록에서 나온 문제를 다시 만들어 보는 시험.
 * 시간 간격 · 이동 거리만 실제와 같고, 자리는 바다 위 임의의 점이다 (실제 위치는 저장소에 올리지 않는다).
 */
class GpsFilterTest {

    /** 한 줄로 이동하는 기록을 만든다. */
    private class Track(private val kts: Float = 0f) {
        val filter = GpsFilter()
        var t = 1_000_000L
        var m = 0.0

        /** dtSec 뒤에 [move] m 앞으로. chip = 칩이 잰 속도(kt) */
        fun go(dtSec: Double, move: Double, chip: Float? = kts, side: Double = 0.0, sAcc: Float? = null): Track {
            t += (dtSec * 1000).toLong()
            m += move
            filter.add(GpsPoint(t, 34.0 + m / 111_195.0, 128.5 + side / (111_195.0 * cos(Math.toRadians(34.0))), 9f, chip, 0f, null, sAcc))
            return this
        }

        fun end(): List<CleanPoint> {
            filter.flush()
            return filter.acceptedPoints
        }
    }

    /** 다른 앱이 하듯 두 점 사이 거리 ÷ 시간으로 구한 가장 빠른 속도 (선이 끊긴 곳은 뺀다) */
    private fun positionMax(p: List<CleanPoint>): Double = p.zipWithNext().filter { !it.second.gap }.maxOf { (a, b) ->
        haversineM(a.lat, a.lon, b.lat, b.lon) / ((b.tMs - a.tMs) / 1000.0) * KTS_FROM_MS
    }

    /** 2026-12-28 08:18:39 — 멈춰 있는 것으로 나오다 4.3초 만에 88m 건너뜀 (실제 속도는 약 22.5kt) */
    @Test
    fun 멈춤에서_갑자기_건너뛰면_선을_끊고_속도로_세지_않는다() {
        val tr = Track()
        repeat(5) { tr.go(7.0, 0.2, 0f) }
        tr.go(4.33, 88.4, 22.5f)
        repeat(12) { tr.go(1.0, 11.8, 22.8f) }
        val p = tr.end()
        assertTrue("위치로 구한 최고 " + positionMax(p), positionMax(p) < 27.0)
        assertTrue("기록 최고 " + p.maxOf { it.speedKts }, p.maxOf { it.speedKts } < 24f)
        assertEquals("늦게 따라온 자리에서 한 번만 끊긴다", 1, p.count { it.gap })
        assertTrue("달리는 점은 버리지 않는다", p.size >= 17)
        assertTrue("88m 를 통째로 더하지 않는다", p.first { it.gap }.distM < 55.0)
    }

    /** 2026-12-28 08:19:43 — 같은 좌표가 0.45초 만에 다시 와서 다음 구간이 47.8kt 로 계산됨 (실제 약 14kt) */
    @Test
    fun 같은_좌표가_다시_오면_버리고_최고속도에_넣지_않는다() {
        val tr = Track()
        repeat(5) { tr.go(1.0, 0.0, 0f) }
        tr.go(1.0, 10.5, 7f).go(1.0, 15.3, 10f).go(0.45, 0.0, 10f).go(0.55, 13.5, 14f)
        for (m in listOf(7.3, 7.4, 7.8, 8.0, 8.1, 8.2, 8.2)) tr.go(1.0, m, (m * KTS_FROM_MS).toFloat())
        val p = tr.end()
        assertTrue(p.zipWithNext().all { (a, b) -> b.tMs - a.tMs >= 800L })
        assertTrue("위치로 구한 최고 " + positionMax(p), positionMax(p) < 32.0)
        assertTrue("기록 최고 " + p.maxOf { it.speedKts }, p.maxOf { it.speedKts } < 17f)
    }

    /** 1초 간격이어도 움직이는 중에 좌표가 그대로면 옛 위치다 */
    @Test
    fun 움직이는_중의_옛_위치는_버린다() {
        val tr = Track()
        repeat(10) { tr.go(1.0, 10.0, 19.4f) }
        tr.go(1.0, 0.0, 19.4f).go(1.0, 20.0, 19.4f)
        repeat(5) { tr.go(1.0, 10.0, 19.4f) }
        val p = tr.end()
        assertTrue(positionMax(p) < 20.0)
        assertEquals(19.4f, p.last().speedKts, 0.5f)
    }

    @Test
    fun 한_번_튀었다_돌아온_점은_버린다() {
        val tr = Track()
        repeat(10) { tr.go(1.0, 10.0, 19.4f) }
        tr.go(1.0, 10.0, 19.4f, side = 80.0)
        repeat(10) { tr.go(1.0, 10.0, 19.4f) }
        val p = tr.end()
        assertTrue(positionMax(p) < 21.0)
        assertFalse(p.any { it.gap })
    }

    @Test
    fun 빠른_출발을_늦지_않게_따라간다() {
        val tr = Track()
        repeat(8) { tr.go(1.0, 0.0, 0f) }
        var v = 0f
        repeat(5) { v += 5f; tr.go(1.0, v / KTS_FROM_MS, v, sAcc = 0.3f) }
        repeat(3) { tr.go(1.0, 25.0 / KTS_FROM_MS, 25f, sAcc = 0.3f) }
        val p = tr.end()
        val at = p[p.size - 4]
        assertTrue("25kt 에 닿았을 때 화면 " + at.speedKts, at.speedKts > 19f)
        assertTrue(p.maxOf { it.speedKts } <= 25.2f)
    }

    @Test
    fun 바람을_타고_달린_거리와_최고속도는_그대로다() {
        val tr = Track()
        repeat(600) { i -> val v = 20 + (if (i % 60 < 30) i % 30 else 30 - i % 30) * 0.3; tr.go(1.0, v / KTS_FROM_MS, v.toFloat()) }
        val p = tr.end()
        assertEquals(tr.m, p.sumOf { it.distM } + 20.0 / KTS_FROM_MS, tr.m * 0.01)
        assertEquals(29f, p.maxOf { it.speedKts }, 0.8f)
        assertFalse(p.any { it.gap })
    }

    @Test
    fun 임시_저장은_예전_형식도_읽는다() {
        val a = CleanPoint(1L, 34.0, 128.0, 1f, 1f, 1.0, 0f, 5f, null, true, 7.5f)
        assertEquals(a, TrackCsv.decode(TrackCsv.encode(a)))
        val old = TrackCsv.decode("1,34.0,128.0,1.0,1.0,1.0,0.0,5.0,,1,e")
        assertTrue(old != null && old.gap && old.chipKts == null && abs(old.lat - 34.0) < 1e-9)
    }

    @Test
    fun 구간_최고는_순간_최고보다_클_수_없다() {
        val tr = Track()
        repeat(60) { i -> tr.go(1.0, 8.2 + (i % 3) * 0.6, 15f) }
        val best = RollingBest()
        val p = tr.end()
        p.forEach { best.add(it) }
        val top = p.maxOf { it.speedKts }
        assertTrue(best.result().best2sKts!! <= top && best.result().best100mKts!! <= top)
    }

    /** 2026-12-28 저녁 기록 — 멈췄다 출발할 때 칩은 10kt 인데 화면은 3~5초 동안 0~1kt 였다 */
    @Test
    fun 멈췄다_출발하면_바로_따라간다() {
        val tr = Track()
        repeat(20) { tr.go(1.0, 0.0, 0f, sAcc = 0.3f) }
        // (위치로 구한 속도, 칩 속도) — 위치가 칩보다 조금 늦게 움직이기 시작한다
        for ((pos, chip) in listOf(2.8 to 4.6f, 6.8 to 8.3f, 9.7 to 9.9f, 10.7 to 10.9f, 9.9 to 9.5f, 8.5 to 8.2f)) {
            tr.go(1.0, pos / KTS_FROM_MS, chip, sAcc = 0.3f)
        }
        val p = tr.end()
        val start = p.drop(20)
        assertTrue("2초째 " + start[1].speedKts, start[1].speedKts > 4.5f)
        assertTrue("3초째 " + start[2].speedKts, start[2].speedKts > 7.5f)
        assertTrue("거리 " + start.sumOf { it.distM } + " / " + tr.m, start.sumOf { it.distM } > tr.m * 0.95)
    }

    /** 서 있는데 칩만 빠르다고 하는 경우에는 여전히 믿지 않는다 */
    @Test
    fun 서_있는데_칩만_빠르면_믿지_않는다() {
        val tr = Track()
        repeat(20) { tr.go(1.0, 0.0, 0f) }
        repeat(6) { i -> tr.go(1.0, if (i % 2 == 0) 0.8 else -0.8, 15f) }
        assertTrue(tr.end().maxOf { it.speedKts } < 3.5f)
    }
}
