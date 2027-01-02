package com.krwind.wear.phone

import android.webkit.JavascriptInterface
import com.krwind.wear.BuildConfig
import com.krwind.wear.MainActivity
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.BestSpeeds
import com.krwind.wear.data.Gear
import com.krwind.wear.data.GearLog
import com.krwind.wear.data.OwnGear
import com.krwind.wear.data.PLACE_LIST_PUBLIC
import com.krwind.wear.data.Places
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.Sports
import com.krwind.wear.net.Cloud
import com.krwind.wear.net.CloudPrefs
import com.krwind.wear.net.Water
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 화면(assets/www)과 앱 기능 사이의 다리.
 * 화면은 앱 안에 든 파일만 쓰고, 바깥 페이지는 열지 않으므로 이 다리를 부를 수 있는 것은 우리 화면뿐이다.
 */
class Bridge(private val a: MainActivity, private val scope: CoroutineScope) {
    private val prefs = AppPrefs(a)

    @JavascriptInterface
    fun call(n: Int, method: String, args: String) {
        scope.launch(Dispatchers.IO) {
            val r: Any? = try {
                run(method, JSONObject(args))
            } catch (e: Exception) {
                android.util.Log.w("WindLog", "bridge $method: $e")
                JSONObject().put("error", "잠시 뒤 다시 해 주세요")
            }
            a.js("WL.cb($n,${if (r is String) JSONObject.quote(r) else r ?: "null"})")
        }
    }

    private suspend fun run(m: String, o: JSONObject): Any? = when (m) {
        "init" -> init()
        "me" -> me()
        "records" -> PhoneStore.records(a)
        "track" -> PhoneStore.track(a, o.getString("id"))
        "forecast" -> {
            val id = o.getString("id")
            val s = SessionStorage.loadIndex(a).first { it.id == id }
            PhoneStore.saveForecast(a, id, s.startTs, o.optString("spot"), if (o.has("lat")) o.getDouble("lat") else null, if (o.has("lon")) o.getDouble("lon") else null)
            PhoneStore.meta(a, id)
        }
        "gearOf" -> gearOf(o.getString("sport"))
        "gearAdd" -> {
            val sport = o.getString("sport")
            val f = o.getString("field")
            val v = OwnGear.value(f, o.getString("num"), o.optString("width"))
            if (v == null) JSONObject().put("error", "크기를 다시 봐 주세요")
            else {
                prefs.setOwnGear(sport, f, OwnGear.add(prefs.ownGear(sport, f), v))
                prefs.setGear(sport, f, v)
                gearOf(sport)
            }
        }
        "gearDel" -> {
            val sport = o.getString("sport")
            val f = o.getString("field")
            prefs.setOwnGear(sport, f, prefs.ownGear(sport, f) - o.getString("v"))
            gearOf(sport)
        }
        "gearPick" -> {
            prefs.setGear(o.getString("sport"), o.getString("field"), o.getString("v"))
            gearOf(o.getString("sport"))
        }
        "gearSet" -> {
            val g = o.getJSONObject("gear")
            val map = g.keys().asSequence().filter { it in Gear.KEYS && g.getString(it).isNotEmpty() }.associateWith { g.getString(it) }
            SessionStorage.update(a, o.getString("id")) { it.copy(gear = map.ifEmpty { null }) }
            true
        }
        // 기록 메모. 폰에만 두고 서버로 보내지 않는다. 비우면 지운다
        "memo" -> {
            val id = o.getString("id")
            if (SessionStorage.loadIndex(a).none { it.id == id }) JSONObject().put("error", "기록을 찾을 수 없어요")
            else {
                PhoneStore.put(a, id, "memo" to o.getString("text").trim().take(300).ifEmpty { null })
                true
            }
        }
        // 타는 중에 바꾼 장비 (첫 칸 = 처음 장비). 한 칸이면 안 바꾼 기록이다
        "gearLog" -> {
            val list = o.getJSONArray("log")
            val log = GearLog.fromJson(list)
            val first = list.getJSONObject(0).getJSONObject("gear")
            val map = Gear.KEYS.filter { first.optString(it, "").isNotEmpty() }.associateWith { first.getString(it) }
            SessionStorage.update(a, o.getString("id")) { it.copy(gear = map.ifEmpty { null }, gearLog = log) }
            true
        }
        // 기록 중에 장비 바꾸기. 다음에 시작할 때도 이 장비가 먼저 골라져 있다
        "gearChange" -> {
            val g = o.getJSONObject("gear")
            for (k in g.keys()) if (k in Gear.KEYS) prefs.setGear(o.getString("sport"), k, g.getString(k))
            PhoneRecordingService.send(a, PhoneRecordingService.GEAR, gear = g.toString())
        }
        "trim" -> {
            val id = o.getString("id")
            val t = o.optJSONObject("trim")
            PhoneStore.put(a, id, "trim" to t)
            // 구간이 달라지면 물 위인지도 그 구간으로 다시 본다
            SessionStorage.update(a, id) { it.copy(water = null) }
            val s = SessionStorage.loadIndex(a).first { it.id == id }
            val n = if (t == null) s else s.copy(
                startTs = t.getLong("startTs"), elapsedSec = t.getLong("sec"), distM = t.getDouble("m"),
                maxKts = t.getDouble("max").toFloat(), trimSuggested = t.optBoolean("car"),
                best = BestSpeeds(best2sKts = kts(t, "b2"), best5sKts = kts(t, "b5"), best10sKts = kts(t, "b10"))
            )
            val m0 = PhoneStore.meta(a, id)
            Cloud.replaced(a, n, m0.optString("spot").ifEmpty { null }, m0.optString("cid").ifEmpty { null }, t?.optInt("a", 0) ?: 0, t?.optInt("b", Int.MAX_VALUE) ?: Int.MAX_VALUE)
            true
        }
        // 아직 모르는 기록이 물 위였는지 확인한다. 새로 알게 된 개수
        "water" -> Water.sweep(a) { PhoneStore.meta(a, it).has("trim") } + trimmed()
        "waterTest" -> if (BuildConfig.DEBUG) Water.spot(a, o.getDouble("lat"), o.getDouble("lon")) else null
        "remove" -> {
            val id = o.getString("id")
            val s = SessionStorage.loadIndex(a).first { it.id == id }
            val cid = PhoneStore.meta(a, id).optString("cid").ifEmpty { null }
            SessionStorage.delete(a, id)
            WatchInbox.forget(a, id)
            Cloud.removed(a, id, s.startTs, cid)
            true
        }
        "start" -> a.startRecording(o.getString("sport"))
        "pause" -> PhoneRecordingService.send(a, PhoneRecordingService.PAUSE)
        "resume" -> PhoneRecordingService.send(a, PhoneRecordingService.RESUME)
        "stop" -> PhoneRecordingService.send(a, PhoneRecordingService.STOP)
        "live" -> PhoneRecordingService.live.value
        "seen" -> PhoneRecordingService.live.value.let { if (!it.optBoolean("on") && !it.optBoolean("saving")) PhoneRecordingService.live.value = JSONObject() }
        "open" -> if (o.getString("fn") in OPEN) Cloud.open(o.getString("fn"), o.optJSONObject("body") ?: JSONObject())?.let { org.json.JSONTokener(it).nextValue().takeUnless { v -> v == JSONObject.NULL } } else null   // 목록일 때도, 프로필처럼 하나일 때도 있다
        "share" -> {
            Cloud.setShare(a, o.getBoolean("live"), o.getBoolean("rank"))
            me()
        }
        "profile" -> result(Cloud.saveProfile(a, o.getString("nick"), o.optString("sail"), o.optString("club"))).also { Push.later(a) }
        "pair" -> result(Cloud.pairAccept(a, o.getString("code")))
        "google" -> try {
            // merge: 방금 물어본 합치기를 이어서 한다 (계정을 다시 고르지 않는다)
            val r = if (o.optBoolean("merge")) Cloud.googleLogin(a, null, "", "", true)
            else GoogleLogin.ask(a).let { Cloud.googleLogin(a, it.idToken, it.nonce, it.email, false) }
            Push.later(a)
            me().put("how", r.optString("how")).put("ask", r.optJSONObject("ask")).put("error", r.opt("error"))
        } catch (e: GoogleLogin.Stop) {
            me().put("stop", true).put("error", e.message?.ifEmpty { null })
        }
        "googleNo" -> Cloud.googleCancel()
        // 프로필 꾸미기 · 신고. 화면이 부를 수 있는 것만
        "look" -> if (o.getString("fn") in LOOK) Cloud.look(a, o.getString("fn"), o.optJSONObject("body") ?: JSONObject()) else null
        "pickPhoto" -> a.pickPhoto(o.optBoolean("long"))
        "noticePic" -> noticePic(o.getString("id"), o.optBoolean("small"), o.optBoolean("own"))
        "logout" -> {
            val e = Cloud.logout(a, o.optBoolean("force")) { Push.forget(a) }
            result(e)
        }
        "refresh" -> {
            val p = Cloud.profile(a)
            me().put("devices", p?.optInt("devices") ?: 0).put("ok", p != null)
        }
        "wipe" -> result(Cloud.deleteAll(a))
        "extra" -> PhoneStore.setExtra(a, o.getJSONArray("list"))
        "suggest" -> {
            val body = JSONObject().put("p_name", o.getString("name")).put("p_club", o.getBoolean("club")).put("p_lat", o.getDouble("lat"))
                .put("p_lon", o.getDouble("lon")).put("p_sports", o.getJSONArray("sports")).put("p_note", o.optString("note")).put("p_edit", o.optBoolean("edit"))
            val e = Cloud.suggestPlace(a, body)
            if (e == "none") JSONObject().put("share", true) else JSONObject().put("error", e)
        }
        "ask" -> {
            val note = o.getString("note").trim()
            val device = "(폰 앱 ${BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE})"
            result(Cloud.sendReport("[윈드로그 앱] ${o.getString("kind")} · ${note.lineSequence().first().take(40)}", "$note\n\n$device", o.optString("contact")))
        }
        "shareText" -> a.shareText(o.getString("text"))
        "shareKakao" -> a.shareKakao(o.getString("text").take(2000))
        "fcModels" -> {
            val a1 = o.getJSONArray("ids")
            PhoneStore.setForecastModels(a, List(a1.length()) { a1.getString(it) }, o.getString("name"))
        }
        // 워치에 있는 기록 가져오기: 이어진 워치 수와 바로 받은 개수
        "watchPull" -> JSONObject().put("n", WatchInbox.collect(a)).put("nodes", WatchInbox.ask(a))
        // 가상 폰 시험용: 워치가 보낸 것처럼 넣어 본다
        "watchTest" -> BuildConfig.DEBUG && WatchInbox.save(a, o.getString("id"), o.getString("summary"), o.getString("gpx").toByteArray(), o.optString("cid"))
        "watchTell" -> if (BuildConfig.DEBUG) { MainActivity.front = false; Alerts.watchSaved(a, SessionStorage.loadIndex(a).filter { WatchInbox.isWatch(it.id) }.take(1)) } else false
        // 가상 폰 시험용: 앱 폴더에 넣어 둔 사진을 고른 것처럼 줄여 본다
        "photoTest" -> if (BuildConfig.DEBUG) a.readPhoto(android.net.Uri.fromFile(java.io.File(a.filesDir, "t.jpg")), o.optBoolean("long")) else null
        // 알림 (Alerts 참고)
        "alerts" -> Alerts.state(a)
        "alertsSave" -> {
            Alerts.save(a, o)
            Alerts.state(a)
        }
        "alertsAsk" -> JSONObject().put("allowed", a.allowAlerts()).also { Push.later(a) }
        "alertsPhone" -> a.alertSettings()
        "alertsTry" -> Alerts.wind(a, now = true)
        "alertsBadge" -> Alerts.badge(a, o.getBoolean("need"))
        "alertsSoon" -> if (BuildConfig.DEBUG) { Alerts.soon(a); true } else false
        "pushProbe" -> if (BuildConfig.DEBUG) Push.probe() else false
        "pushTry" -> if (BuildConfig.DEBUG) Alerts.push(a, o.keys().asSequence().associateWith { o.getString(it) }) else false
        "alertsClear" -> if (BuildConfig.DEBUG) { Alerts.clear(a); true } else false
        "alertsStill" -> if (BuildConfig.DEBUG) Alerts.setStill(a, o.getLong("ms")) else false
        "unit" -> prefs.unit = o.getString("v")
        "buzz" -> prefs.buzzOn = o.getBoolean("on")
        "gpx" -> a.shareGpx(o.getString("id"))
        "card" -> a.shareImage(o.getString("png"))
        "backup" -> a.saveBackup()
        "restore" -> a.openBackup()
        "exit" -> a.runOnUiThread { a.moveTaskToBack(true) }
        else -> null
    }.let { if (it == Unit) true else it }

    /** 자른 기록은 남긴 구간만 본다 */
    private suspend fun trimmed(): Int {
        var n = 0
        for (s in SessionStorage.loadIndex(a)) {
            if (s.water != null) continue
            val t = PhoneStore.meta(a, s.id).optJSONObject("trim") ?: continue
            if (Water.of(a, s.id, t.optInt("a", 0), t.optInt("b", Int.MAX_VALUE)) == null) break
            n++
        }
        return n
    }

    private fun kts(o: JSONObject, k: String): Float? = if (o.has(k) && !o.isNull(k)) o.getDouble(k).toFloat() else null

    private fun result(e: String?): JSONObject = me().put("error", e)

    private fun me(): JSONObject {
        val p = CloudPrefs(a)
        return JSONObject().put("asked", p.asked).put("live", p.shareLive).put("rank", p.shareRank).put("nick", p.nickname)
            .put("sail", p.sailNo).put("club", p.club).put("login", p.refreshToken.isNotEmpty())
            .put("canGoogle", GoogleLogin.ready).put("google", Cloud.maskEmail(p.google)).put("lost", p.googleLost)
    }

    private fun init(): JSONObject {
        val sports = JSONArray()
        for (s in Sports.ALL) sports.put(
            JSONObject().put("key", s.key).put("name", s.koreanName).put("cat", s.category.label).put("foil", s.foilSport && s.key != "Windsurf")
                .put("paddle", Sports.isPaddle(s.key)).put("surf", Sports.isSurfWave(s.key)).put("icon", a.resources.getResourceEntryName(s.iconRes))
        )
        val places = JSONArray()
        // lat·lon 은 예보를 받는 앞바다, mlat·mlon 은 지도에 찍는 클럽·스팟 자리
        for (p in PLACE_LIST_PUBLIC) places.put(
            JSONObject().put("name", p.name).put("club", p.isClub).put("lat", p.seaLat).put("lon", p.seaLon).put("mlat", p.lat).put("mlon", p.lon).put("sports", p.sports).put("country", p.country).put("region", p.region)
        )
        return JSONObject().put("version", BuildConfig.VERSION_NAME).put("sports", sports).put("places", places).put("clubs", JSONArray(Places.clubs))
            .put("unit", prefs.unit).put("buzz", prefs.buzzOn).put("lastSport", prefs.lastSport).put("me", me()).put("live", PhoneRecordingService.live.value).put("open", a.takeOpen())
    }

    private fun gearOf(sport: String): JSONObject {
        val cur = if (prefs.hasOwnGear(sport)) prefs.gearFor(sport) else emptyMap()
        val out = JSONArray()
        for (f in Gear.fieldsFor(sport)) {
            val list = if (f.key == "angle") f.values else prefs.ownGear(sport, f.key)
            out.put(
                JSONObject().put("key", f.key).put("label", if (f.key == "board") "보드" else f.label).put("unit", f.unit)
                    .put("own", JSONArray(list)).put("cur", cur[f.key].orEmpty()).put("ex", OwnGear.example(f.key, sport))
            )
        }
        return JSONObject().put("fields", out)
    }

    /** 공지 그림 한 장(base64). 한 번 받은 그림은 폰에 두고 다시 받지 않는다. 그림을 바꾸면 번호가 달라진다 */
    private suspend fun noticePic(id: String, small: Boolean, own: Boolean): String? = withContext(Dispatchers.IO) {
        if (!Regex("[0-9a-f-]{36}").matches(id)) return@withContext null
        val dir = java.io.File(a.cacheDir, "notice").apply { mkdirs() }
        val f = java.io.File(dir, if (small) "$id.s" else id)
        try {
            if (f.length() > 0) return@withContext f.readText()
        } catch (_: Exception) {
        }
        val b = JSONObject().put("p_id", id).put("p_small", small)
        val t = (if (own) Cloud.look(a, "notice_pic", b).opt("data") else Cloud.open("notice_pic", b)?.let { org.json.JSONTokener(it).nextValue() }) as? String ?: return@withContext null
        try {
            val tmp = java.io.File(dir, f.name + ".tmp")
            tmp.writeText(t)
            tmp.renameTo(f)
            // 오래된 것부터 지워 20MB 를 넘지 않게
            var sum = 0L
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { sum += it.length(); if (sum > 20_000_000) it.delete() }
        } catch (_: Exception) {
        }
        t
    }

    private companion object {
        val OPEN = setOf("live_now", "ranking", "club_ranking", "places_extra", "sub_clubs", "faces", "avatars", "photos_get", "rider_profile", "notices", "notice_pics", "club_card")
        val LOOK = setOf("my_look", "save_look", "save_avatar", "save_photo", "photos_get", "report_look", "my_club", "ask_chief", "drop_chief", "save_club", "save_emblem", "report_club",
            "admin_home", "admin_chief", "admin_club", "admin_notices", "admin_notice_save", "admin_notice_delete", "admin_pic_add")
    }
}
