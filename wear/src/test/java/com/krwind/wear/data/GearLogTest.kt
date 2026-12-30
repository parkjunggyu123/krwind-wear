package com.krwind.wear.data

import com.krwind.wear.gps.CleanPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GearLogTest {
    private val a = mapOf("sail" to "5.4", "board" to "118L/72cm")
    private val b = mapOf("sail" to "6.2", "board" to "118L/72cm")
    private fun pt(sec: Int, kts: Float, gap: Boolean = false) =
        CleanPoint(sec * 1000L, 34.0, 128.0, kts, kts, if (sec == 0) 0.0 else 5.0, 0f, 5f, null, gap)

    @Test
    fun 바꾸면_칸이_늘고_금방_고치면_그_칸만_바뀐다() {
        val s = listOf(GearPart(0L, a))
        assertEquals(s, GearLog.change(s, 600_000L, a))
        val two = GearLog.change(s, 600_000L, b)
        assertEquals(listOf(0L, 600_000L), two.map { it.tMs })
        assertEquals(b, two[1].gear)
        // 30초 만에 다시 누름 = 잘못 눌러서 고침
        val fix = GearLog.change(two, 630_000L, b + ("board" to "145L"))
        assertEquals(2, fix.size)
        assertEquals("145L", fix[1].gear["board"])
        assertEquals(1, GearLog.change(two, 630_000L, a).size)
        // 시작하자마자 고르면 처음 장비를 고친 것
        assertEquals(listOf(GearPart(0L, b)), GearLog.change(s, 20_000L, b))
        // 안 적고 시작했으면 지금 적은 것이 처음 장비
        assertEquals(listOf(GearPart(0L, b)), GearLog.change(listOf(GearPart(0L, emptyMap())), 900_000L, b))
    }

    @Test
    fun 장비마다_시간_거리_최고_포일링을_나눈다() {
        val pts = (0..100).map { pt(it, 6f) } + (101..150).map { pt(it, 20f, gap = it == 101) }
        val r = GearLog.fill(listOf(GearPart(0L, a), GearPart(101_000L, b)), pts)
        assertEquals(listOf(100L, 49L), r.map { it.sec })
        assertEquals(500.0, r[0].distM, 0.01)
        assertEquals(250.0, r[1].distM, 0.01)
        assertEquals(6f, r[0].maxKts, 0f)
        assertEquals(20f, r[1].maxKts, 0f)
        assertEquals(listOf(0, 100), r.map { it.foilPct })
        assertTrue(GearLog.fill(listOf(GearPart(0L, a)), pts).isEmpty())
    }

    @Test
    fun 다른_장비만_이름으로_보여_준다() {
        assertEquals(listOf("세일 5.4", "세일 6.2"), GearLog.names(listOf(GearPart(0L, a), GearPart(1L, b))))
        assertEquals(listOf("세일 5.4", "안 적음"), GearLog.names(listOf(GearPart(0L, mapOf("sail" to "5.4")), GearPart(1L, emptyMap()))))
    }
}
