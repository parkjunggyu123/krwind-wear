package com.krwind.wear.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.krwind.wear.data.Sports
import com.krwind.wear.service.LiveState
import com.krwind.wear.util.Format
import java.util.Locale

/** 기록 화면 한 자리에 나오는 수치. dim = 이 종목에서는 재지 않는 값 */
data class Metric(val key: String, val label: String, val value: String, val dim: Boolean = false)

/** 고를 수 있는 수치 (key 는 미니앱과 같다) */
val METRIC_OPTIONS: List<Pair<String, String>> = listOf(
    "max" to "최고 속도",
    "avg" to "평균 속도",
    "dist" to "거리",
    "elapsed" to "경과 시간",
    "hr" to "심박",
    "foilPct" to "포일링 %",
    "hdg" to "방향",
    "pace" to "페이스",
    "best2s" to "2초 최고",
    "best10s" to "10초 최고",
    "best500m" to "500m 최고",
    "strokeRate" to "분당 젓기",
    "strokes" to "총 젓기",
    "strokeDist" to "한 번에 (m)",
    "waves" to "파도 수"
)

/** 화면별 자리 이름 */
val SLOT_NAMES: Map<String, List<String>> = mapOf(
    "classic" to listOf("위쪽", "속도 아래", "아래 왼쪽", "아래 오른쪽"),
    "bigspeed" to listOf("아래 왼쪽", "아래 오른쪽"),
    "pro" to listOf("왼쪽 위", "오른쪽 위", "왼쪽 아래", "오른쪽 아래")
)

private fun speed2(kts: Float, unit: String) = String.format(Locale.US, "%.2f", Format.speedValue(kts, unit))

private fun metricOf(key: String, live: LiveState, unit: String): Metric {
    fun best(label: String, v: Float?) = Metric(key, label, if (v == null || v.isNaN()) "–" else speed2(v, unit), v == null || v.isNaN())
    fun only(ok: Boolean, label: String, v: String) = Metric(key, label, if (ok) v else "–", !ok)
    val paddle = Sports.isPaddle(live.sportKey)
    return when (key) {
        "avg" -> Metric(key, "평균", speed2(live.avgKts, unit))
        "dist" -> Metric(
            key,
            if (unit == "kmh") "거리 km" else "거리 NM",
            String.format(Locale.US, "%.2f", if (unit == "kmh") live.distM / 1000.0 else live.distM / 1852.0)
        )
        "elapsed" -> Metric(key, "시간", Format.elapsed(live.elapsedSec))
        "hr" -> Metric(key, "심박", if (live.hrBpm > 0) live.hrBpm.toString() else "--", live.hrBpm <= 0)
        "foilPct" -> Metric(key, "포일링 %", live.foilPct.toString())
        "hdg" -> Metric(key, "방향", if (live.gpsLost) "--" else Format.headingKo(live.headingDeg), live.gpsLost)
        "pace" -> {
            // 패들 종목은 잰 값을, 나머지는 거리와 시간으로 계산한 평균 페이스를 쓴다
            val sec = if (paddle && live.avgPaceSecPerKm > 0f) live.avgPaceSecPerKm
            else if (live.distM > 20.0) (live.elapsedSec * 1000.0 / live.distM).toFloat() else null
            Metric(key, "페이스 /km", Format.pace(sec))
        }
        "best2s" -> best("2초 최고", live.best2s)
        "best10s" -> best("10초 최고", live.best10s)
        "best500m" -> best("500m 최고", live.best500m)
        "strokeRate" -> only(paddle, "분당 젓기", live.spm.toString())
        "strokes" -> only(paddle, "총 젓기", live.strokes.toString())
        "strokeDist" -> only(paddle && live.distPerStrokeM > 0.0, "한 번에 m", String.format(Locale.US, "%.2f", live.distPerStrokeM))
        "waves" -> only(Sports.isSurfWave(live.sportKey), "파도 수", live.waves.toString())
        else -> Metric("max", "최고", speed2(live.maxKts, unit))
    }
}

private val LABEL = Color(0xFFA9C4D6)
private val DIM = Color(0xFF7F96A8)
private val HEART = Color(0xFFFF7A7A)

private enum class At { START, CENTER, END }

/** 지름 200인 원을 기준으로 좌표를 주면 실제 화면 크기에 맞춰 그린다. */
private class Pen(private val ds: DrawScope, private val black: Paint, private val bold: Paint) {
    private val k = ds.size.width / 200f

    /** y 는 글자의 세로 가운데. 폭 [w] 를 넘으면 글자를 줄인다. */
    fun text(t: String, x: Float, y: Float, w: Float, max: Float, color: Color, heavy: Boolean = false, at: At = At.CENTER) {
        val p = if (heavy) black else bold
        p.textSize = max * k
        val real = p.measureText(t)
        if (real > w * k) p.textSize = max * k * (w * k / real)
        p.color = color.toArgb()
        p.textAlign = when (at) {
            At.START -> Paint.Align.LEFT
            At.CENTER -> Paint.Align.CENTER
            At.END -> Paint.Align.RIGHT
        }
        ds.drawContext.canvas.nativeCanvas.drawText(t, x * k, y * k + p.textSize * 0.36f, p)
    }

    fun rule(y: Float) = ds.drawLine(Color(0xFF55616B), Offset(14f * k, y * k), Offset(186f * k, y * k), strokeWidth = k)

    fun tile(x: Float, y: Float, w: Float, h: Float) {
        val o = Offset(x * k, y * k)
        val s = Size(w * k, h * k)
        val r = CornerRadius(10f * k, 10f * k)
        ds.drawRoundRect(Color(0xFF131C26), o, s, r)
        ds.drawRoundRect(Color(0xFF2B4055), o, s, r, style = Stroke(width = k))
    }

    /** 화면이 잠겨 있으면 밝은 물방울 */
    fun drop(x: Float, y: Float, on: Boolean) {
        val s = 0.75f * k
        val path = Path().apply {
            moveTo(x * k + 12f * s, y * k + 2.5f * s)
            relativeCubicTo(3.6f * s, 4.8f * s, 6f * s, 8f * s, 6f * s, 11.4f * s)
            relativeCubicTo(0f, 3.3f * s, -2.7f * s, 6f * s, -6f * s, 6f * s)
            relativeCubicTo(-3.3f * s, 0f, -6f * s, -2.7f * s, -6f * s, -6f * s)
            relativeCubicTo(0f, -3.4f * s, 2.4f * s, -6.6f * s, 6f * s, -11.4f * s)
            close()
        }
        ds.drawPath(path, if (on) Color(0xFF22CFE0) else Color(0xFF1D4A55))
    }

    fun ring(frac: Float) {
        val o = Offset(7f * k, 7f * k)
        val s = Size(186f * k, 186f * k)
        ds.drawArc(Color(0xFF143C47), 0f, 360f, false, o, s, style = Stroke(9f * k))
        if (frac > 0.004f) ds.drawArc(KW.Cyan, -90f, 360f * frac, false, o, s, style = Stroke(9f * k, cap = StrokeCap.Round))
    }
}

/** 맨 위 글자: 일시정지 · GPS 를 못 잡으면 시각 대신 알려 준다 */
private fun Pen.top(live: LiveState, normal: String, y: Float, w: Float, max: Float, color: Color) = when {
    live.paused -> text("일시정지", 100f, y, 78f, max, KW.Amber)
    live.gpsLost -> text("GPS 찾는 중", 100f, y, 78f, max, KW.Amber)
    else -> text(normal, 100f, y, w, max, color)
}

private fun Metric.color(normal: Color = Color.White) = if (dim) DIM else normal

/**
 * 기록 화면 3종 — 클래식 · 초대형 스피드 · 프로 데이터.
 * 미니앱 ws-watch.js 의 watchFaceSvg() 와 같은 좌표를 쓴다. 한쪽을 고치면 다른 쪽도 고친다.
 */
@Composable
fun RecordFace(face: String, live: LiveState, unit: String, slots: List<String>, locked: Boolean) {
    val black = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, 900, false) } }
    val bold = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, 700, false) } }
    val clock = Format.nowClock()
    val m = slots.map { metricOf(it, live, unit) }
    val u = Format.unitLabel(unit)
    // GPS 를 찾는 동안에는 0 대신 -- (멈춘 것과 헷갈리지 않게)
    val sp = if (live.gpsLost && !live.paused) "--" else speed2(live.speedKts, unit)

    Canvas(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val p = Pen(this, black, bold)
        when (face) {
            "bigspeed" -> {
                p.ring((live.speedKts / 30f).coerceIn(0f, 1f))
                p.top(live, clock, 37f, 78f, 17f, LABEL)
                p.text(sp, 100f, 82f, 155f, 72f, Color.White, heavy = true)
                p.text(u, 100f, 118f, 90f, 20f, KW.Cyan)
                m.forEachIndexed { i, v ->
                    val x = if (i == 0) 70f else 130f
                    p.text(v.label, x, 137f, 52f, 13f, LABEL)
                    p.text(v.value, x, 156f, 54f, 24f, v.color(), heavy = true)
                }
            }
            "pro" -> {
                p.top(live, clock + " · " + Format.elapsed(live.elapsedSec), 27f, 96f, 15f, LABEL)
                p.text(sp, 139f, 55f, 113f, 46f, KW.TealAlt, heavy = true, at = At.END)
                p.text(u, 143f, 62f, 34f, 14f, LABEL, at = At.START)
                if (!live.paused && live.speedKts >= 8f && Sports.byKey(live.sportKey).foilSport) {
                    p.text("포일링 중", 100f, 79f, 100f, 13f, KW.TealAlt)
                }
                m.forEachIndexed { i, v ->
                    val x = if (i % 2 == 0) 19f else 102f
                    val y = if (i < 2) 88f else 127f
                    p.tile(x, y, 79f, 35f)
                    p.text(v.label, x + 39.5f, y + 10f, 68f, 12.5f, LABEL)
                    p.text(v.value, x + 39.5f, y + 24.5f, 68f, 21f, v.color(if (v.key == "max") KW.Orange else Color.White), heavy = true)
                }
                val hr = if (live.hrBpm > 0) "♥ " + live.hrBpm + " · " else ""
                p.text(hr + (if (live.gpsLost) "--" else Format.headingKo(live.headingDeg)), 100f, 174f, 96f, 14f, LABEL)
            }
            else -> {
                p.top(live, clock, 18f, 78f, 15f, Color.White)
                p.rule(62f)
                p.rule(143f)
                p.text(sp, 10f, 88f, 140f, 56f, Color.White, heavy = true, at = At.START)
                p.text(u, 191f, 97f, 34f, 15f, Color.White, at = At.END)
                m.forEachIndexed { i, v ->
                    when (i) {
                        0 -> {
                            p.text(v.value, 27f, 45f, 96f, 26f, v.color(), at = At.START)
                            if (v.key == "elapsed") p.drop(153f, 36f, locked)
                            else p.text(v.label, 173f, 47f, 48f, 13f, LABEL, at = At.END)
                        }
                        1 -> {
                            p.text(v.value, 12f, 123f, 100f, 35f, v.color(), at = At.START)
                            p.text(if (v.key == "max" || v.key == "avg") v.label + " " + u else v.label, 187f, 127f, 66f, 15f, LABEL, at = At.END)
                        }
                        else -> {
                            val left = i == 2
                            p.text(v.value, if (left) 64f else 136f, 158f, 60f, 25f, v.color(if (v.key == "hr") HEART else Color.White))
                            p.text(if (v.key == "hr") "♥ 심박" else v.label, if (left) 74f else 126f, 177f, 46f, 12f, LABEL)
                        }
                    }
                }
            }
        }
    }
}
