package com.krwind.wear.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnGearTest {
    @Test
    fun 넣은_크기를_웹과_같은_모양으로_적는다() {
        assertEquals("5.4", OwnGear.value("sail", "5.4", ""))
        assertEquals("6.0", OwnGear.value("sail", "6", ""))
        assertEquals("5.25", OwnGear.value("sail", "5.25", ""))
        assertEquals("118L/72cm", OwnGear.value("board", "118", "72"))
        assertEquals("118L/72.5cm", OwnGear.value("board", "118", "72.5"))
        assertEquals("118L", OwnGear.value("board", "118", ""))
        assertEquals("870", OwnGear.value("front", "870", ""))
        assertEquals("82cm", OwnGear.value("mast", "82", ""))
    }

    @Test
    fun 말이_안_되는_크기는_받지_않는다() {
        assertNull(OwnGear.value("sail", "54", ""))
        assertNull(OwnGear.value("board", "118", "720"))
        assertNull(OwnGear.value("board", "5", "72"))
        assertNull(OwnGear.value("front", "", ""))
    }

    @Test
    fun 작은_것부터_한_번씩만() {
        var l = emptyList<String>()
        for (v in listOf("118L/72cm", "85L/61cm", "118L/68cm", "118L/72cm", "102L")) l = OwnGear.add(l, v)
        assertEquals(listOf("85L/61cm", "102L", "118L/68cm", "118L/72cm"), l)
        assertEquals(listOf("5.4", "10.0"), OwnGear.add(OwnGear.add(emptyList(), "10.0"), "5.4"))
    }

    @Test
    fun 지난번에_쓴_장비가_먼저() {
        val own = listOf("5.4", "6.2")
        assertEquals("6.2", OwnGear.current(own, "6.2"))
        assertEquals("5.4", OwnGear.current(own, "6.0"))
        assertEquals("", OwnGear.current(emptyList(), "6.0"))
    }

    @Test
    fun 종목마다_다른_장비가_나온다() {
        fun keys(s: String) = Gear.fieldsFor(s).map { it.key }
        assertEquals(listOf("sail", "board", "front", "back", "angle"), keys("Windfoil"))
        assertEquals(listOf("sail", "board", "fin"), keys("Windsurf"))
        assertEquals(listOf("board"), keys("Surf"))
        assertEquals("보드", Gear.fieldsFor("Surf")[0].label)
        assertEquals("", Gear.fieldsFor("Surf")[0].default)
        assertEquals("115L/72cm", Gear.fieldsFor("SUP")[0].default)
        assertEquals("9.0", OwnGear.value("kite", "9", ""))
    }
}
