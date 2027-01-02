package com.krwind.wear.phone

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.krwind.wear.net.Cloud
import com.krwind.wear.net.CloudPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 서버가 보낸 알림을 받는다. 글은 서버가 정하고, 울릴지와 조용히 할지는 폰이 정한다 */
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = Push.later(applicationContext)
    override fun onMessageReceived(m: RemoteMessage) {
        // 로그아웃한 폰에 늦게 온 것은 띄우지 않는다
        if (Push.ON && CloudPrefs(applicationContext).refreshToken.isNotEmpty()) Alerts.push(applicationContext, m.data)
    }
}

/**
 * 이 폰의 알림 주소를 서버에 적어 둔다.
 * 로그인한 사람이 알림을 하나라도 켜 둔 때만 만들고, 모두 끄거나 로그아웃하면 서버에서 지운다.
 */
object Push {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    /** 정식 출시 때 true 로 바꾼다. 테스터 기간에는 알림 주소를 만들지도 보내지도 않는다 (alerts.js 의 CLUB_PUSH 와 함께) */
    const val ON = false
    private const val WEEK = 7 * 24 * 3600_000L

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("windlog_push", Context.MODE_PRIVATE)

    fun later(c: Context) {
        scope.launch { sync(c.applicationContext) }
    }

    /** 달라진 것이 있거나 일주일이 지났을 때만 서버에 적는다 */
    suspend fun sync(c: Context): String = lock.withLock {
        val p = prefs(c)
        val had = p.getString("sent", "") ?: ""
        val me = CloudPrefs(c)
        if (me.refreshToken.isEmpty()) {
            if (had.isNotEmpty()) p.edit().clear().commit()
            return@withLock "login"
        }
        val off = Alerts.PUSH.filter { !Alerts.on(c, it) }
        if (!ON || !Alerts.allowed(c) || off.size == Alerts.PUSH.size) {
            if (had.isNotEmpty() && write(c, "", off)) p.edit().clear().commit()
            return@withLock "off"
        }
        val token = try {
            Tasks.await(FirebaseMessaging.getInstance().token, 30, TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.w("WindLog", "push: $e")
            return@withLock "token"
        }
        // 로그인이 바뀌면 다시 적는다. 로그인 값 그 자체는 적어 두지 않는다
        val now = "$token|${off.joinToString(",")}|${me.nickname}|${me.google.hashCode()}"
        if (now == had && System.currentTimeMillis() - p.getLong("at", 0) < WEEK) return@withLock "same"
        if (!write(c, token, off)) return@withLock "server"
        p.edit().putString("sent", now).putLong("at", System.currentTimeMillis()).commit()
        "ok"
    }

    /** 로그아웃하기 전에 */
    suspend fun forget(c: Context) = lock.withLock {
        if ((prefs(c).getString("sent", "") ?: "").isNotEmpty() && CloudPrefs(c).refreshToken.isNotEmpty()) write(c, "", emptyList())
        prefs(c).edit().clear().commit()
    }

    /** 시험할 때: 구글이 알림 주소를 내주는지. 주소는 돌려주지 않고 길이만 */
    fun probe(): Int = Tasks.await(FirebaseMessaging.getInstance().token, 60, TimeUnit.SECONDS).length

    private suspend fun write(c: Context, token: String, off: List<String>): Boolean =
        !Cloud.look(c, "save_push", JSONObject().put("p_token", token).put("p_off", JSONArray(off))).has("error")
}
