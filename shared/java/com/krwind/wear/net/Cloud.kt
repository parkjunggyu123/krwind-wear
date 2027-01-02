package com.krwind.wear.net

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.krwind.wear.BuildConfig
import com.krwind.wear.data.SessionSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * 윈드로그 공통 서버 (입수 중 · 마일리지 랭킹).
 *  - 기록 하나에 시작 한 번, 종료 한 번만 보낸다. 기록하는 동안에는 통신하지 않는다(배터리).
 *  - 보내는 것: 별명 · 세일넘버 · 클럽 · 종목 · 스팟 이름 · 시각 · 거리 · 시간 · 최고 속도 · 2초·5초·10초 최고.
 *  - 랭킹에는 물 위에서 탄 기록만 올린다. 확인은 이 기기에서 하고([Water]) 서버에는 "맞다"는 답만 보낸다.
 *  - 좌표와 이동 경로는 이 서버로 보내지 않는다. 심박도 보내지 않는다.
 *  - 공개를 켜지 않은 사람은 서버에 접속하지 않는다.
 */
object Cloud {
    private const val WORK = "windlog-cloud"
    private const val LIVE_MS = 4L * 60L * 60L * 1000L
    private const val MAX_KMH = 110.0
    private const val MIN_KM = 0.5
    private const val WATER_WAIT_MS = 28L * 24L * 60L * 60L * 1000L   // 서버가 30일 지난 기록은 받지 않는다
    private val net = Mutex()

    /** 기록 시작. 입수 중을 공개한 사람만 */
    fun started(context: Context, sessionId: String, sportKey: String, startMs: Long, spot: String?) {
        val p = CloudPrefs(context)
        if (!p.shareLive) return
        val body = JSONObject().put("p_id", p.cloudId(sessionId)).put("p_sport", sportKey).put("p_started", iso(startMs)).putOpt("p_spot", spot)
        enqueue(context, p, "start_session", body, startMs)
    }

    /** 기록 종료. 랭킹 공개면 요약을, 아니면 입수 중에서 내리기만 한다 */
    fun finished(context: Context, s: SessionSummary, endMs: Long, spot: String?) {
        val p = CloudPrefs(context)
        if (!p.sharing) return
        val done = if (p.shareRank) finishBody(p.cloudId(s.id), s, endMs, spot) else null
        if (done != null) enqueue(context, p, "finish_session", done, s.startTs, JSONObject().put("id", s.id))
        else if (p.shareLive) enqueue(context, p, "delete_session", JSONObject().put("p_id", p.cloudId(s.id)), s.startTs)
    }

    /** 랭킹에 올릴 수 없는 기록(0.5km 못 됨 · 너무 짧음 · 차 이동이 섞임 · 물 위가 아님)이면 null */
    internal fun finishBody(id: String, s: SessionSummary, endMs: Long, spot: String?): JSONObject? {
        val kmh = s.maxKts * 1.852
        val minutes = (s.elapsedSec / 60L).toInt()
        if (s.trimSuggested || kmh > MAX_KMH || minutes < 1 || s.distKm < MIN_KM || s.water == false) return null
        val end = maxOf(endMs, s.startTs + s.elapsedSec * 1000L)
        val b = s.best.upTo(s.maxKts)
        return JSONObject().put("p_id", id).put("p_sport", s.sportKey).put("p_started", iso(s.startTs)).put("p_ended", iso(end))
            .put("p_dist_km", String.format(Locale.US, "%.2f", s.distKm).toDouble()).put("p_minutes", minutes)
            .put("p_max_kmh", String.format(Locale.US, "%.1f", kmh).toDouble()).putOpt("p_spot", spot)
            .putOpt("p_best10", speed1(b.best10sKts)).putOpt("p_best5", speed1(b.best5sKts)).putOpt("p_best2", speed1(b.best2sKts))
    }

    private fun speed1(kts: Float?): Double? = kts?.takeIf { it > 0f && it.isFinite() }?.let { String.format(Locale.US, "%.1f", it * 1.852).toDouble() }

    /** 전에 랭킹에 올린 내 기록에 10초 최고를 채운다 (한 번만). 서버에 없는 기록은 새로 올리지 않는다 */
    fun fillSpeeds(context: Context, all: List<SessionSummary>) {
        val p = CloudPrefs(context)
        if (p.speedsFilled || p.refreshToken.isEmpty()) return
        val list = fillList(all) { p.cloudId(it) }
        if (list.length() > 0) enqueue(context, p, "fill_speeds", JSONObject().put("p_list", list), System.currentTimeMillis())
        p.speedsFilled = true
    }

    internal fun fillList(all: List<SessionSummary>, cloudId: (String) -> String): JSONArray {
        val out = JSONArray()
        for (s in all.filter { !it.trimSuggested }.sortedByDescending { it.startTs }) {
            if (out.length() >= 500) break
            val b = s.best.upTo(s.maxKts)
            val b10 = speed1(b.best10sKts) ?: continue
            out.put(JSONObject().put("id", cloudId(s.id)).put("b10", b10).putOpt("b5", speed1(b.best5sKts)).putOpt("b2", speed1(b.best2sKts)))
        }
        return out
    }

    /** 폰에서 지운 기록을 랭킹에서도 뺀다. [cloudId] 는 워치에서 온 기록이 이미 올라간 번호. 서버를 쓴 적이 없으면 아무 일도 하지 않는다 */
    fun removed(context: Context, sessionId: String, startMs: Long, cloudId: String? = null) {
        val p = CloudPrefs(context)
        if (p.refreshToken.isEmpty()) return
        enqueue(context, p, "delete_session", JSONObject().put("p_id", cloudId ?: p.cloudId(sessionId)), startMs)
    }

    /** 폰에서 기록을 다듬은 뒤(차 이동 자르기): 예전 것을 빼고 다듬은 값으로 다시 올린다 */
    fun replaced(context: Context, s: SessionSummary, spot: String?, cloudId: String? = null, from: Int = 0, to: Int = Int.MAX_VALUE) {
        val p = CloudPrefs(context)
        if (!p.shareRank) return
        val id = cloudId ?: p.cloudId(s.id)
        enqueue(context, p, "delete_session", JSONObject().put("p_id", id), s.startTs)
        finishBody(id, s, s.startTs + s.elapsedSec * 1000L, spot)
            ?.let { enqueue(context, p, "finish_session", it, s.startTs, JSONObject().put("id", s.id).put("a", from).put("b", to)) }
    }

    /** 누구나 볼 수 있는 것(입수 중 · 랭킹) 읽기. 로그인하지 않는다 */
    suspend fun open(fn: String, body: JSONObject): String? = withContext(Dispatchers.IO) {
        try {
            post("/rest/v1/rpc/$fn", body, null).takeIf { it.ok }?.text
        } catch (_: Exception) {
            null
        }
    }

    /** 서버에 있는 내 정보. 로그인한 적이 없으면 새로 만들지 않고 null */
    suspend fun profile(context: Context): JSONObject? {
        var o: JSONObject? = null
        online(context) { p ->
            if (p.refreshToken.isNotEmpty()) {
                val r = rpc(p, "my_profile", JSONObject())
                if (r.ok) {
                    keepProfile(p, r)
                    o = JSONObject(r.text)
                }
            }
            null
        }
        return o
    }

    /** 워치: 폰에 입력할 6자리. (숫자, 남은 초) — 안 되면 null */
    suspend fun pairCode(context: Context): Pair<String, Int>? {
        var out: Pair<String, Int>? = null
        online(context) { p ->
            val r = rpc(p, "pair_code", JSONObject())
            if (r.ok) out = JSONObject(r.text).let { it.getString("code") to it.getInt("seconds") }
            null
        }
        return out
    }

    /** 폰: 워치에 뜬 6자리를 넣는다. 잘되면 null, 아니면 화면에 보여 줄 말 */
    suspend fun pairAccept(context: Context, code: String): String? = online(context) { p ->
        val r = rpc(p, "pair_accept", JSONObject().put("p_code", code))
        val o = if (r.ok) JSONObject(r.text) else null
        when {
            o == null -> "잠시 뒤 다시 해 주세요"
            o.optBoolean("ok") -> null
            o.optString("why") == "too_many" -> "여러 번 틀렸어요. 10분 뒤에 다시 해 주세요"
            else -> "숫자가 달라요. 워치를 다시 봐 주세요"
        }
    }

    /** 폰: 클럽·스팟 등록 요청. 잘되면 null, 서버가 아직 모르는 기능이면 "none", 아니면 화면에 보여 줄 말 */
    suspend fun suggestPlace(context: Context, body: JSONObject): String? = online(context) { p ->
        val r = rpc(p, "suggest_place", body)
        when {
            r.ok -> null
            r.code == 404 -> "none"
            "place_exists" in r.text -> "이미 지도에 있는 곳이에요"
            "bad_name" in r.text -> "이름을 다시 봐 주세요 (2~30글자)"
            "no_place" in r.text -> "아직 서버에 없는 곳이에요. 새 등록으로 보내 주세요"
            "need_note" in r.text -> "무엇을 고칠지 적어 주세요"
            "too_many" in r.text -> "하루에 5곳까지 보낼 수 있어요"
            else -> "잠시 뒤 다시 해 주세요"
        }
    }

    /** 폰: 건의 · 문의. 로그인 없이 보낸다. 잘되면 null, 아니면 화면에 보여 줄 말 */
    suspend fun sendReport(name: String, note: String, contact: String): String? = withContext(Dispatchers.IO) {
        try {
            val r = post("/rest/v1/rpc/send_report", JSONObject().put("p", JSONObject().put("kind", "문의사항").put("name", name).put("note", note).put("contact", contact)), null)
            when {
                r.ok -> null
                "too_many" in r.text -> "오늘은 문의가 너무 많이 왔어요. 내일 다시 보내 주세요"
                else -> "잠시 뒤 다시 해 주세요"
            }
        } catch (_: Exception) {
            "인터넷 연결을 확인해 주세요"
        }
    }

    fun setShare(context: Context, live: Boolean, rank: Boolean) {
        val p = CloudPrefs(context)
        p.setShare(live, rank)
        if (p.sharing || p.refreshToken.isNotEmpty()) wake(context) else p.shareDirty = false
    }

    /** [track]: 물 위인지 볼 이 기기의 기록 번호와 구간. 서버로는 보내지 않는다 */
    private fun enqueue(context: Context, p: CloudPrefs, fn: String, body: JSONObject, startMs: Long, track: JSONObject? = null) {
        p.add(JSONObject().put("key", UUID.randomUUID().toString()).put("fn", fn).put("body", body).put("at", startMs).putOpt("track", track))
        wake(context)
    }

    /** 인터넷이 연결되는 대로 보낸다. 앱이 꺼져도 남아 있다 */
    fun wake(context: Context) {
        val work = OneTimeWorkRequestBuilder<CloudWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }

    /** 밀린 것을 순서대로 보낸다. 다시 시도해야 하면 false */
    internal suspend fun flush(context: Context): Boolean = withContext(Dispatchers.IO) {
        net.withLock {
            val p = CloudPrefs(context)
            // 다시 로그인할 때까지 쌓아 둔다
            if (p.googleLost) return@withLock true
            try {
                if (p.shareDirty) {
                    val live = p.shareLive
                    val rank = p.shareRank
                    val r = rpc(p, "set_sharing", JSONObject().put("p_live", live).put("p_rank", rank))
                    if (r.retry) return@withLock false
                    keepProfile(p, r)
                    // 보내는 사이 또 바꿨으면 한 번 더 보낸다
                    if (p.shareLive != live || p.shareRank != rank) return@withLock false
                    p.shareDirty = false
                }
                var later = false
                for (q in p.queue()) {
                    val body = q.getJSONObject("body")
                    var fn = q.getString("fn")
                    val skip = skip(q, p.queue())
                    val t = q.optJSONObject("track")
                    if (!skip && t != null) {
                        val w = Water.of(context, t.getString("id"), t.optInt("a", 0), t.optInt("b", Int.MAX_VALUE))
                        // 지도를 못 받으면 이것만 남겨 두고 나머지를 보낸다
                        if (w == null && System.currentTimeMillis() - q.getLong("at") < WATER_WAIT_MS) {
                            later = true
                            continue
                        }
                        if (w == true) body.put("p_water", true) else fn = "delete_session"
                    }
                    if (!skip && rpc(p, fn, if (fn == q.getString("fn")) body else JSONObject().put("p_id", body.getString("p_id"))).retry) return@withLock false
                    p.remove(q.getString("key"))
                }
                !later
            } catch (e: java.io.IOException) {
                // 원인만 남긴다 (별명·기록 내용은 적지 않는다)
                Log.w("WindLog", "server: " + e)
                p.googleLost
            }
        }
    }

    /** 늦게 나가게 된 시작 신호: 이미 끝났거나 4시간이 지났으면 보내지 않는다. 종료 신호는 그 뒤에 지웠으면 보내지 않는다 */
    internal fun skip(q: JSONObject, all: List<JSONObject>, now: Long = System.currentTimeMillis()): Boolean {
        if (q.getString("fn") == "finish_session") return all.dropWhile { it.getString("key") != q.getString("key") }
            .any { it.getString("fn") == "delete_session" && it.getJSONObject("body").optString("p_id") == q.getJSONObject("body").getString("p_id") }
        if (q.getString("fn") != "start_session") return false
        val id = q.getJSONObject("body").getString("p_id")
        return now - q.getLong("at") > LIVE_MS || all.any { it.getString("fn") != "start_session" && it.getJSONObject("body").optString("p_id") == id }
    }

    /** 별명·세일넘버·클럽 저장. 잘되면 null, 아니면 화면에 보여 줄 말 */
    suspend fun saveProfile(context: Context, nickname: String, sailNo: String, club: String): String? = online(context) { p ->
        // 별명을 아직 안 정했거나 이번에 안 고쳤으면 서버에 있는 별명을 그대로 쓴다.
        // (폰에서 바꾼 뒤 워치가 옛 별명을 다시 보내 바꾸기 횟수를 쓰는 일을 막는다)
        val name = nickname.takeUnless { it.isBlank() || it == p.nickname } ?: JSONObject(rpc(p, "my_profile", JSONObject()).text).getString("nickname")
        val r = rpc(p, "save_profile", JSONObject().put("p_nickname", name).put("p_sail_no", sailNo).put("p_club", club))
        if (r.ok) {
            keepProfile(p, r)
            null
        } else when {
            "nickname_wait" in r.text -> waitText(r.text)
            "nickname_taken" in r.text -> "이미 있는 별명이에요"
            "bad_nickname" in r.text -> "별명은 12글자까지예요"
            "bad_sail_no" in r.text -> "세일넘버는 10글자까지예요"
            else -> "잠시 뒤 다시 해 주세요"
        }
    }

    /** 서버가 알려 준 날짜(nickname_wait:2027-01-30)를 화면에 보여 줄 말로 */
    internal fun waitText(t: String): String = Regex("nickname_wait:\\d{4}-(\\d\\d)-(\\d\\d)").find(t)?.destructured
        ?.let { (m, d) -> "별명은 ${m.toInt()}월 ${d.toInt()}일부터 바꿀 수 있어요" } ?: "별명은 30일에 한 번 바꿀 수 있어요"

    /** 폰: 프로필 꾸미기 · 사진 · 신고. {data} 또는 {error: 화면에 보여 줄 말} */
    suspend fun look(context: Context, fn: String, body: JSONObject): JSONObject {
        val out = JSONObject()
        val e = online(context) { p ->
            // 보기만 할 때는 새 로그인을 만들지 않는다
            if (p.refreshToken.isEmpty() && fn in listOf("my_look", "photos_get", "my_club")) return@online null
            val r = rpc(p, fn, body)
            if (r.ok) out.put("data", org.json.JSONTokener(r.text).nextValue())
            if (r.ok) null else lookError(r.code, r.text)
        }
        return if (e == null) out else JSONObject().put("error", e)
    }

    internal fun lookError(code: Int, t: String): String = when {
        code == 404 -> "아직 준비 중이에요. 조금만 기다려 주세요"
        "bad_text" in t -> "글자는 6글자까지예요. 특수 문자는 못 써요"
        "no_badge" in t -> "아직 받지 않은 배지예요"
        "too_many" in t -> "오늘은 너무 많이 했어요. 내일 다시 해 주세요"
        "bad_name" in t -> "실명을 다시 봐 주세요. 한글이나 영문으로 두 글자부터예요"
        "need_google" in t -> "구글을 먼저 연결해 주세요"
        "no_club" in t -> "소속 클럽을 먼저 정해 주세요"
        "club_taken" in t -> "이 클럽에는 이미 클럽장이 있어요"
        "club_moved" in t -> "신청한 뒤에 소속 클럽을 바꾼 사람이에요"
        "not_chief" in t -> "클럽장만 고칠 수 있어요"
        "long_intro" in t -> "소개는 80자까지예요"
        "no_link" in t -> "소개에는 링크와 전화번호를 넣을 수 없어요"
        "bad_openchat" in t -> "오픈채팅 주소를 다시 봐 주세요"
        "bad_band" in t -> "밴드 주소를 다시 봐 주세요"
        "not_admin" in t -> "운영자만 할 수 있어요"
        "bad_notice" in t -> "제목은 40자, 내용은 2,000자까지예요"
        "pics_full" in t -> "공지 그림 자리가 다 찼어요. 옛 글의 그림을 지워 주세요"
        "many_pics" in t -> "그림은 4장까지예요"
        "lost_pic" in t -> "그림을 다시 골라 주세요"
        "bad_photo" in t || "big_photo" in t -> "이 사진은 쓸 수 없어요. 다른 사진으로 해 주세요"
        else -> "잠시 뒤 다시 해 주세요"
    }

    /** 서버에 있는 내 정보와 기록을 모두 지운다 (워치 안의 기록은 그대로) */
    suspend fun deleteAll(context: Context): String? = online(context) { p ->
        if (p.refreshToken.isNotEmpty() && !rpc(p, "delete_me", JSONObject()).ok) "잠시 뒤 다시 해 주세요"
        else {
            p.forget()
            null
        }
    }

    // ------------------------------------------------------------------ 구글로 계속하기 (폰)

    /** 합칠지 물어보는 동안만 들고 있는 구글 로그인. 저장하지 않는다 */
    private class Held(val email: String, val access: String, val refresh: String, val untilMs: Long)
    private var held: Held? = null

    /**
     * 구글 로그인을 지금 라이더에 잇는다. 끝까지 성공해야 이 폰의 로그인을 바꾼다.
     * 돌려주는 것: {how} 성공 · {ask: {phone, google}} 합칠지 물어보기 · {error} 화면에 보여 줄 말
     * [idToken] 이 없으면 방금 물어본 합치기를 이어서 한다.
     */
    suspend fun googleLogin(context: Context, idToken: String?, nonce: String, email: String, merge: Boolean): JSONObject = withContext(Dispatchers.IO) {
        net.withLock {
            val p = CloudPrefs(context)
            fun no(m: String) = JSONObject().put("error", m)
            try {
                if (p.google.isNotEmpty() && !p.googleLost) return@withLock no("이미 연결돼 있어요")
                val h = if (idToken == null) held ?: return@withLock no("다시 눌러 주세요") else {
                    if (p.googleLost && p.google != email) return@withLock no("전에 연결한 ${maskEmail(p.google)} 계정으로 로그인해 주세요")
                    val r = post("/auth/v1/token?grant_type=id_token", JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", nonce), null)
                    if (r.retry && r.code != 401) return@withLock no("서버가 바빠요. 잠시 뒤 다시")
                    if (!r.ok) {
                        Log.w("WindLog", "google: " + r.code)
                        return@withLock no("구글 로그인이 아직 준비되지 않았어요")
                    }
                    val o = JSONObject(r.text)
                    Held(email, o.getString("access_token"), o.getString("refresh_token"), System.currentTimeMillis() + (o.optLong("expires_in", 3600L) - 120L) * 1000L)
                }
                // 이 폰이 서버에 쓰던 익명 로그인이 있으면 연결표를 받아 함께 낸다
                var ticket: String? = null
                if (p.refreshToken.isNotEmpty() && p.google.isEmpty()) {
                    val t = rpc(p, "google_ticket", JSONObject())
                    if (!t.ok) return@withLock no("서버가 바빠요. 잠시 뒤 다시")
                    ticket = JSONObject(t.text).getString("ticket")
                }
                val r = post("/rest/v1/rpc/google_link", JSONObject().putOpt("p_ticket", ticket).put("p_merge", merge), h.access)
                if (!r.ok) return@withLock no("서버가 바빠요. 잠시 뒤 다시")
                val o = JSONObject(r.text)
                if (!o.optBoolean("ok")) return@withLock when (o.optString("why")) {
                    "merge" -> {
                        held = h
                        JSONObject().put("ask", o)
                    }
                    "other_google" -> no("이 폰의 기록은 이미 다른 구글 계정에 연결돼 있어요")
                    else -> no("다시 눌러 주세요")
                }
                held = null
                p.setGoogle(h.email, h.access, h.refresh, h.untilMs)
                val me = o.getJSONObject("me")
                keepProfile(p, Reply(200, me.toString()))
                if (!p.shareDirty && !(me.isNull("share_live") && me.isNull("share_rank"))) p.adoptShare(me.optBoolean("share_live"), me.optBoolean("share_rank"))
                if (ticket != null) p.add(JSONObject().put("key", UUID.randomUUID().toString()).put("fn", "google_done").put("body", JSONObject().put("p_ticket", ticket)).put("at", System.currentTimeMillis()))
                wake(context)
                JSONObject().put("how", o.optString("how"))
            } catch (e: Exception) {
                Log.w("WindLog", "google: " + e.javaClass.simpleName)
                no(if (e is Busy) "서버가 바빠요. 잠시 뒤 다시" else "인터넷 연결을 확인해 주세요")
            }
        }
    }

    /** 합치지 않기로 함: 들고 있던 구글 로그인을 버린다. 이 폰은 그대로다 */
    suspend fun googleCancel() = withContext(Dispatchers.IO) {
        val h = held ?: return@withContext
        held = null
        signOut(h.access)
    }

    /** 구글 로그아웃. 못 보낸 기록이 남아 있으면 "queue" 를 돌려주고 멈춘다. 이 폰의 기록은 지우지 않는다 */
    suspend fun logout(context: Context, force: Boolean, before: suspend () -> Unit = {}): String? {
        val p = CloudPrefs(context)
        if (!force && (p.shareDirty || p.queue().isNotEmpty())) flush(context)
        if (force || p.queue().isEmpty()) before()   // 알림 주소 지우기처럼 로그인이 있어야 하는 일
        return withContext(Dispatchers.IO) {
            net.withLock {
                if (!force && p.queue().isNotEmpty()) return@withLock "queue"
                val t = p.accessToken
                p.logout()
                signOut(t)
                null
            }
        }
    }

    private fun signOut(token: String) {
        try {
            if (token.isNotEmpty()) post("/auth/v1/logout?scope=local", JSONObject(), token)
        } catch (_: Exception) {
        }
    }

    /** 어깨너머로 보이지 않게: hong@example.com → ho•••@example.com */
    fun maskEmail(e: String): String = if ('@' !in e) "" else e.substringBefore('@').take(2) + "•••@" + e.substringAfter('@')

    private suspend fun online(context: Context, f: (CloudPrefs) -> String?): String? = withContext(Dispatchers.IO) {
        net.withLock {
            try {
                f(CloudPrefs(context))
            } catch (e: Exception) {
                Log.w("WindLog", "server: " + e)
                if (e is Lost) "구글 로그인이 풀렸어요. 내 정보에서 다시 로그인해 주세요" else if (e is Busy) "서버가 바빠요. 잠시 뒤 다시" else "인터넷 연결을 확인해 주세요"
            }
        }
    }

    private fun keepProfile(p: CloudPrefs, r: Reply) {
        if (!r.ok) return
        val o = JSONObject(r.text)
        fun v(k: String) = if (o.isNull(k)) "" else o.optString(k)
        p.setProfile(v("nickname"), v("sail_no"), v("club"))
    }

    // ------------------------------------------------------------------ 통신

    /** 인터넷은 되는데 서버가 받아 주지 않음 */
    private open class Busy(m: String) : java.io.IOException(m)

    /** 구글 로그인이 풀림. 새 익명 로그인을 몰래 만들지 않고 다시 로그인하기를 기다린다 */
    private class Lost : Busy("google login")

    internal class Reply(val code: Int, val text: String) {
        val ok get() = code in 200..299
        /** 서버나 통신이 잠깐 안 되는 경우. 그 밖의 거절은 다시 보내도 같으므로 버린다 */
        val retry get() = code == 401 || code == 408 || code == 429 || code >= 500
    }

    private fun rpc(p: CloudPrefs, fn: String, body: JSONObject): Reply {
        val r = post("/rest/v1/rpc/$fn", body, token(p, false))
        return if (r.code == 401) post("/rest/v1/rpc/$fn", body, token(p, true)) else r
    }

    /** 로그인. 처음에는 가입 없이 익명으로 시작한다 */
    private fun token(p: CloudPrefs, renew: Boolean): String {
        if (p.googleLost) throw Lost()
        if (!renew && p.accessToken.isNotEmpty() && System.currentTimeMillis() < p.accessUntilMs) return p.accessToken
        if (p.refreshToken.isNotEmpty()) {
            val r = post("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", p.refreshToken), null)
            if (r.ok) return keep(p, r)
            if (p.google.isNotEmpty() && r.code in 400..403) {
                p.googleLost = true
                throw Lost()
            }
            if (r.retry && r.code != 401) throw Busy("login " + r.code)
        }
        val r = post("/auth/v1/signup", JSONObject(), null)
        if (!r.ok) throw Busy("signup " + r.code)
        val t = keep(p, r)
        // 새로 만든 로그인에는 공개 여부가 비어 있으므로 다시 알린다
        if (p.asked) post("/rest/v1/rpc/set_sharing", JSONObject().put("p_live", p.shareLive).put("p_rank", p.shareRank), t)
        if (p.nickname.isNotEmpty()) {
            post("/rest/v1/rpc/save_profile", JSONObject().put("p_nickname", p.nickname).put("p_sail_no", p.sailNo).put("p_club", p.club), t)
        }
        return t
    }

    private fun keep(p: CloudPrefs, r: Reply): String {
        val o = JSONObject(r.text)
        val t = o.getString("access_token")
        p.setTokens(t, o.getString("refresh_token"), System.currentTimeMillis() + (o.optLong("expires_in", 3600L) - 120L) * 1000L)
        return t
    }

    private fun post(path: String, body: JSONObject, token: String?): Reply {
        val c = URL(BuildConfig.SERVER_URL + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.doOutput = true
            c.setRequestProperty("apikey", BuildConfig.SERVER_KEY)
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            return Reply(code, (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: "")
        } finally {
            c.disconnect()
        }
    }

    private fun iso(ms: Long): String = Instant.ofEpochMilli(ms).toString()
}

class CloudWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (Cloud.flush(applicationContext)) Result.success() else Result.retry()
}
