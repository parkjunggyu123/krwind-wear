package com.krwind.wear.ui

import androidx.compose.ui.graphics.Color
import com.krwind.wear.gps.KMH_FROM_KTS

/**
 * Windguru 스타일 km/h 속도 색상 램프 — 미니앱 speedColorAtKmh() 와 같은 구간/색.
 *   0–15 km/h  시안 → 민트
 *  15–30 km/h  민트 → 라임(초록)
 *  30–40 km/h  노랑 → 주황
 *  40–48 km/h  빨강
 *  48–60+ km/h 자홍 → 보라
 */
object SpeedColors {

    private val Cyan = Color(0xFF22E6C8)
    private val Mint = Color(0xFF18DB66)
    private val Lime = Color(0xFF9BE822)
    private val Yellow = Color(0xFFFFE419)
    private val Orange = Color(0xFFFF8C19)
    private val Red = Color(0xFFFF2E2E)
    private val Magenta = Color(0xFFE000FF)
    private val Purple = Color(0xFF9B2CFF)

    fun atKmh(kmh: Float): Color {
        val x = if (kmh.isNaN()) 0f else kmh.coerceAtLeast(0f)
        return when {
            x < 15f -> lerp(Cyan, Mint, x / 15f)
            x < 30f -> lerp(Mint, Lime, (x - 15f) / 15f)
            x < 40f -> lerp(Yellow, Orange, (x - 30f) / 10f)
            x < 48f -> Red
            x < 60f -> lerp(Magenta, Purple, (x - 48f) / 12f)
            else -> Purple
        }
    }

    fun atKts(kts: Float): Color = atKmh(kts * KMH_FROM_KTS.toFloat())

    /** 설정 단위(kmh/kts)에 맞춘 색상 */
    fun atValue(value: Float, unit: String): Color =
        if (unit == "kmh") atKmh(value) else atKts(value)

    private fun lerp(a: Color, b: Color, t: Float): Color {
        val f = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * f,
            green = a.green + (b.green - a.green) * f,
            blue = a.blue + (b.blue - a.blue) * f,
            alpha = 1f
        )
    }
}
