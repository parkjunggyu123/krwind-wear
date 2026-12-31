package com.krwind.wear.net

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 서버에 관한 값만 따로 담는다 (기존 설정 krwind_settings 는 건드리지 않는다).
 * 공개를 고르기 전에는 서버에 아무것도 보내지 않는다.
 */
class CloudPrefs(context: Context) {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("windlog_cloud", Context.MODE_PRIVATE)

    /** 첫 기록 때 공개 여부를 물어봤는지 */
    var asked: Boolean
        get() = sp.getBoolean("asked", false)
        set(v) = sp.edit().putBoolean("asked", v).apply()

    val shareLive: Boolean get() = sp.getBoolean("share_live", false)
    val shareRank: Boolean get() = sp.getBoolean("share_rank", false)
    val sharing: Boolean get() = shareLive || shareRank

    fun setShare(live: Boolean, rank: Boolean) {
        sp.edit().putBoolean("asked", true).putBoolean("share_live", live).putBoolean("share_rank", rank).putBoolean("share_dirty", true).apply()
    }

    /** 바꾼 공개 여부를 아직 서버에 알리지 못했으면 true */
    var shareDirty: Boolean
        get() = sp.getBoolean("share_dirty", false)
        set(v) = sp.edit().putBoolean("share_dirty", v).apply()

    /** 전에 올린 기록에 10초 최고를 채웠으면 true (v0.7.0 · 워치 v1.15.0 에서 한 번) */
    var speedsFilled: Boolean
        get() = sp.getBoolean("speeds_filled", false)
        set(v) = sp.edit().putBoolean("speeds_filled", v).apply()

    val nickname: String get() = sp.getString("nickname", "") ?: ""
    val sailNo: String get() = sp.getString("sail_no", "") ?: ""
    val club: String get() = sp.getString("club", "") ?: ""

    fun setProfile(nickname: String, sailNo: String, club: String) {
        sp.edit().putString("nickname", nickname).putString("sail_no", sailNo).putString("club", club).apply()
    }

    val accessToken: String get() = sp.getString("access", "") ?: ""
    val refreshToken: String get() = sp.getString("refresh", "") ?: ""
    val accessUntilMs: Long get() = sp.getLong("access_until", 0L)

    fun setTokens(access: String, refresh: String, untilMs: Long) {
        sp.edit().putString("access", access).putString("refresh", refresh).putLong("access_until", untilMs).commit()
    }

    /** 연결한 구글 메일 (이 폰의 화면에만 가려서 보여 준다). 비어 있으면 익명 로그인 */
    val google: String get() = sp.getString("google", "") ?: ""

    /** 구글 로그인이 풀려서 다시 로그인해야 하면 true. 그동안 보낼 것은 쌓아 둔다 */
    var googleLost: Boolean
        get() = sp.getBoolean("google_lost", false)
        set(v) = sp.edit().putBoolean("google_lost", v).apply()

    /** 익명 로그인을 구글 로그인으로 한 번에 바꾼다 */
    fun setGoogle(email: String, access: String, refresh: String, untilMs: Long) {
        sp.edit().putString("google", email).remove("google_lost").putString("access", access).putString("refresh", refresh).putLong("access_until", untilMs).commit()
    }

    /** 서버에 있던 공개 설정을 이 기기에 맞춘다 */
    fun adoptShare(live: Boolean, rank: Boolean) {
        sp.edit().putBoolean("asked", true).putBoolean("share_live", live).putBoolean("share_rank", rank).apply()
    }

    /** 로그아웃: 사람에 관한 것만 잊는다. 기록 번호를 만드는 값(salt)은 남겨서 다시 로그인해도 같은 기록이 두 번 올라가지 않는다 */
    fun logout() {
        synchronized(LOCK) {
            val e = sp.edit()
            for (k in listOf("access", "refresh", "access_until", "google", "google_lost", "nickname", "sail_no", "club", "asked", "share_live", "share_rank", "share_dirty", "queue")) e.remove(k)
            e.commit()
        }
    }

    /** 기록 번호 → 서버 번호. 같은 기록은 언제 다시 보내도 같은 번호라 두 번 세지 않는다 */
    fun cloudId(sessionId: String): String {
        val salt = sp.getString("salt", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("salt", it).commit() }
        return UUID.nameUUIDFromBytes((salt + sessionId).toByteArray()).toString()
    }

    /** 서버 기록을 모두 지운 뒤: 공개를 끄고 로그인도 잊는다 */
    fun forget() {
        synchronized(LOCK) { sp.edit().clear().putBoolean("asked", true).commit() }
    }

    // ---- 보낼 것 (인터넷이 없으면 여기에 남아 있다가 연결되면 나간다)

    fun queue(): List<JSONObject> = synchronized(LOCK) { read().let { a -> List(a.length()) { a.getJSONObject(it) } } }

    fun add(item: JSONObject) = synchronized(LOCK) {
        val a = read().put(item)
        while (a.length() > MAX_QUEUE) a.remove(0)
        sp.edit().putString("queue", a.toString()).commit()
        Unit
    }

    fun remove(key: String) = synchronized(LOCK) {
        val left = JSONArray()
        read().let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { if (it.getString("key") != key) left.put(it) } }
        sp.edit().putString("queue", left.toString()).commit()
        Unit
    }

    private fun read(): JSONArray = try {
        JSONArray(sp.getString("queue", "[]"))
    } catch (_: Exception) {
        JSONArray()
    }

    private companion object {
        val LOCK = Any()
        const val MAX_QUEUE = 100
    }
}
