package com.krwind.wear.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 설정 · 즐겨찾기 · 종목별 PB 를 SharedPreferences 에 저장한다.
 * (미니앱의 localStorage 설정 항목을 워치용으로 옮긴 것)
 */
class AppPrefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("krwind_settings", Context.MODE_PRIVATE)

    /** 처음 설정을 마쳤는지. 한 번이라도 앱을 쓴 사람(저장된 설정이 있음)은 마친 것으로 본다. */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false) || sp.all.keys.any { !it.startsWith(KEY_OWN_GEAR) }
        set(value) {
            sp.edit().putBoolean("setup_done", value).apply()
        }

    /** 기록 화면 스타일: classic / bigspeed / pro */
    var faceStyle: String
        get() = sp.getString(KEY_FACE, "classic") ?: "classic"
        set(value) {
            sp.edit().putString(KEY_FACE, value).apply()
        }

    /** 기록 중 화면 개수: false = 고른 화면 하나와 컨트롤만(기본), true = 모든 화면 */
    var allPages: Boolean
        get() = sp.getBoolean("all_pages", false)
        set(value) {
            sp.edit().putBoolean("all_pages", value).apply()
        }

    /** 기록 화면에 보여 줄 수치 (자리 순서대로). 고른 적이 없으면 기본값. */
    fun slotsFor(face: String): List<String> {
        val def = when (face) {
            "bigspeed" -> listOf("max", "avg")
            "pro" -> listOf("max", "avg", "dist", "foilPct")
            // 심박 센서가 꺼져 있으면 빈칸 대신 평균 속도
            else -> listOf("elapsed", "max", if (hrOn) "hr" else "avg", "dist")
        }
        return def.mapIndexed { i, d -> sp.getString("slot_" + face + "_" + i, null) ?: d }
    }

    fun setSlot(face: String, index: Int, metric: String) {
        sp.edit().putString("slot_" + face + "_" + index, metric).apply()
    }

    /** 속도 단위: kmh / kts (거리도 km / NM 로 함께 바뀐다) */
    var unit: String
        get() = sp.getString(KEY_UNIT, "kmh") ?: "kmh"
        set(value) {
            sp.edit().putString(KEY_UNIT, value).apply()
        }

    /** 심박 센서 — 기본 OFF (배터리 절약) */
    var hrOn: Boolean
        get() = sp.getBoolean(KEY_HR_ON, false)
        set(value) {
            sp.edit().putBoolean(KEY_HR_ON, value).apply()
        }

    /** 최고 속도 · PB 진동 알림 */
    var buzzOn: Boolean
        get() = sp.getBoolean(KEY_BUZZ_ON, true)
        set(value) {
            sp.edit().putBoolean(KEY_BUZZ_ON, value).apply()
        }

    /** 진동 세기 (진폭 1..255) */
    var buzzStrength: Int
        get() = sp.getInt(KEY_BUZZ_AMP, 180).coerceIn(1, 255)
        set(value) {
            sp.edit().putInt(KEY_BUZZ_AMP, value.coerceIn(1, 255)).apply()
        }

    /** 진동 1회 길이 (200..1000 ms) */
    var buzzDurationMs: Int
        get() = sp.getInt(KEY_BUZZ_DUR, 500).coerceIn(200, 1000)
        set(value) {
            sp.edit().putInt(KEY_BUZZ_DUR, value.coerceIn(200, 1000)).apply()
        }

    /** 진동 횟수 (1..3) */
    var buzzCount: Int
        get() = sp.getInt(KEY_BUZZ_COUNT, 2).coerceIn(1, 3)
        set(value) {
            sp.edit().putInt(KEY_BUZZ_COUNT, value.coerceIn(1, 3)).apply()
        }

    /** 이 속도(kts)를 넘어 최고를 경신할 때만 진동 */
    var buzzMinKts: Float
        get() = sp.getFloat(KEY_BUZZ_MIN, 10f)
        set(value) {
            sp.edit().putFloat(KEY_BUZZ_MIN, value).apply()
        }

    /** 자동 트림 메모 (종료 시 차량 이동 같은 지속 고속 구간에 '트림 권장' 메모) */
    /** 기록 중 화면: false = 손목을 들 때만 켬(기본), true = 항상 밝게 */
    var screenAlwaysOn: Boolean
        get() = sp.getBoolean(KEY_SCREEN_ALWAYS_ON, false)
        set(value) {
            sp.edit().putBoolean(KEY_SCREEN_ALWAYS_ON, value).apply()
        }

    var autoTrimNote: Boolean
        get() = sp.getBoolean(KEY_AUTO_TRIM_NOTE, true)
        set(value) {
            sp.edit().putBoolean(KEY_AUTO_TRIM_NOTE, value).apply()
        }

    var lastSport: String
        get() = sp.getString(KEY_LAST_SPORT, "Windfoil") ?: "Windfoil"
        set(value) {
            sp.edit().putString(KEY_LAST_SPORT, value).apply()
        }

    /** ★ 즐겨찾기 종목 key 집합 */
    var favorites: Set<String>
        get() = sp.getStringSet(KEY_FAVORITES, null)?.toSet() ?: Sports.DEFAULT_FAVORITES.toSet()
        set(value) {
            sp.edit().putStringSet(KEY_FAVORITES, value.toSet()).apply()
        }

    fun isFavorite(key: String): Boolean = favorites.contains(key)

    /** 즐겨찾기 토글. 새로 추가되면 true, 해제되면 false. */
    fun toggleFavorite(key: String): Boolean {
        val cur = favorites.toMutableSet()
        val added: Boolean
        if (cur.contains(key)) {
            cur.remove(key)
            added = false
        } else {
            cur.add(key)
            added = true
        }
        favorites = cur
        return added
    }

    /** 종목별 개인 최고 속도 (kts) */
    fun getPb(sportKey: String): Float = sp.getFloat(KEY_PB_PREFIX + sportKey, 0f)

    fun setPb(sportKey: String, kts: Float) {
        sp.edit().putFloat(KEY_PB_PREFIX + sportKey, kts).apply()
    }

    /** 이 종목에서 마지막으로 고른 장비 (고른 적 없는 항목은 기본값, "선택 안 함"은 빈 글자) */
    fun gearFor(sportKey: String): Map<String, String> {
        val fields = Gear.fieldsFor(sportKey)
        fun saved(f: GearField) = sp.getString(KEY_GEAR_PREFIX + sportKey + "_" + f.key, null)
        if (!hasOwnGear(sportKey)) return fields.associate { f -> f.key to (saved(f) ?: f.default) }
        // 내 장비를 등록했으면 그 안에서만 고른다
        val out = fields.associate { f -> f.key to OwnGear.current(ownGear(sportKey, f.key), saved(f)) }
        val angle = fields.firstOrNull { it.key == "angle" } ?: return out
        return out + ("angle" to if (out["back"].isNullOrEmpty()) "" else saved(angle) ?: angle.default)
    }

    /** 이 종목에 등록한 내 장비. 값 형식은 [Gear] 와 같다. */
    fun ownGear(sportKey: String, field: String): List<String> = sp.getString(KEY_OWN_GEAR + sportKey + "_" + field, null).orEmpty().split('|').filter { it.isNotEmpty() }

    fun setOwnGear(sportKey: String, field: String, list: List<String>) {
        sp.edit().putString(KEY_OWN_GEAR + sportKey + "_" + field, list.joinToString("|")).apply()
    }

    fun hasOwnGear(sportKey: String): Boolean = Gear.fieldsFor(sportKey).any { ownGear(sportKey, it.key).isNotEmpty() }

    /** 다른 종목에 이미 등록한 같은 장비가 있으면 그 종목 (한 번 더 넣지 않고 가져올 수 있게) */
    fun gearElsewhere(sportKey: String, field: String): Sport? =
        if (!Gear.shares(sportKey, field)) null
        else Sports.ALL.firstOrNull { it.key != sportKey && Gear.shares(it.key, field) && ownGear(it.key, field).isNotEmpty() }

    fun setGear(sportKey: String, field: String, value: String): Map<String, String> {
        sp.edit().putString(KEY_GEAR_PREFIX + sportKey + "_" + field, value).apply()
        return gearFor(sportKey)
    }

    companion object {
        private const val KEY_FACE = "face_style"
        private const val KEY_SCREEN_ALWAYS_ON = "screen_always_on"
        private const val KEY_UNIT = "speed_unit"
        private const val KEY_HR_ON = "hr_on"
        private const val KEY_BUZZ_ON = "buzz_on"
        private const val KEY_BUZZ_AMP = "buzz_amp"
        private const val KEY_BUZZ_DUR = "buzz_dur_ms"
        private const val KEY_BUZZ_COUNT = "buzz_count"
        private const val KEY_BUZZ_MIN = "buzz_min_kts"
        private const val KEY_AUTO_TRIM_NOTE = "auto_trim_note"
        private const val KEY_LAST_SPORT = "last_sport"
        private const val KEY_FAVORITES = "fav_sports"
        private const val KEY_OWN_GEAR = "own_gear_"
        private const val KEY_GEAR_PREFIX = "gear_"
        private const val KEY_PB_PREFIX = "pb_"
    }
}
