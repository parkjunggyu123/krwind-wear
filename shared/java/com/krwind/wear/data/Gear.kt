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
        key == "sail" || key == "wing" || key == "kite" -> v + "m²"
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
        GearField("fin", "핀", "cm", listOf("28cm", "32cm", "34cm", "36cm", "38cm", "40cm", "42cm", "44cm", "46cm", "48cm"), "36cm"),
        GearField("kite", "카이트", "m²", listOf("5.0", "6.0", "7.0", "8.0", "9.0", "10.0", "11.0", "12.0", "13.0", "14.0", "15.0", "17.0"), "9.0")
    ).associateBy { it.key }

    private val NEW_SPORTS = setOf("Surf", "Kite", "Kitefoil", "Parawing", "DownwindFoil", "PumpFoil", "Efoil")

    /** 다른 종목과 같이 쓸 수 있는 장비인지 (서핑보드 · SUP 보드는 따로) */
    fun shares(sportKey: String, field: String): Boolean = !(field == "board" && (sportKey == "Surf" || sportKey == "SUP" || sportKey == "Sailing"))

    /** 종목별로 고르는 장비 (웹의 GEAR_SPORT_FIELDS · gearEditFields 와 같다). 없는 종목은 바로 GPS 화면으로 간다. */
    fun fieldsFor(sportKey: String): List<GearField> {
        val keys = when (sportKey) {
            "Windfoil" -> listOf("sail", "board", "front", "back", "angle")
            "Windsurf" -> listOf("sail", "board", "fin")
            "Wingfoil" -> listOf("wing", "board", "front", "mast", "back", "angle")
            "ProneFoil", "SUPFoil" -> listOf("board", "front", "back", "mast")
            "Sailing" -> listOf("sail", "board")
            "SUP", "Surf" -> listOf("board")
            "Kite" -> listOf("kite")
            "Kitefoil" -> listOf("kite", "board", "front", "back", "mast")
            "Parawing" -> listOf("wing", "board", "front", "back", "mast")
            "DownwindFoil", "PumpFoil", "Efoil" -> listOf("board", "front", "back", "mast")
            else -> emptyList()
        }
        return keys.mapNotNull { FIELDS[it] }.map { f ->
            val label = when {
                f.key == "board" && (sportKey == "SUP" || sportKey == "Surf") -> "보드"
                f.key == "wing" && sportKey == "Parawing" -> "파라윙"
                else -> f.label
            }
            // v1.11 에서 장비가 생긴 종목은 고르기 전에는 아무것도 적지 않는다
            f.copy(label = label, default = if (sportKey in NEW_SPORTS) "" else f.default)
        }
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

    /** "세일 5.4", "배 118L" 처럼 이름을 붙여서 */
    fun named(key: String, v: String): String = FIELDS.getValue(key).label + " " + if (key == "board") v.substringBefore('/') else v

    /** 가장 중요한 두 가지만: "6.2m² · 118L" */
    fun mainText(gear: Map<String, String>): String =
        listOf("sail", "wing", "kite", "board").mapNotNull { k -> gear[k]?.takeIf { it.isNotEmpty() }?.let { FIELDS.getValue(k).show(it) } }.joinToString(" · ")

    val KEYS: List<String> = FIELDS.keys.toList()
}

/**
 * 내 장비 — 브랜드마다 크기가 달라서 숫자로 직접 넣는다.
 * 저장하는 글자 모양은 [Gear] 의 값과 같다 ("6.2", "118L/72cm", "870", "85cm") → 웹에서 그대로 읽힌다.
 */
object OwnGear {
    private class Rule(val min: Double, val max: Double, val example: String, val suffix: String = "", val decimal: Boolean = false)

    private val RULES = mapOf(
        "sail" to Rule(1.0, 15.0, "5.4", decimal = true),
        "kite" to Rule(2.0, 25.0, "9.0", decimal = true),
        "wing" to Rule(1.0, 12.0, "4.2", decimal = true),
        "board" to Rule(15.0, 400.0, "118", "L"),
        "front" to Rule(200.0, 3500.0, "870"),
        "back" to Rule(50.0, 900.0, "195"),
        "mast" to Rule(20.0, 150.0, "82", "cm", decimal = true),
        "fin" to Rule(5.0, 80.0, "37", "cm", decimal = true)
    )

    /** 숫자판에 흐리게 보여 줄 보기 (종목마다 보드 크기가 많이 다르다) */
    fun example(field: String, sportKey: String = ""): String = when {
        field == "board" && sportKey == "Surf" -> "32"
        field == "board" && sportKey == "SUP" -> "230"
        else -> RULES[field]?.example ?: "1"
    }

    fun widthExample(sportKey: String): String = when (sportKey) {
        "Surf" -> "51"
        "SUP" -> "81"
        else -> "72"
    }

    fun hasDecimal(field: String): Boolean = RULES[field]?.decimal == true

    /** 누른 숫자 → 저장할 값. 말이 안 되는 크기면 null. [width] 는 배의 폭(cm), 비워도 된다. */
    fun value(field: String, number: String, width: String): String? {
        val r = RULES[field] ?: return null
        val n = number.toDoubleOrNull() ?: return null
        if (n < r.min || n > r.max) return null
        // 세일 · 윙은 "6" 도 "6.0" 으로 적는다 (넣은 소수 자리는 그대로)
        val main = if (field == "sail" || field == "wing" || field == "kite") (if (number.substringAfter('.', "").length > 1) plain(n) else String.format(java.util.Locale.US, "%.1f", n)) else plain(n)
        if (field != "board" || width.isEmpty()) return main + r.suffix
        val w = width.toDoubleOrNull() ?: return null
        if (w < 30.0 || w > 130.0) return null
        return main + r.suffix + "/" + plain(w) + "cm"
    }

    private fun plain(v: Double): String = if (v == Math.floor(v)) v.toLong().toString() else v.toString()

    /** 작은 것부터. 같은 것은 한 번만. */
    fun add(list: List<String>, v: String): List<String> =
        (list + v).distinct().sortedWith(compareBy({ num(it.substringBefore('/')) }, { num(it.substringAfter('/', "")) }))

    private fun num(s: String): Double = s.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0

    /** 지금 쓸 장비: 등록한 것 중 마지막에 고른 것(없으면 첫 번째). 등록하지 않은 항목은 적지 않는다. */
    fun current(own: List<String>, saved: String?): String = if (saved != null && saved in own) saved else own.firstOrNull() ?: ""
}
