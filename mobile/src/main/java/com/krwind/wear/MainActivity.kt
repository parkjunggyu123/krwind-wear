package com.krwind.wear

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.webkit.WebViewAssetLoader
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.net.CloudPrefs
import com.krwind.wear.net.Cloud
import com.krwind.wear.phone.Alerts
import com.krwind.wear.phone.Bridge
import com.krwind.wear.phone.PhoneRecordingService
import com.krwind.wear.phone.PhoneStore
import com.krwind.wear.phone.Photos
import com.krwind.wear.phone.WatchInbox
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** 윈드로그 폰 앱. 화면은 assets/www 에 있고, GPS 기록 · 저장 · 서버는 Kotlin 이 맡는다. */
class MainActivity : ComponentActivity() {

    private lateinit var web: WebView
    private var asking: CompletableDeferred<Boolean>? = null

    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asking?.complete(hasFineLocation())
    }

    private var askingAlert: CompletableDeferred<Unit>? = null
    private val askAlert = registerForActivityResult(ActivityResultContracts.RequestPermission()) { askingAlert?.complete(Unit) }

    /** 알림을 켤 때만 묻는다. 허락했으면 true */
    suspend fun allowAlerts(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askingAlert?.complete(Unit)
            val d = CompletableDeferred<Unit>()
            askingAlert = d
            withContext(Dispatchers.Main) { askAlert.launch(Manifest.permission.POST_NOTIFICATIONS) }
            d.await()
        }
        return Alerts.allowed(this)
    }

    /** 폰 설정의 윈드로그 알림 화면 */
    fun alertSettings() = runOnUiThread {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
        } catch (_: Exception) {
        }
    }

    /** 알림을 눌러서 켰으면 화면이 준비된 뒤에 열 곳 */
    @Volatile private var where: String? = null
    fun takeOpen(): String? = where.also { where = null }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val w = intent.getStringExtra("open") ?: return
        js("window.WL&&WL.open(${JSONObject.quote(w.take(100))})")
    }

    override fun onStart() {
        super.onStart()
        front = true
        Alerts.opened(this)
    }

    override fun onStop() {
        front = false
        super.onStop()
    }

    private val pickBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) lifecycleScope.launch(Dispatchers.IO) {
            val ok = try {
                contentResolver.openOutputStream(uri)!!.use { PhoneStore.backup(this@MainActivity, it) }
                true
            } catch (_: Exception) {
                false
            }
            js("WL.toast(${JSONObject.quote(if (ok) "기록을 파일로 저장했어요" else "저장하지 못했어요")})")
        }
    }

    private val pickRestore = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch(Dispatchers.IO) {
            val n = try {
                contentResolver.openInputStream(uri)!!.use { PhoneStore.restore(this@MainActivity, it) }
            } catch (_: Exception) {
                -1
            }
            js("WL.restored($n)")
        }
    }

    private var picking: CompletableDeferred<Uri?>? = null
    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { picking?.complete(it) }

    /** 프로필 사진 고르기. 작게 줄이고 새로 그린 그림만 화면에 준다. 원본과 숨은 정보(찍은 위치)는 넘기지 않는다 */
    suspend fun pickPhoto(long: Boolean = false): JSONObject {
        picking?.complete(null)
        val d = CompletableDeferred<Uri?>()
        picking = d
        withContext(Dispatchers.Main) { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        return readPhoto(d.await() ?: return JSONObject(), long)
    }

    /** [long] = 공지 그림. 너비 1080 까지, 길이는 4000 까지 */
    fun readPhoto(uri: Uri, long: Boolean = false): JSONObject {
        return try {
            val bytes = java.io.ByteArrayOutputStream()
            (if (long) Photos.wide(contentResolver, uri, 1080, 4000) else Photos.small(contentResolver, uri, 1280)).compress(Bitmap.CompressFormat.JPEG, if (long) 94 else 88, bytes)
            JSONObject().put("img", Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP))
        } catch (e: Throwable) {
            android.util.Log.w("WindLog", "photo: $e")
            JSONObject().put("error", "이 사진은 열 수 없어요. 다른 사진으로 해 주세요")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PhoneStore.setup()
        PhoneStore.loadExtra(this)
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) where = intent.getStringExtra("open")?.take(100)
        Alerts.plan(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .addPathHandler("/res/", WebViewAssetLoader.ResourcesPathHandler(this))
            .build()
        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#eef1f5"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.textZoom = 100
            // 지도 서버가 어느 앱인지 알 수 있게
            settings.userAgentString = settings.userAgentString + " WindLog/" + BuildConfig.VERSION_NAME
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    loader.shouldInterceptRequest(request.url)

                // 앱 화면 말고는 이 안에서 열지 않는다
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.host == HOST) return false
                    if (request.url.scheme == "https") try {
                        startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    } catch (_: Exception) {
                    }
                    return true
                }
            }
            addJavascriptInterface(Bridge(this@MainActivity, lifecycleScope), "Native")
        }
        setContentView(web)
        ViewCompat.setOnApplyWindowInsetsListener(web) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(0, 0, 0, 0)
            (v.layoutParams as android.view.ViewGroup.MarginLayoutParams).setMargins(b.left, b.top, b.right, b.bottom)
            v.requestLayout()
            WindowInsetsCompat.CONSUMED
        }
        window.decorView.setBackgroundColor(Color.parseColor("#eef1f5"))
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = js("WL.back()")
        })

        lifecycleScope.launch {
            // 저장되지 못하고 끊긴 기록 되살리기 → 그다음 화면을 연다
            withContext(Dispatchers.IO) { SessionStorage.recoverInterrupted(this@MainActivity) }
            web.loadUrl("https://$HOST/assets/www/index.html")
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { WatchInbox.count.collect { js("window.WL&&WL.synced($it)") } }
                launch(Dispatchers.IO) { WatchInbox.collect(this@MainActivity) }
                PhoneRecordingService.live.collect { js("window.WL&&WL.live($it)") }
            }
        }
        if (CloudPrefs(this).sharing) Cloud.wake(this)
        lifecycleScope.launch(Dispatchers.IO) {
            val app = applicationContext
            // 자른 기록은 저장된 10초 최고가 자르기 전 값이라 채우지 않는다. 워치에서 온 것은 워치가 채운다
            Cloud.fillSpeeds(app, SessionStorage.loadIndex(app).filter { PhoneStore.meta(app, it.id).let { m -> !m.has("trim") && !m.has("watch") } })
        }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    fun js(code: String) {
        runOnUiThread { if (!isDestroyed) web.evaluateJavascript(code, null) }
    }

    private fun hasFineLocation() = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 기록 시작. 처음이면 위치 권한을 묻는다. 안 되면 화면에 보여 줄 말 */
    suspend fun startRecording(sport: String): JSONObject {
        if (!hasFineLocation()) {
            val d = CompletableDeferred<Boolean>()
            asking = d
            val list = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
            withContext(Dispatchers.Main) { askLocation.launch(list.toTypedArray()) }
            if (!d.await()) return JSONObject().put("error", "위치를 '정확한 위치'로 허용해야 기록할 수 있어요")
        }
        val lm = getSystemService(android.location.LocationManager::class.java)
        if (lm != null && !lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) return JSONObject().put("error", "폰의 위치(GPS)를 켜 주세요")
        withContext(Dispatchers.Main) { PhoneRecordingService.send(this@MainActivity, PhoneRecordingService.START, sport) }
        return JSONObject()
    }

    fun shareGpx(id: String) {
        val s = SessionStorage.loadIndex(this).firstOrNull { it.id == id } ?: return
        val out = File(File(cacheDir, "share").apply { mkdirs() }, s.gpxFileName)
        File(SessionStorage.dir(this), s.gpxFileName).copyTo(out, overwrite = true)
        send(out, "application/gpx+xml")
    }

    fun shareImage(png: String) {
        val out = File(File(cacheDir, "share").apply { mkdirs() }, "windlog.png")
        out.writeBytes(Base64.decode(png, Base64.DEFAULT))
        send(out, "image/png")
    }

    private fun send(f: File, type: String) {
        val uri: Uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        val i = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("", uri)
        runOnUiThread { startActivity(Intent.createChooser(i, null)) }
    }

    fun shareText(text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runOnUiThread { startActivity(Intent.createChooser(i, null)) }
    }

    /** 카카오톡을 바로 연다. 카카오톡이 없으면 보낼 앱을 고르게 한다 */
    fun shareKakao(text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage("com.kakao.talk")
        runOnUiThread {
            try {
                startActivity(i)
            } catch (_: Exception) {
                startActivity(Intent.createChooser(i.setPackage(null), null))
            }
        }
    }

    fun saveBackup() {
        val day = java.time.LocalDate.now().toString()
        runOnUiThread { pickBackup.launch("windlog-$day.zip") }
    }

    fun openBackup() {
        runOnUiThread { pickRestore.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }
    }

    companion object {
        /** 앱 화면이 보이는 중 */
        @Volatile var front = false
        private const val HOST = "appassets.androidplatform.net"
    }
}
