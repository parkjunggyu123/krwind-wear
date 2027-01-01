package com.krwind.wear.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.BatteryManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.krwind.wear.MainActivity
import com.krwind.wear.R
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.BatteryUse
import com.krwind.wear.data.Gear
import com.krwind.wear.data.GearLog
import com.krwind.wear.data.GearPart
import com.krwind.wear.data.Places
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.data.Sports
import com.krwind.wear.gps.BuzzEvent
import com.krwind.wear.gps.LiveSessionTracker
import com.krwind.wear.gps.LocationFeed
import com.krwind.wear.net.Cloud
import com.krwind.wear.net.CloudPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

/**
 * 폰만으로 기록하는 서비스. 화면이 꺼져도 GPS 를 계속 받는다.
 * GPS 다듬기 · 속도 계산 · 저장 · 서버 알림은 워치와 똑같은 코드(shared)를 쓴다.
 */
class PhoneRecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var prefs: AppPrefs
    private lateinit var feed: LocationFeed
    private var wakeLock: PowerManager.WakeLock? = null
    /** 쓰는 장비. 타는 중에 바꾸면 칸이 늘어난다 */
    @Volatile private var usedGear: List<GearPart> = emptyList()

    @Volatile private var tracker: LiveSessionTracker? = null
    @Volatile private var spot: String? = null
    @Volatile private var first: Location? = null
    @Volatile private var saved = 0
    private var startMs = 0L
    private val batteryLog = java.util.Collections.synchronizedList(ArrayList<Pair<Long, Int>>())
    private var batteryStartMs = 0L
    @Volatile private var batteryCharged = false
    @Volatile private var buzz: BuzzEvent? = null
    @Volatile private var buzzSeq = 0L

    // 끝내기를 잊었는지: 마지막으로 자리를 옮긴 때와 그 자리
    @Volatile private var stillAt: Location? = null
    @Volatile private var stillSince = 0L
    /** 이번에 멈춘 뒤로 알렸거나 「계속 탈래요」를 눌렀다. 다시 움직이면 풀린다 */
    @Volatile private var told = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        feed = LocationFeed(this, ::onFix)
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, "기록 중 표시", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> begin(intent.getStringExtra("sport"))
            PAUSE -> tracker?.let { if (!it.paused) it.pause(); push() }
            RESUME -> tracker?.let { if (it.paused) it.resume(); push() }
            STOP -> finish()
            KEEP -> { told = true; Alerts.cancel(this, "forgot", Alerts.FORGOT_ID); if (tracker == null) stopSelf() }
            GEAR -> changeGear(intent.getStringExtra("gear"))
            else -> if (tracker == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun begin(sportKey: String?) {
        if (tracker != null) return
        val sp = Sports.byKey(sportKey)
        try {
            ServiceCompat.startForeground(this, NOTIF, notification(sp.koreanName, "GPS 찾는 중"), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (_: Exception) {
            live.value = JSONObject().put("error", "위치 권한을 확인해 주세요")
            stopSelf()
            return
        }
        // 등록한 내 장비가 있을 때만 적는다 (안 쓴 장비를 지어내지 않는다)
        val tr = LiveSessionTracker(sp.key, sp.koreanName, prefs.getPb(sp.key), prefs.buzzMinKts, prefs.autoTrimNote)
        startMs = System.currentTimeMillis()
        usedGear = listOf(GearPart(startMs, if (prefs.hasOwnGear(sp.key)) prefs.gearFor(sp.key).filterValues { it.isNotEmpty() } else emptyMap()))
        spot = null
        first = null
        saved = 0
        stillAt = null
        stillSince = SystemClock.elapsedRealtime()
        told = false
        prefs.lastSport = sp.key
        batteryLog.clear()
        batteryStartMs = SystemClock.elapsedRealtime()
        batteryCharged = false
        sampleBattery()
        buzz = null
        buzzSeq = 0L
        SessionStorage.activeId = tr.sessionId
        tracker = tr
        wakeLock = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WindLog:recording")?.apply {
            setReferenceCounted(false)
            acquire(12L * 60L * 60L * 1000L)
        }
        try {
            feed.start()
        } catch (_: SecurityException) {
        }
        push()
        scope.launch {
            var n = 0
            while (tracker === tr) {
                delay(1000L)
                if (tracker !== tr) break
                push()
                if (++n % 5 == 0) getSystemService(NotificationManager::class.java)?.notify(NOTIF, notification(sp.koreanName, line(tr)))
                if (n % 10 == 0) checkStill(tr)
                if (n % 30 == 0) {
                    sampleBattery()
                    checkpoint(tr)
                }
            }
        }
        // 첫 위치를 기다렸다가: 스팟 이름을 찾고, 입수 중을 한 번 알리고, 그날 예보를 저장한다
        scope.launch {
            var waited = 0
            while (first == null && waited++ < 90 && tracker === tr) delay(1000L)
            if (tracker !== tr) return@launch
            PhoneStore.put(applicationContext, tr.sessionId, "spot" to spot)
            if (CloudPrefs(applicationContext).sharing) Cloud.started(applicationContext, tr.sessionId, sp.key, startMs, spot)
            forecast(tr.sessionId)
        }
    }

    private fun forecast(id: String): Boolean =
        PhoneStore.saveForecast(applicationContext, id, startMs, spot, first?.latitude, first?.longitude)

    private fun onFix(l: Location) {
        val tr = tracker ?: return
        if (first == null) {
            spot = Places.nearest(l.latitude, l.longitude, tr.sportKey)
            first = l
        }
        // GPS 가 제자리에서 흔들리는 것은 움직인 것으로 보지 않는다
        val at = stillAt
        if (at == null || at.distanceTo(l) > maxOf(60f, l.accuracy * 2)) {
            stillAt = l
            stillSince = SystemClock.elapsedRealtime()
            if (told) {
                told = false
                Alerts.cancel(this, "forgot", Alerts.FORGOT_ID)
            }
        }
        if (!tr.paused) tr.onLocation(l).forEach(::onBuzz)
    }

    private fun checkStill(tr: LiveSessionTracker) {
        if (told || SystemClock.elapsedRealtime() - stillSince < Alerts.stillMs(this) || !Alerts.on(this, "stop")) return
        told = true
        fun act(a: String) = PendingIntent.getService(this, a.hashCode(), Intent(this, PhoneRecordingService::class.java).setAction(a), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        Alerts.post(
            this, Alerts.FORGOT, "forgot", Alerts.FORGOT_ID, "⏱️ 아직 기록 중이에요", if (tr.paused) "잠깐 멈춘 지 오래됐어요. 기록을 끝낼까요?" else "30분 동안 안 움직였어요. 기록을 끝낼까요?",
            Alerts.open(this, "home"), listOf("끝내기" to act(STOP), "계속 탈래요" to act(KEEP))
        )
    }

    /** 워치처럼 새 최고 속도를 진동과 글자로 알린다 */
    private fun onBuzz(b: BuzzEvent) {
        buzz = b
        buzzSeq = SystemClock.elapsedRealtime()
        if (!prefs.buzzOn) return
        try {
            @Suppress("DEPRECATION")
            val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            val on = prefs.buzzDurationMs.toLong()
            val times = LongArray(prefs.buzzCount * 2) { if (it == 0) 0L else if (it % 2 == 0) 160L else on }
            v.vibrate(VibrationEffect.createWaveform(times, -1))
        } catch (_: Exception) {
        }
    }

    private fun sampleBattery() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (pct !in 1..100) return
        if (bm.isCharging) batteryCharged = true
        val sec = (SystemClock.elapsedRealtime() - batteryStartMs) / 1000L
        synchronized(batteryLog) { if (batteryLog.isEmpty() || batteryLog.last().second != pct) batteryLog.add(sec to pct) }
    }

    /** 요약에 장비와 배터리를 붙인다 */
    private fun SessionSummary.withGear(): SessionSummary {
        val log = synchronized(batteryLog) { batteryLog.toList() }
        val use = if (log.isEmpty()) null else BatteryUse(
            log.first().second, log.last().second, (SystemClock.elapsedRealtime() - batteryStartMs) / 1000L, batteryCharged, false, log
        )
        return copy(gear = usedGear.firstOrNull()?.gear?.ifEmpty { null }, battery = use, gearLog = usedGear.takeIf { it.size > 1 }.orEmpty())
    }

    /** 기록은 멈추지 않고 지금부터 새 장비로 적는다 */
    private fun changeGear(json: String?) {
        val tr = tracker ?: return
        val o = JSONObject(json ?: return)
        usedGear = GearLog.change(usedGear, System.currentTimeMillis(), Gear.KEYS.associateWith { o.optString(it, "") })
        push()
        scope.launch { if (tracker === tr) checkpoint(tr) }
    }

    @Synchronized
    private fun checkpoint(tr: LiveSessionTracker) {
        val fresh = tr.pointsSince(saved)
        if (SessionStorage.checkpoint(applicationContext, tr.buildSummary(final = false).withGear(), fresh)) saved += fresh.size
    }

    private fun finish() {
        val tr = tracker
        if (tr == null) {
            stopSelf()
            return
        }
        tracker = null
        feed.stop()
        Alerts.cancel(this, "forgot", Alerts.FORGOT_ID)
        live.value = JSONObject().put("saving", true)
        scope.launch {
            try {
                tr.finish()
            } catch (_: Exception) {
            }
            sampleBattery()
            val s = tr.buildSummary().withGear()
            val points = tr.snapshotPoints()
            var done = JSONObject()
            if (points.size < 2) {
                SessionStorage.clearCheckpoint(applicationContext, s.id)
                java.io.File(SessionStorage.dir(applicationContext), s.id + ".meta.json").delete()
                done.put("error", "GPS 기록이 없어 저장하지 않았어요")
                Cloud.removed(applicationContext, s.id, s.startTs)
            } else try {
                SessionStorage.save(applicationContext, s, points)
                SessionStorage.clearCheckpoint(applicationContext, s.id)
                if (!s.trimSuggested && s.maxKts > prefs.getPb(s.sportKey)) prefs.setPb(s.sportKey, s.maxKts)
                Cloud.finished(applicationContext, s, System.currentTimeMillis(), spot)
                done.put("savedId", s.id)
            } catch (_: Exception) {
                done = JSONObject().put("error", "저장 공간을 비우고 앱을 다시 열면 복구해요")
            }
            SessionStorage.activeId = null
            live.value = done
            if (done.has("savedId") && !PhoneStore.meta(applicationContext, s.id).has("fc")) forecast(s.id)
            release()
            ServiceCompat.stopForeground(this@PhoneRecordingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun release() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        // 시스템이 내린 경우: 지금까지를 남겨 두면 다음에 앱을 열 때 되살린다
        tracker?.let {
            tracker = null
            checkpoint(it)
            SessionStorage.activeId = null
            live.value = JSONObject()
        }
        feed.stop()
        release()
        scope.cancel()
        super.onDestroy()
    }

    private fun push() {
        val tr = tracker ?: return
        val s = tr.snapshot()
        val b = s.best
        val z = buzz
        live.value = JSONObject().put("on", true).put("paused", tr.paused).put("sport", tr.sportKey).put("kts", s.speedKts.toDouble())
            .put("max", s.maxKts.toDouble()).put("avg", s.avgKts.toDouble()).put("m", s.distM).put("sec", s.elapsedSec)
            .put("foil", s.foilPct).put("lost", s.gpsLost).put("fix", first != null).put("acc", s.gpsAccM.toDouble())
            .put("waves", s.waves).put("pace", s.paceSecPerKm?.toDouble() ?: 0.0).put("spot", spot ?: "").put("pb", tr.pbAtStartKts.toDouble())
            .put("hdg", num(s.headingDeg)).put("apace", num(s.avgPaceSecPerKm)).put("mpace", num(s.movingPaceSecPerKm)).put("bpace", num(s.bestPaceSecPerKm))
            .put("lwave", s.longestWaveM).put("surf", s.surfSec).put("wave", s.inWave)
            .put("b2", num(b.best2sKts)).put("b5", num(b.best5sKts)).put("b10", num(b.best10sKts)).put("b20", num(b.best20sKts))
            .put("b100", num(b.best100mKts)).put("b500", num(b.best500mKts)).put("batt", synchronized(batteryLog) { batteryLog.lastOrNull()?.second } ?: 0)
            .put("gear", JSONObject(usedGear.lastOrNull()?.gear ?: emptyMap<String, String>()))
            .put("bz", buzzSeq).put("bzPb", z?.isPb ?: false).put("bzKts", (z?.kts ?: 0f).toDouble())
    }

    /** 아직 없는 값은 넣지 않는다 (put 에 null 을 주면 그 항목이 빠진다) */
    private fun num(v: Float?): Double? = v?.takeIf { it.isFinite() }?.toDouble()

    private fun line(tr: LiveSessionTracker): String {
        val s = tr.snapshot()
        val kmh = prefs.unit == "kmh"
        val t = String.format(Locale.US, "%d:%02d:%02d", s.elapsedSec / 3600, s.elapsedSec / 60 % 60, s.elapsedSec % 60)
        return when {
            tr.paused -> "잠깐 멈춤 · $t"
            s.gpsLost -> "GPS 찾는 중 · $t"
            else -> String.format(Locale.US, "%.1f %s · %.2f km · %s", if (kmh) s.speedKts * 1.852f else s.speedKts, if (kmh) "km/h" else "kts", s.distM / 1000.0, t)
        }
    }

    private fun notification(title: String, text: String): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_krwind)
        .setContentTitle("윈드로그 · $title")
        .setContentText(text)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
        .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .build()

    companion object {
        const val START = "com.krwind.wear.phone.START"
        const val PAUSE = "com.krwind.wear.phone.PAUSE"
        const val RESUME = "com.krwind.wear.phone.RESUME"
        const val STOP = "com.krwind.wear.phone.STOP"
        const val KEEP = "com.krwind.wear.phone.KEEP"
        const val GEAR = "com.krwind.wear.phone.GEAR"
        private const val CHANNEL = "windlog_recording"
        private const val NOTIF = 4301

        /** 화면에 보여 줄 지금 상태 */
        val live = MutableStateFlow(JSONObject())

        fun send(context: Context, action: String, sport: String? = null, gear: String? = null) {
            val i = Intent(context, PhoneRecordingService::class.java).setAction(action).putExtra("sport", sport).putExtra("gear", gear)
            if (action == START) androidx.core.content.ContextCompat.startForegroundService(context, i) else context.startService(i)
        }
    }
}
