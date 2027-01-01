package com.krwind.wear.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindRuleTest {
    private val south = setOf(3, 4, 5)
    private val all = (0..7).toSet()
    private fun day(v: Double, vararg p: Pair<IntRange, Double>): List<Double?> = List(24) { h -> p.firstOrNull { h in it.first }?.second ?: v }

    @Test fun 방향_칸() {
        listOf(0.0 to 0, 22.4 to 0, 22.5 to 1, 180.0 to 4, 157.5 to 4, 157.4 to 3, 202.5 to 5, 337.5 to 0, 359.9 to 0, 360.0 to 0, -45.0 to 7).forEach { (d, s) -> assertEquals("$d", s, WindRule.sector(d)) }
    }

    @Test fun 정남풍이_아니어도_남동부터_남서까지() {
        for (d in listOf(113.0, 135.0, 180.0, 210.0, 247.0)) assertTrue("$d", WindRule.find(day(2.0, 13..15 to 7.0), day(d), day(9.0), 6, 2, south) != null)
        for (d in listOf(112.0, 248.0, 0.0, 300.0)) assertNull("$d", WindRule.find(day(2.0, 13..15 to 7.0), day(d), day(9.0), 6, 2, south))
    }

    @Test fun 이어서_부는_가장_긴_시간() {
        val r = WindRule.find(day(2.0, 8..9 to 8.0, 13..15 to 7.0), day(190.0), day(9.0), 6, 2, all)!!
        assertEquals(13 to 16, r.a to r.b)
        assertEquals("오후 1시~4시", WindRule.span(r.a, r.b))
        // 길이가 같으면 이른 쪽
        assertEquals(8, WindRule.find(day(2.0, 8..9 to 8.0, 14..15 to 9.0), day(190.0), day(9.0), 6, 2, all)!!.a)
        // 시간이 모자라면 없음, 딱 맞으면 있음
        assertNull(WindRule.find(day(2.0, 13..14 to 7.0), day(190.0), day(9.0), 6, 3, all))
        assertTrue(WindRule.find(day(2.0, 13..15 to 6.0), day(190.0), day(9.0), 6, 3, all) != null)
    }

    @Test fun 새벽과_밤은_안_본다() {
        assertNull(WindRule.find(day(2.0, 0..6 to 9.0, 19..23 to 9.0), day(180.0), day(9.0), 6, 1, all))
        val r = WindRule.find(day(9.0), day(180.0), day(9.0), 6, 3, all)!!
        assertEquals("오전 7시~저녁 7시", WindRule.span(r.a, r.b))
    }

    @Test fun 도중에_방향이_바뀌면_끊는다() {
        val d = List<Double?>(24) { if (it in 12..13) 180.0 else 20.0 }
        assertEquals(12 to 14, WindRule.find(day(8.0), d, day(9.0), 6, 2, south)!!.let { it.a to it.b })
        assertNull(WindRule.find(day(8.0), d, day(9.0), 6, 3, south))
    }

    @Test fun 빠진_자료가_있어도_안_멈춘다() {
        assertNull(WindRule.find(List(24) { null }, List(24) { null }, List(24) { null }, 6, 1, all))
        assertNull(WindRule.find(emptyList(), emptyList(), emptyList(), 6, 1, all))
        val r = WindRule.find(day(8.0), List(24) { null }, emptyList(), 6, 1, all)!!
        assertEquals("", WindRule.dirName(r.dir))
        assertNull(WindRule.find(day(8.0), List(24) { null }, emptyList(), 6, 1, south))
    }

    @Test fun 북풍의_평균은_남풍이_아니다() {
        val d = List<Double?>(24) { if (it % 2 == 0) 350.0 else 10.0 }
        assertEquals("북풍", WindRule.dirName(WindRule.find(day(8.0), d, day(9.0), 6, 2, all)!!.dir))
        assertEquals("남남서풍", WindRule.dirName(200)); assertEquals("북풍", WindRule.dirName(355)); assertEquals("북북서풍", WindRule.dirName(340))
    }

    @Test fun 글자() {
        assertEquals("오전 10시~오후 2시", WindRule.span(10, 14)); assertEquals("오전 11시~낮 12시", WindRule.span(11, 12)); assertEquals("낮 12시~오후 3시", WindRule.span(12, 15))
        val r = WindRule.Run(13, 16, 6.6, 9.2, 180, 12.0)
        assertEquals("7~9 m/s", WindRule.speed(r)); assertEquals("7 m/s", WindRule.speed(r.copy(hi = 7.3)))
        assertFalse(WindRule.fierce(r)); assertTrue(WindRule.fierce(r.copy(gust = 17.5))); assertTrue(WindRule.fierce(r.copy(hi = 14.0)))
    }

    @Test fun 만조() {
        val sea = List<Double?>(24) { kotlin.math.cos((it - 14.67) / 12.42 * 2 * Math.PI) }
        assertTrue(WindRule.highTide(sea, 14.0)!!.let { it in listOf("오후 2시 39분", "오후 2시 40분", "오후 2시 41분") })
        assertTrue(WindRule.highTide(sea, 3.0)!!.startsWith("오전 2시"))
        assertNull(WindRule.highTide(sea.map { it!! * .1 }, 14.0)); assertNull(WindRule.highTide(List(24) { null }, 14.0)); assertNull(WindRule.highTide(emptyList(), 1.0))
    }
}
