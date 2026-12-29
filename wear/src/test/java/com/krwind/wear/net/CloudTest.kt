package com.krwind.wear.net

import com.krwind.wear.data.Places
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.data.BestSpeeds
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
    fun 짧거나_차가_섞인_기록은_랭킹에_안_올린다() {
        assertNull(Cloud.finishBody("id", summary(car = true), 0, null))
        assertNull(Cloud.finishBody("id", summary(sec = 30), 0, null))
        assertNull(Cloud.finishBody("id", summary(dist = 40.0), 0, null))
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
    }

    @Test
    fun 스팟은_가까운_곳을_종목에_맞게() {
        assertEquals("광양 풍해인", Places.nearest(34.9310, 127.7790, "Windfoil"))
        assertNull(Places.nearest(34.0, 128.5, "Windfoil"))
        assertEquals(20, Places.clubs.size)
    }
}
