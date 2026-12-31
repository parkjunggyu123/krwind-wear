package com.krwind.wear.net

import com.krwind.wear.data.Places
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.data.BestSpeeds
import com.krwind.wear.data.WatchLink
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudTest {
    private fun summary(dist: Double = 20_000.0, sec: Long = 3300, max: Float = 24f, car: Boolean = false) = SessionSummary(
        id = "20261229-130000-Windfoil", sportKey = "Windfoil", sportName = "윈드포일", startTs = 1_798_500_000_000L, elapsedSec = sec, distM = dist,
        maxKts = max, avgKts = 12f, foilPct = 50, pbBroken = false, pbAtStartKts = 0f, trimSuggested = car, trimNote = null,
        best = BestSpeeds(), pointCount = 100, gpxFileName = "a.gpx"
    )

    @Test
    fun 종료_신호에는_정해진_항목만_들어간다() {
        val b = Cloud.finishBody("id", summary(), 1_798_503_600_000L, "광양 풍해인")!!
        assertEquals(setOf("p_id", "p_sport", "p_started", "p_ended", "p_dist_km", "p_minutes", "p_max_kmh", "p_spot"), b.keySet())
        assertEquals(20.0, b.getDouble("p_dist_km"), 0.001)
        assertEquals(55, b.getInt("p_minutes"))
        assertEquals(44.4, b.getDouble("p_max_kmh"), 0.001)
    }

    @Test
    fun 구간_최고를_함께_보내고_최고_속도를_넘지_않는다() {
        val s = summary().copy(best = BestSpeeds(best2sKts = 25f, best5sKts = 23f, best10sKts = 20f))
        val b = Cloud.finishBody("id", s, 1_798_503_600_000L, null)!!
        assertEquals(37.0, b.getDouble("p_best10"), 0.001)
        assertEquals(42.6, b.getDouble("p_best5"), 0.001)
        assertEquals(44.4, b.getDouble("p_best2"), 0.001)
        val l = Cloud.fillList(listOf(s, summary(), s.copy(trimSuggested = true))) { "c-$it" }
        assertEquals(1, l.length())
        assertEquals("c-" + s.id, l.getJSONObject(0).getString("id"))
        assertEquals(37.0, l.getJSONObject(0).getDouble("b10"), 0.001)
    }

    @Test
    fun 메일은_가려서_보여_준다() {
        assertEquals("ho•••@example.com", Cloud.maskEmail("hong@example.com"))
        assertEquals("a•••@x.kr", Cloud.maskEmail("a@x.kr"))
        assertEquals("", Cloud.maskEmail(""))
        assertEquals("별명은 1월 5일부터 바꿀 수 있어요", Cloud.waitText("{\"code\":\"P0001\",\"message\":\"nickname_wait:2027-01-05\"}"))
        assertEquals("별명은 30일에 한 번 바꿀 수 있어요", Cloud.waitText("nickname_wait"))
        assertEquals("글자는 6글자까지예요. 특수 문자는 못 써요", Cloud.lookError(400, "{\"message\":\"bad_text\"}"))
        assertEquals("아직 준비 중이에요. 조금만 기다려 주세요", Cloud.lookError(404, ""))
    }

    @Test
    fun 폰으로_옮길_때_줄였다_풀어도_같다() {
        val b = ByteArray(300_000) { (it * 7 % 251).toByte() }
        assertTrue(WatchLink.unzip(WatchLink.zip(b)).contentEquals(b))
        assertEquals("20261230-063518-Windfoil", WatchLink.idOf("/windlog/session/20261230-063518-Windfoil"))
        assertNull(WatchLink.idOf("/windlog/session/"))
        assertNull(WatchLink.idOf("/other/20261230"))
    }

    @Test
    fun 짧거나_차가_섞인_기록은_랭킹에_안_올린다() {
        assertNull(Cloud.finishBody("id", summary(car = true), 0, null))
        assertNull(Cloud.finishBody("id", summary(sec = 30), 0, null))
        assertNull(Cloud.finishBody("id", summary(dist = 490.0), 0, null))
        assertNotNull(Cloud.finishBody("id", summary(dist = 500.0), 0, null))
        assertNull(Cloud.finishBody("id", summary().copy(water = false), 0, null))
        assertNotNull(Cloud.finishBody("id", summary().copy(water = true), 0, null))
        assertNull(Cloud.finishBody("id", summary(max = 70f), 0, null))
        assertNotNull(Cloud.finishBody("id", summary(), 0, null))
    }

    @Test
    fun 늦은_시작_신호는_보내지_않는다() {
        fun q(fn: String, at: Long, id: String = "a") = JSONObject().put("key", fn).put("fn", fn).put("at", at).put("body", JSONObject().put("p_id", id))
        val now = 100_000_000L
        val s = q("start_session", now - 60_000)
        assertFalse(Cloud.skip(s, listOf(s), now))
        assertTrue(Cloud.skip(s, listOf(s, q("finish_session", now)), now))
        assertFalse(Cloud.skip(s, listOf(s, q("finish_session", now, "b")), now))
        val old = q("start_session", now - 5 * 3_600_000L)
        assertTrue(Cloud.skip(old, listOf(old), now))
        assertFalse(Cloud.skip(q("finish_session", 0), emptyList(), now))
        // 확인을 기다리는 사이 지웠거나 다듬었으면 예전 종료 신호는 버린다
        val f = q("finish_session", now)
        assertTrue(Cloud.skip(f, listOf(f, q("delete_session", now)), now))
        assertFalse(Cloud.skip(f, listOf(q("delete_session", now), f), now))
    }

    @Test
    fun 물_위인지_고르게_20곳을_본다() {
        val sea = 0xffaad3df.toInt()
        val land = 0xfff2efe9.toInt()
        assertTrue(Water.wet(sea) && Water.wet(0xffb4c9ca.toInt()))
        assertFalse(Water.wet(land) || Water.wet(0xffadd19e.toInt()) || Water.wet(0xffffffff.toInt()) || Water.wet(0xffdde2e5.toInt()))
        // 동쪽으로 가는 길. 앞 1,000점은 한자리에 서 있었다
        val stay = List(1000) { doubleArrayOf(34.0, 127.0) }
        val go = List(200) { doubleArrayOf(34.0, 127.0 + it * 0.0005) }
        val p = Water.pick(stay + go)
        assertEquals(20, p.size)
        assertTrue(p[0][1] > 127.0 && p.zipWithNext().all { (a, b) -> b[1] > a[1] })
        fun map(part: Double): (Int, Int, Int) -> ((Int, Int) -> Int)? = { _, x, _ ->
            { px, _ -> if ((x + px / 256.0) / 32768 * 360 - 180 < 127.0 + 0.0995 * part) sea else land }
        }
        assertEquals(true, Water.check(stay + go, map(0.65)))
        assertEquals(false, Water.check(stay + go, map(0.55)))
        assertEquals(null, Water.check(stay + go) { _, _, _ -> null })
        assertEquals(null, Water.check(emptyList(), map(1.0)))
        // 물가의 모래사장은 물로 보고, 물이 멀리 있는 모래밭은 아니다
        val sand = 0xfffff1ba.toInt()
        assertTrue(Water.sand(sand))
        assertFalse(Water.sand(land) || Water.sand(sea) || Water.sand(0xffffffff.toInt()) || Water.sand(0xfffcd6a4.toInt()) && Water.wet(0xfffcd6a4.toInt()))
        val c = Water.at(34.0, 127.0)
        fun beach(gap: Int): (Int, Int, Int) -> ((Int, Int) -> Int)? = { _, _, _ -> { px, _ -> if (px > c[2] + gap || px < c[2] - gap) sea else sand } }
        assertEquals(true, Water.check(listOf(doubleArrayOf(34.0, 127.0)), beach(10)))
        assertEquals(false, Water.check(listOf(doubleArrayOf(34.0, 127.0)), beach(60)))
    }

    @Test
    fun 스팟은_가까운_곳을_종목에_맞게() {
        assertEquals("광양 풍해인", Places.nearest(34.9310, 127.7790, "Windfoil"))
        assertNull(Places.nearest(34.0, 128.5, "Windfoil"))
        assertEquals(20, Places.clubs.size)
    }
}
