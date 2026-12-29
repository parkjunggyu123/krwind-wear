package com.krwind.wear.util

import com.krwind.wear.gps.KMH_FROM_KTS
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 화면 · 알림 · GPX 가 함께 쓰는 표시 형식 (kmh 단위면 거리도 km, kts 면 NM). */
object Format {

    fun unitLabel(unit: String): String = if (unit == "kmh") "km/h" else "kts"

    fun speedValue(kts: Float, unit: String): Double =
        if (unit == "kmh") kts * KMH_FROM_KTS else kts.toDouble()

    fun speedText(kts: Float, unit: String): String =
        String.format(Locale.US, "%.1f", speedValue(kts, unit))

    fun speedTextOrDash(kts: Float?, unit: String): String =
        if (kts == null || kts.isNaN()) "—" else speedText(kts, unit)

    fun distText(distM: Double, unit: String): String =
        if (unit == "kmh") String.format(Locale.US, "%.2f km", distM / 1000.0)
        else String.format(Locale.US, "%.2f NM", distM / 1852.0)

    fun distShort(distM: Double, unit: String): String =
        if (unit == "kmh") String.format(Locale.US, "%.2fkm", distM / 1000.0)
        else String.format(Locale.US, "%.2fNM", distM / 1852.0)

    /** 페이스(초/km) → "5:58" · 없거나 60분 초과면 "—" (패들 종목). */
    fun pace(secPerKm: Float?): String {
        if (secPerKm == null || secPerKm.isNaN() || secPerKm <= 0f || secPerKm > 3600f) return "—"
        val s = Math.round(secPerKm)
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    /** 페이스(초/km) → "5:58 /km" */
    fun paceText(secPerKm: Float?): String = pace(secPerKm) + " /km"

    /** 항상 km/h 숫자만 (서핑 요약 '최고 속도(km/h)'). */
    fun kmhText(kts: Float): String = String.format(Locale.US, "%.1f", kts * KMH_FROM_KTS)

    /** km/h 값을 설정 단위(km/h ↔ kts)로 표시. */
    fun kmhAsUnit(kmh: Float, unit: String): String =
        if (unit == "kmh") String.format(Locale.US, "%.1f", kmh) else String.format(Locale.US, "%.1f", kmh / KMH_FROM_KTS)

    fun elapsed(sec: Long): String {
        val s = if (sec < 0L) 0L else sec
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val r = s % 60L
        return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, r)
        else String.format(Locale.US, "%02d:%02d", m, r)
    }

    /** "00m 15s" / "1h 02m" 형태 (클래식 화면 상단) */
    fun elapsedCompact(sec: Long): String {
        val s = if (sec < 0L) 0L else sec
        return if (s >= 3600L) String.format(Locale.US, "%dh %02dm", s / 3600L, (s % 3600L) / 60L)
        else String.format(Locale.US, "%02dm %02ds", s / 60L, s % 60L)
    }

    fun compass8(deg: Float): String {
        val names = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val d = ((deg % 360f) + 360f) % 360f
        val idx = (((d + 22.5f) / 45f).toInt()) % 8
        return names[idx]
    }

    fun heading(deg: Float): String {
        val r = ((Math.round(deg) % 360) + 360) % 360
        return String.format(Locale.US, "%03d° %s", r, compass8(deg))
    }

    /** "북동 45°" */
    fun headingKo(deg: Float): String {
        val names = arrayOf("북", "북동", "동", "남동", "남", "남서", "서", "북서")
        val r = ((Math.round(deg) % 360) + 360) % 360
        return names[((r + 22) / 45) % 8] + " " + r + "°"
    }

    fun dateTime(ts: Long): String = SimpleDateFormat("MM.dd HH:mm", Locale.KOREA).format(Date(ts))

    fun nowClock(): String = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date())
}
