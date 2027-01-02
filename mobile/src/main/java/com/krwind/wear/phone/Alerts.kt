package com.krwind.wear.phone

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.krwind.wear.MainActivity
import com.krwind.wear.R
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.data.WindRule
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 알림. 바람·기록·배지 알림은 모두 폰 안에서 정하고 보낸다. 다른 사람이 한 일(PUSH)만 서버가 보내 준다 (Push.kt).
 * 설정은 화면(alerts.js)이 만들고 여기에 저장한다.
 * 밤 9시부터 아침 8시까지는 보내지 않는다. 기록 끝내기를 잊은 것만 예외이고, 서버가 보낸 것은 소리 없이 띄운다.
 */
object Alerts {
    const val WIND = "windlog_wind"
    const val FORGOT = "windlog_forgot"
    const val NEWS = "windlog_news"
    const val CLUB = "windlog_club"
    const val FORGOT_ID = 4302

    /** 서버가 보내 주는 알림: 우리 클럽 첫 입수 · 새 회원(클럽장) · 클럽장 신청 · 신고 · 건의(운영자) */
    val PUSH = listOf("first", "join", "op_chief", "op_report", "op_ask")
    private const val TAG = "windlog-wind"
    private const val BADGE = "windlog-badge"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("windlog_alerts", Context.MODE_PRIVATE)

    private fun quiet() = LocalTime.now().hour !in 8..20

    // ------------------------------------------------------------------ 설정

    fun config(context: Context): JSONObject = clean(
        try {
            JSONObject(prefs(context).getString("cfg", null) ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
    )

    /** 이상한 값은 버리고 빠진 값은 처음 값으로 채운다 */
    internal fun clean(o: JSONObject): JSONObject {
        fun ints(a: JSONArray?, r: IntRange) = (0 until (a?.length() ?: 0)).map { a!!.optInt(it, -1) }.filter { it in r }.distinct().sorted()
        val spots = JSONArray()
        val src = o.optJSONArray("spots") ?: JSONArray()
        for (i in 0 until src.length()) {
            val s = src.optJSONObject(i) ?: continue
            val la = s.optDouble("la")
            val lo = s.optDouble("lo")
            val secs = ints(s.optJSONArray("secs"), 0..7)
            val n = s.optString("n").take(60)
            if (spots.length() >= 5 || n.isEmpty() || secs.isEmpty() || !(la in -90.0..90.0) || !(lo in -180.0..180.0)) continue
            spots.put(
                JSONObject().put("n", n).put("la", la).put("lo", lo).put("ms", s.optInt("ms", 6).coerceIn(3, 15)).put("h", s.optInt("h", 2).coerceIn(1, 3))
                    .put("dir", s.optString("dir").takeIf { it in setOf("any", "good", "own") } ?: "any").put("secs", JSONArray(secs)).put("on", s.optBoolean("on", true))
            )
        }
        return JSONObject().put("hour", o.optInt("hour", 19).coerceIn(17, 20)).put("days", JSONArray(ints(o.optJSONArray("days"), 0..6).ifEmpty { (0..6).toList() }))
            .put("spots", spots).put("stop", o.optBoolean("stop", true)).put("watch", o.optBoolean("watch", true)).put("badge", o.optBoolean("badge", true))
            .apply { for (k in PUSH) put(k, o.optBoolean(k, true)) }
    }

    fun save(context: Context, o: JSONObject) {
        prefs(context).edit().putString("cfg", clean(o).toString()).commit()
        plan(context, reset = true)
        opened(context)
    }

    fun on(context: Context, k: String): Boolean = config(context).optBoolean(k)

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** 화면에 줄 지금 설정 */
    fun state(context: Context): JSONObject = config(context).put("allowed", allowed(context))

    // ------------------------------------------------------------------ 보내기

    private fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(WIND, "바람 알림", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(FORGOT, "기록 끝내기를 잊었을 때", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(NEWS, "기록과 배지 소식", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CLUB, "클럽 소식", NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** 눌렀을 때 앱에서 열 곳: wind:날짜|스팟 · alert:스팟 · rec:기록 · memo:기록 · live · club · admin */
    fun open(context: Context, where: String): PendingIntent = PendingIntent.getActivity(
        context, where.hashCode(), Intent(context, MainActivity::class.java).putExtra("open", where).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    @SuppressLint("MissingPermission")
    fun post(context: Context, channel: String, tag: String, id: Int, title: String, text: String, tap: PendingIntent, actions: List<Pair<String, PendingIntent>> = emptyList(), silent: Boolean = false): Boolean {
        if (!allowed(context)) return false
        channels(context)
        val b = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_krwind).setColor(0xFF0D979C.toInt())
            .setContentTitle(title).setContentText(text.lineSequence().first()).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap).setAutoCancel(true).setSilent(silent)
        for ((t, p) in actions) b.addAction(0, t, p)
        return try {
            NotificationManagerCompat.from(context).notify(tag, id, b.build())
            true
        } catch (e: Exception) {
            Log.w("WindLog", "alert: $e")
            false
        }
    }

    fun cancel(context: Context, tag: String, id: Int) = NotificationManagerCompat.from(context).cancel(tag, id)

    // ------------------------------------------------------------------ 바람

    private fun spotsOn(c: JSONObject): List<JSONObject> = c.getJSONArray("spots").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.filter { it.optBoolean("on") }

    /** 다음 확인을 예약한다. 날짜마다 이름이 달라서 여러 번 불러도 겹치지 않는다 */
    fun plan(context: Context, reset: Boolean = false, skipToday: Boolean = false) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val c = config(context)
        if (spotsOn(c).isEmpty()) {
            wm.cancelAllWorkByTag(TAG)
            return
        }
        if (reset) wm.cancelAllWorkByTag(TAG)
        val now = ZonedDateTime.now()
        var t = now.toLocalDate().atTime(c.getInt("hour"), 0).atZone(now.zone)
        if (skipToday || !t.isAfter(now)) t = t.plusDays(1)
        val work = OneTimeWorkRequestBuilder<WindWorker>().addTag(TAG).setInitialDelay(Duration.between(now, t).toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("day" to t.toLocalDate().toString()))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.MINUTES).build()
        wm.enqueueUniqueWork("$TAG-${t.toLocalDate()}", ExistingWorkPolicy.KEEP, work)
    }

    /**
     * 내일 예보를 보고 조건에 맞는 곳을 알린다. [now] = 설정 화면의 「지금 한번 받아 보기」: 요일과 이미 보냈는지를 따지지 않는다.
     * {sent: 보낸 곳 수, fail: 예보를 못 받은 곳 수}
     */
    fun wind(context: Context, now: Boolean = false): JSONObject {
        val c = config(context)
        val day = LocalDate.now().plusDays(1)
        val days = c.getJSONArray("days").let { a -> (0 until a.length()).map { a.getInt(it) } }
        var sent = 0
        var fail = 0
        if (now || day.dayOfWeek.value % 7 in days) for (s in spotsOn(c)) {
            val key = "$day|${s.getString("n")}"
            val done = prefs(context).getStringSet("sent", emptySet()).orEmpty().filter { it.startsWith(day.toString()) }.toSet()
            if (!now && key in done) continue
            val fc = PhoneStore.dayForecast(context, s.getDouble("la"), s.getDouble("lo"), "auto", day.toString())
            if (fc == null) {
                fail++
                continue
            }
            if (tell(context, s, fc, day, sent > 0)) {
                sent++
                if (!now) prefs(context).edit().putStringSet("sent", done + key).commit()
            }
        }
        return JSONObject().put("sent", sent).put("fail", fail)
    }

    private fun list(o: JSONObject, k: String): List<Double?> = o.optJSONArray(k).let { a -> (0 until (a?.length() ?: 0)).map { i -> if (a!!.isNull(i)) null else a.optDouble(i).takeIf { it.isFinite() } } }

    private fun tell(context: Context, s: JSONObject, fc: JSONObject, day: LocalDate, silent: Boolean): Boolean {
        val secs = s.getJSONArray("secs").let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
        val r = WindRule.find(list(fc, "w"), list(fc, "d"), list(fc, "g"), s.getInt("ms"), s.getInt("h"), secs) ?: return false
        val n = s.getString("n")
        val short = n.replace(Regex(" \\(.*\\)$"), "")
        val dow = "월화수목금토일"[day.dayOfWeek.value - 1]
        val t = list(fc, "t").getOrNull((r.a + r.b) / 2)
        val tide = WindRule.highTide(list(fc, "sea"), (r.a + r.b) / 2.0)
        val more = listOfNotNull(tide?.let { "만조 $it" }, t?.let { "기온 ${Math.round(it)}°C" }).joinToString(" · ")
        val fierce = WindRule.fierce(r)
        val text = listOf("${dow}요일 ${WindRule.span(r.a, r.b)}, ${(WindRule.dirName(r.dir) + " " + WindRule.speed(r)).trim()}", more, if (fierce) "아주 센 바람이에요. 기상특보를 꼭 확인하세요" else "예보라 실제와 다를 수 있어요")
            .filter { it.isNotEmpty() }.joinToString("\n")
        return post(
            context, WIND, n, 4310, if (fierce) "💨 내일 $short 바람이 아주 세요" else "💨 내일 $short 바람 좋아요", text, open(context, "wind:$day|$n"),
            listOf("예보 보기" to open(context, "wind:$day|$n"), "이 지역 고치기" to open(context, "alert:$n")), silent
        )
    }

    // ------------------------------------------------------------------ 워치 기록

    fun watchSaved(context: Context, list: List<SessionSummary>) {
        if (list.isEmpty() || MainActivity.front || quiet() || !on(context, "watch")) return
        val s = list.maxBy { it.startTs }
        val kmh = AppPrefs(context).unit == "kmh"
        val line = String.format(Locale.US, "%s %.1f km · 최고 %.1f %s", s.sportName, s.distM / 1000.0, if (kmh) s.maxKts * 1.852f else s.maxKts, if (kmh) "km/h" else "kts")
        if (list.size == 1) post(context, NEWS, "watch", 4311, "⌚ 워치 기록이 저장됐어요", line, open(context, "rec:${s.id}"), listOf("메모 남기기" to open(context, "memo:${s.id}")))
        else post(context, NEWS, "watch", 4311, "⌚ 워치 기록 ${list.size}개가 저장됐어요", "가장 최근: $line", open(context, "rec:${s.id}"))
    }

    // ------------------------------------------------------------------ 서버가 보낸 것

    fun push(context: Context, d: Map<String, String>): Boolean {
        val kind = d["kind"] ?: return false
        val title = d["title"]?.take(60) ?: return false
        if (kind !in PUSH || !on(context, kind)) return false
        val tap = d["tap"]?.takeIf { it in setOf("live", "club", "admin") } ?: "home"
        return post(context, CLUB, kind, 4320, title, d["body"]?.take(160) ?: "", open(context, tap), silent = quiet())
    }

    // ------------------------------------------------------------------ 창단 테스터 배지

    /** 화면이 알려 준다: 아직 배지를 못 받았고 받을 수 있는 사람인지 */
    fun badge(context: Context, need: Boolean) {
        prefs(context).edit().putBoolean("need", need).commit()
        opened(context)
    }

    /** 앱을 열 때마다 일주일 뒤로 미룬다. 그래서 일주일 동안 안 열었을 때만 한 번 울린다 */
    fun opened(context: Context) {
        Push.later(context)
        val p = prefs(context)
        p.edit().putLong("opened", System.currentTimeMillis()).apply()
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!p.getBoolean("need", false) || !on(context, "badge")) {
            wm.cancelUniqueWork(BADGE)
            return
        }
        val now = ZonedDateTime.now()
        val t = now.toLocalDate().plusDays(7).atTime(12, 0).atZone(now.zone)
        wm.enqueueUniqueWork(BADGE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<BadgeWorker>().setInitialDelay(Duration.between(now, t).toMillis(), TimeUnit.MILLISECONDS).build())
    }

    /** 열흘 넘게 안 열면 서버가 14일을 처음부터 다시 센다 */
    fun badgeNow(context: Context) {
        val p = prefs(context)
        val left = 10 - ((System.currentTimeMillis() - p.getLong("opened", 0L)) / 86_400_000L).toInt()
        if (left !in 1..4 || quiet() || !p.getBoolean("need", false) || !on(context, "badge")) return
        post(context, NEWS, "badge", 4312, "🏅 창단 테스터 배지를 지켜 주세요", "${left}일 더 안 열면 14일을 처음부터 다시 세요. 눌러서 한 번만 열어 주세요", open(context, "home"))
    }

    // ------------------------------------------------------------------ 기록 끝내기를 잊었을 때

    private const val STILL_MS = 30 * 60_000L

    fun stillMs(context: Context): Long = if (com.krwind.wear.BuildConfig.DEBUG) prefs(context).getLong("still", STILL_MS) else STILL_MS

    /** 가상 폰 시험용: 정한 시각에 도는 일을 곧바로 돌린다 */
    fun soon(context: Context) = WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<WindWorker>().setInputData(workDataOf("day" to LocalDate.now().toString())).build())

    /** 가상 폰 시험용 */
    fun clear(context: Context) = NotificationManagerCompat.from(context).cancelAll()

    /** 가상 폰 시험용 */
    fun setStill(context: Context, ms: Long) = prefs(context).edit().putLong("still", ms).commit()
}

class WindWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val now = ZonedDateTime.now()
        // 폰이 꺼져 있다가 다음 날 켜진 것이면 그냥 지나간다
        val today = inputData.getString("day") == now.toLocalDate().toString()
        val fail = if (today && now.hour in 8..20) Alerts.wind(applicationContext).getInt("fail") else 0
        Alerts.plan(applicationContext, skipToday = true)
        return if (fail > 0 && now.hour <= 20 && runAttemptCount < 6) Result.retry() else Result.success()
    }
}

class BadgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Alerts.badgeNow(applicationContext)
        return Result.success()
    }
}
