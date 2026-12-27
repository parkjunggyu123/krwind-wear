package com.krwind.wear.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.krwind.wear.MainActivity
import com.krwind.wear.R
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.Sport
import com.krwind.wear.data.Sports
import com.krwind.wear.gps.BuzzEvent
import com.krwind.wear.gps.LiveSessionTracker
import com.krwind.wear.util.Buzz
import com.krwind.wear.util.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

// 서비스 명령(Intent action) · extras · 알림 상수 — 파일 최상위에 두어 어느 화면에서도 import 로 바로 쓴다.
const val ACTION_START = "com.krwind.wear.action.START"
const val ACTION_PAUSE = "com.krwind.wear.action.PAUSE"
const val ACTION_RESUME = "com.krwind.wear.action.RESUME"
const val ACTION_STOP = "com.krwind.wear.action.STOP"
const val EXTRA_SPORT_KEY = "sportKey"
const val EXTRA_OPEN_RECORDING = "openRecording"
const val CHANNEL_ID = "krwind_recording"
const val NOTIF_ID = 4201

/**
 * 실제 GPS 기록용 Foreground Service (foregroundServiceType="location").
 *  - 화면이 꺼지거나 워치를 잠가도(워터락) FusedLocationProviderClient 업데이트가 계속 들어오도록 유지
 *  - 상단 알림에 현재 속도 · 경과 시간을 표시
 *  - 진동 알림(최고 · PB), 심박(설정 ON 일 때만), 종료 시 GPX + index.json 저장
 */
class RecordingForegroundService : Service(), SensorEventListener {

    private lateinit var prefs: AppPrefs
    private lateinit var fused: FusedLocationProviderClient
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var tracker: LiveSessionTracker? = null
    private var sport: Sport? = null
    private var tickerJob: Job? = null
    private var recording = false

    private var hrSensor: Sensor? = null
    private var hrRegistered = false

    // 패들 종목(SUP · Kayak · Surfski · Rowing) 스트로크 감지용 — 패들 종목일 때만 등록한다(배터리)
    private var accelSensor: Sensor? = null
    private var gyroSensor: Sensor? = null
    private var motionRegistered = false

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        fused = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording(intent.getStringExtra(EXTRA_SPORT_KEY))
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopAndSave()
            else -> if (!recording) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopLocationUpdates()
        stopHeartRate()
        stopMotion()
        tickerJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ start / stop

    private fun startRecording(sportKey: String?) {
        if (recording) return
        val sp = Sports.byKey(sportKey ?: prefs.lastSport)
        sport = sp
        val pbAtStart = prefs.getPb(sp.key)
        tracker = LiveSessionTracker(
            sportKey = sp.key,
            sportName = sp.koreanName,
            pbAtStartKts = pbAtStart,
            buzzMinKts = prefs.buzzMinKts,
            autoTrimNote = prefs.autoTrimNote
        )
        recording = true
        prefs.lastSport = sp.key

        val notif = buildNotification(getString(R.string.app_name) + " · " + sp.koreanName, "GPS 수신 중…")
        try {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (_: Exception) {
            // 위치 권한이 없거나 백그라운드 시작 제한에 걸린 경우 → 기록 시작 실패
            recording = false
            tracker = null
            RecordingStateHolder.update { it.copy(recording = false, lastError = "기록을 시작할 수 없습니다. 위치 권한을 확인하세요.") }
            stopSelf()
            return
        }

        RecordingStateHolder.set(
            LiveState(
                recording = true,
                sportKey = sp.key,
                pbBeforeKts = pbAtStart,
                pbKts = pbAtStart
            )
        )
        startLocationUpdates()
        startTicker()
        startHeartRateIfEnabled()
        startMotionIfPaddle(sp)
    }

    private fun pauseRecording() {
        val tr = tracker ?: return
        if (!recording || tr.paused) return
        tr.pause()
        RecordingStateHolder.update { it.copy(paused = true, speedKts = 0f) }
        updateNotification()
    }

    private fun resumeRecording() {
        val tr = tracker ?: return
        if (!recording || !tr.paused) return
        tr.resume()
        RecordingStateHolder.update { it.copy(paused = false) }
        updateNotification()
    }

    private fun stopAndSave() {
        val tr = tracker
        val sp = sport
        if (!recording || tr == null || sp == null) {
            recording = false
            tracker = null
            RecordingStateHolder.reset()
            stopSelfSafely()
            return
        }
        recording = false
        stopLocationUpdates()
        stopHeartRate()
        stopMotion()
        tickerJob?.cancel()

        // 보류 중이던 마지막 포인트 확정
        try {
            tr.finish()
        } catch (_: Exception) {
        }

        val summary = tr.buildSummary()
        val points = tr.snapshotPoints()
        tracker = null

        var saved = false
        try {
            SessionStorage.save(this, summary, points)
            saved = true
            if (summary.maxKts > prefs.getPb(sp.key)) prefs.setPb(sp.key, summary.maxKts)
        } catch (_: Exception) {
            saved = false
        }

        val msg = if (saved) {
            "저장 완료 · 최고 " + Format.speedText(summary.maxKts, prefs.unit) + " " + Format.unitLabel(prefs.unit)
        } else {
            "저장 실패 (저장 공간을 확인하세요)"
        }
        RecordingStateHolder.set(
            LiveState(
                recording = false,
                sportKey = sp.key,
                pbBeforeKts = prefs.getPb(sp.key),
                pbKts = prefs.getPb(sp.key),
                savedSessionId = if (saved) summary.id else null,
                savedMessage = msg
            )
        )
        stopSelfSafely()
    }

    private fun stopSelfSafely() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    // ------------------------------------------------------------------ location

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMaxUpdateDelayMillis(2000L)
            .setWaitForAccurateLocation(false)
            .build()
        try {
            fused.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            RecordingStateHolder.update { it.copy(lastError = "위치 권한 없음 — 워치 설정에서 위치를 허용하세요") }
        } catch (_: Exception) {
        }
    }

    private fun stopLocationUpdates() {
        try {
            fused.removeLocationUpdates(locationCallback)
        } catch (_: Exception) {
        }
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val tr = tracker ?: return
            if (!recording) return
            for (location in result.locations) {
                if (tr.paused) continue
                val buzzes = tr.onLocation(location)
                for (b in buzzes) onBuzz(b)
            }
            publishLive()
        }
    }

    // ------------------------------------------------------------------ ticker · UI state

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var n = 0
            while (isActive && recording) {
                publishLive()
                if (n % 20 == 0) updateNotification()   // 250ms × 20 = 5초마다 알림 갱신
                n++
                delay(250L)
            }
        }
    }

    private fun publishLive() {
        val tr = tracker ?: return
        val snap = tr.snapshot()
        val pbNow = maxOf(tr.pbAtStartKts, snap.maxKts)
        RecordingStateHolder.update { cur ->
            cur.copy(
                recording = true,
                paused = tr.paused,
                sportKey = tr.sportKey,
                speedKts = snap.speedKts,
                maxKts = snap.maxKts,
                pbBeforeKts = tr.pbAtStartKts,
                pbKts = pbNow,
                avgKts = snap.avgKts,
                distM = snap.distM,
                elapsedSec = snap.elapsedSec,
                headingDeg = snap.headingDeg,
                foilPct = snap.foilPct,
                hrBpm = tr.hrBpm,
                best2s = snap.best.best2sKts,
                best5s = snap.best.best5sKts,
                best10s = snap.best.best10sKts,
                best20s = snap.best.best20sKts,
                best100m = snap.best.best100mKts,
                best500m = snap.best.best500mKts,
                gpsAccM = snap.gpsAccM,
                pointsCount = snap.pointsCount,
                strokes = snap.strokes,
                spm = snap.spm,
                avgSpm = snap.avgSpm,
                distPerStrokeM = snap.distPerStrokeM,
                paceSecPerKm = snap.paceSecPerKm ?: 0f,
                avgPaceSecPerKm = snap.avgPaceSecPerKm ?: 0f,
                movingPaceSecPerKm = snap.movingPaceSecPerKm ?: 0f,
                bestPaceSecPerKm = snap.bestPaceSecPerKm,
                movingKts = snap.movingKts,
                waves = snap.waves,
                longestWaveM = snap.longestWaveM,
                surfSec = snap.surfSec,
                inWave = snap.inWave,
                isPaddle = snap.isPaddle,
                isSurf = snap.isSurf
            )
        }
    }

    private fun onBuzz(b: BuzzEvent) {
        val seq = SystemClock.elapsedRealtime()
        val text = if (b.isPb) {
            String.format(Locale.US, "PB 갱신! %.1f kts", b.kts)
        } else {
            String.format(Locale.US, "새 최고! %.1f kts", b.kts)
        }
        RecordingStateHolder.update {
            it.copy(
                lastBuzzKts = b.kts,
                lastBuzzIsPb = b.isPb,
                lastBuzzSeq = seq,
                buzzText = text
            )
        }
        if (prefs.buzzOn) Buzz.vibrate(this, prefs)
    }

    // ------------------------------------------------------------------ heart rate (optional)

    private fun startHeartRateIfEnabled() {
        if (!prefs.hrOn) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BODY_SENSORS) != PackageManager.PERMISSION_GRANTED) return
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_HEART_RATE) ?: return
        hrSensor = sensor
        hrRegistered = try {
            sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        } catch (_: Exception) {
            false
        }
    }

    private fun stopHeartRate() {
        if (!hrRegistered) return
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        try {
            sm?.unregisterListener(this)
        } catch (_: Exception) {
        }
        hrRegistered = false
    }

    // ------------------------------------------------------------------ motion (paddle strokes)

    /** 패들 종목에서만 가속도계 · 자이로를 등록한다 (SENSOR_DELAY_GAME = 20 ms). */
    private fun startMotionIfPaddle(sp: Sport) {
        if (!Sports.isPaddle(sp.key)) return
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        accelSensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gyroSensor = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (accelSensor == null && gyroSensor == null) return
        try {
            accelSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            gyroSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            motionRegistered = true
        } catch (_: Exception) {
            motionRegistered = false
        }
    }

    private fun stopMotion() {
        if (!motionRegistered) return
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        try {
            accelSensor?.let { sm?.unregisterListener(this, it) }
            gyroSensor?.let { sm?.unregisterListener(this, it) }
        } catch (_: Exception) {
        }
        motionRegistered = false
        accelSensor = null
        gyroSensor = null
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val values = event.values ?: return
        when (event.sensor.type) {
            Sensor.TYPE_HEART_RATE -> {
                if (values.isEmpty()) return
                val v = values[0]
                if (v > 30f && v < 240f) {
                    val bpm = v.toInt()
                    tracker?.setHr(bpm)
                    RecordingStateHolder.update { it.copy(hrBpm = bpm) }
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (values.size < 3) return
                // SensorEvent.timestamp 는 ns 부팅 후 시간 — SystemClock.elapsedRealtime 과 같은 기준
                tracker?.onAccel(values[0], values[1], values[2], event.timestamp / 1_000_000L)
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (values.size < 3) return
                tracker?.onGyro(values[0], values[1], values[2], event.timestamp / 1_000_000L)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }

    // ------------------------------------------------------------------ notification

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "WindLog 기록 중 상태와 현재 속도를 표시합니다"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun updateNotification() {
        val st = RecordingStateHolder.state.value
        if (!st.recording) return
        val sp = sport?.koreanName ?: getString(R.string.app_name)
        val text = if (st.paused) {
            "일시정지 · " + Format.elapsed(st.elapsedSec)
        } else {
            Format.speedText(st.speedKts, prefs.unit) + " " + Format.unitLabel(prefs.unit) + " · " + Format.elapsed(st.elapsedSec)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        try {
            nm?.notify(NOTIF_ID, buildNotification(getString(R.string.app_name) + " · " + sp, text))
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_RECORDING, true)
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_krwind)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}

/** GPS 준비 화면의 GO 버튼 → Foreground Service 시작 */
fun Context.startKrWindRecording(sportKey: String) {
    val intent = Intent(this, RecordingForegroundService::class.java)
        .setAction(ACTION_START)
        .putExtra(EXTRA_SPORT_KEY, sportKey)
    ContextCompat.startForegroundService(this, intent)
}

/** 일시정지 · 재개 · 종료 버튼 → 이미 떠 있는 서비스로 명령 전달 */
fun Context.sendKrWindAction(action: String) {
    val intent = Intent(this, RecordingForegroundService::class.java).setAction(action)
    try {
        startService(intent)
    } catch (_: Exception) {
        // 앱이 백그라운드일 때 startService 가 막히면 무시 (서비스는 이미 foreground 상태)
    }
}
