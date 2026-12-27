package com.krwind.wear.data

/**
 * 장비 항목 — 윈드로그 웹(ws-core.js GEAR_DEFS)과 이름 · 값 형식이 같다.
 * 그래서 워치 기록을 웹으로 가져오면 장비가 그대로 표시된다.
 */
data class GearField(val key: String, val label: String, val unit: String, val values: List<String>, val default: String) {
    /** 화면 표시용: "6.0" → "6.0m²", "115L/72cm" → "115L" (폭은 [sub]) */
    fun show(v: String): String = when {
        v.isEmpty() -> "선택 안 함"
        key == "board" -> v.substringBefore('/')
        key == "sail" || key == "wing" -> v + "m²"
        else -> v
    }

    fun sub(v: String): String = if (key == "board" && v.contains('/')) "폭 " + v.substringAfter('/') else ""
}

object Gear {
    private val FIELDS: Map<String, GearField> = listOf(
        GearField("sail", "세일", "m²", listOf("3.7", "4.0", "4.2", "4.5", "4.7", "5.0", "5.2", "5.5", "5.7", "6.0", "6.3", "6.5", "6.7", "7.0", "7.5", "7.8", "8.0", "8.5", "9.0", "9.5"), "6.0"),
        GearField("board", "배", "L", listOf("30L", "40L", "50L", "60L", "70L", "75L", "85L/61cm", "90L", "100L/65cm", "105L", "110L", "115L/72cm", "120L", "130L/81cm", "145L", "160L", "200L", "250L", "300L"), "115L/72cm"),
        GearField("front", "프론트윙", "cm²", listOf("500", "600", "700", "800", "900", "1000", "1150", "1300", "1500", "1700", "2000"), "900"),
        GearField("back", "백윙", "cm²", listOf("150", "180", "200", "220", "250", "300"), "200"),
        GearField("angle", "백윙 각도", "°", listOf("-1.5°", "-1.0°", "-0.5°", "0°", "+0.5°", "+1.0°"), "0°"),
        GearField("wing", "윙", "m²", listOf("2.5", "3.0", "3.5", "4.0", "4.5", "5.0", "5.5", "6.0", "7.0"), "4.0"),
        GearField("mast", "마스트", "cm", listOf("60cm", "70cm", "75cm", "80cm", "85cm", "90cm", "95cm", "100cm"), "80cm"),
        GearField("fin", "핀", "cm", listOf("28cm", "32cm", "34cm", "36cm", "38cm", "40cm", "42cm", "44cm", "46cm", "48cm"), "36cm")
    ).associateBy { it.key }

    /** 종목별로 고르는 장비 (웹의 GEAR_SPORT_FIELDS · gearEditFields 와 같다). 없는 종목은 바로 GPS 화면으로 간다. */
    fun fieldsFor(sportKey: String): List<GearField> {
        val keys = when (sportKey) {
            "Windfoil" -> listOf("sail", "board", "front", "back", "angle")
            "Windsurf" -> listOf("sail", "board", "fin")
            "Wingfoil" -> listOf("wing", "board", "front", "mast", "back", "angle")
            "ProneFoil", "SUPFoil" -> listOf("board", "front", "back", "mast")
            "Sailing" -> listOf("sail", "board")
            "SUP" -> listOf("board")
            else -> emptyList()
        }
        return keys.mapNotNull { FIELDS[it] }
    }

    /** "6.0m² · 115L · 900" 처럼 한 줄로 */
    fun shortText(gear: Map<String, String>?): String {
        if (gear == null) return ""
        return FIELDS.values.filter { !gear[it.key].isNullOrEmpty() }.joinToString(" · ") { f ->
            val v = gear[f.key].orEmpty()
            when (f.key) {
                "front" -> "FW " + v
                "back" -> "BW " + v
                "mast" -> "마스트 " + v
                "fin" -> "핀 " + v
                else -> f.show(v)
            }
        }
    }

    val KEYS: List<String> = FIELDS.keys.toList()
}
