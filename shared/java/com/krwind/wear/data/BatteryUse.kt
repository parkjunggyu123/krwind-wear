package com.krwind.wear.data

/**
 * 기록 1건 동안의 워치 배터리.
 * @param seconds 시작부터 끝까지 실제로 흐른 시간 (일시정지 포함 — 멈춰 있어도 배터리는 준다)
 * @param charged 기록하는 동안 한 번이라도 충전했으면 true (그러면 시간당 값은 뜻이 없다)
 * @param alwaysOn 그때의 화면 설정: true = 항상 밝게, false = 손목 들 때만
 * @param log 배터리 숫자가 바뀐 때마다 (시작 후 초, %)
 */
data class BatteryUse(
    val startPct: Int,
    val endPct: Int,
    val seconds: Long,
    val charged: Boolean,
    val alwaysOn: Boolean,
    val log: List<Pair<Long, Int>>
) {
    val usedPct: Int get() = (startPct - endPct).coerceAtLeast(0)

    /** 1시간에 몇 % 쓰는지. 1% 단위로만 잴 수 있어서 10분이 안 되면 계산하지 않는다. */
    val perHour: Float?
        get() = if (charged || seconds < MIN_SEC) null else usedPct * 3600f / seconds

    /** "배터리 92% → 78%" */
    fun line(): String = "배터리 " + startPct + "% → " + endPct + "%"

    /** "시간당 약 10% · 손목 들 때만". 폰에는 손목 설정이 없어서 watch = false 면 뒷부분을 뺀다 */
    fun detail(watch: Boolean = true): String {
        val r = perHour
        val screen = if (!watch) "" else if (alwaysOn) " · 화면 항상 켬" else " · 손목 들 때만"
        return when {
            charged -> "중간에 충전함"
            r == null -> "10분 넘게 기록하면 시간당 계산"
            else -> "시간당 약 " + Math.round(r) + "%" + screen
        }
    }

    private companion object {
        const val MIN_SEC = 600L
    }
}
