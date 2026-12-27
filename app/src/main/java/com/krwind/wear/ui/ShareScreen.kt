package com.krwind.wear.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.share.GpxServer
import com.krwind.wear.share.SharedGpx
import com.krwind.wear.util.Format
import kotlinx.coroutines.delay
import java.io.File
import java.net.Inet4Address

private const val WIFI_WAIT_MS = 25_000
private const val AUTO_CLOSE_MS = 5 * 60_000L

/**
 * 기록을 폰으로 보내기 — 워치에 뜬 QR 을 폰 카메라로 비추면 폰 브라우저에서 GPX 를 받는다.
 * 폰에 따로 깔 앱도, PC · ADB 도 필요 없다. 두 기기가 같은 Wi-Fi 에 있어야 한다.
 */
@Composable
fun ShareScreen(picked: SessionSummary, all: List<SessionSummary>, unit: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var url by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(0) }
    var attempt by remember { mutableStateOf(0) }

    BackHandler { onClose() }

    // QR 을 비추는 동안 화면이 꺼지지 않게. 잊고 두어도 5분 뒤에는 저절로 닫힌다.
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(sent) {
        delay(AUTO_CLOSE_MS)
        onClose()
    }

    DisposableEffect(attempt) {
        url = null
        failed = false
        val dir = SessionStorage.dir(context)
        fun shared(s: SessionSummary) = SharedGpx(
            File(dir, s.gpxFileName),
            s.sportName + " · " + Format.dateTime(s.startTs) + " · " + Format.distText(s.distM, unit)
        )
        val link = WifiShare(context, shared(picked), all.filter { it.gpxFileName.isNotEmpty() }.map { shared(it) }) { event ->
            view.post {
                when (event) {
                    is WifiShare.Event.Ready -> {
                        failed = false
                        url = event.url
                    }
                    WifiShare.Event.NoWifi -> {
                        url = null
                        failed = true
                    }
                    WifiShare.Event.Downloaded -> sent++
                }
            }
        }
        link.start()
        onDispose { link.stop() }
    }

    val link = url
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (link != null) Color.White else KW.Black),
        contentAlignment = Alignment.Center
    ) {
        if (link != null) {
            val qr = remember(link) { qrBitmap(link).asImageBitmap() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WText(
                    if (sent > 0) "보냈어요 ✓" else "폰 카메라로 비추세요",
                    color = if (sent > 0) Color(0xFF0B7A6E) else KW.Ink,
                    size = 13.sp,
                    weight = FontWeight.Black
                )
                Image(
                    bitmap = qr,
                    contentDescription = "기록을 받을 주소 QR 코드",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(126.dp)
                )
                // 카메라가 안 될 때 폰 브라우저에 직접 칠 주소
                val typed = link.removePrefix("http://")
                WText(typed, color = KW.Ink, size = fitSp(typed, 118f, 12f), weight = FontWeight.Bold)
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 18.dp)
            ) {
                WText(
                    if (failed) "Wi-Fi가 필요해요" else "Wi-Fi 연결 중…",
                    color = if (failed) KW.Amber else KW.Teal,
                    size = 19.sp,
                    weight = FontWeight.Black
                )
                Spacer(Modifier.height(6.dp))
                WText(
                    if (failed) "워치 설정 → 연결 → Wi-Fi에서 폰과 같은 Wi-Fi에 연결하세요" else "폰도 같은 Wi-Fi에 연결해 주세요",
                    color = KW.TextMid,
                    size = 14.sp,
                    weight = FontWeight.Bold,
                    maxLines = 4
                )
                Spacer(Modifier.height(10.dp))
                if (failed) {
                    SmallPill("다시 시도", background = KW.Teal, borderColor = KW.Teal, textColor = KW.Ink) { attempt++ }
                    Spacer(Modifier.height(5.dp))
                }
                SmallPill("닫기", onClick = onClose)
            }
        }
    }
}

/** 주소 → QR 그림 (1칸 = 1픽셀, 화면에서 키워 그린다). 둘레에 흰 여백 2칸. */
private fun qrBitmap(text: String): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
    val px = IntArray(m.width * m.height) { i ->
        if (m.get(i % m.width, i / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}

/**
 * Wi-Fi 를 잡고 그 주소로만 [GpxServer] 를 연다.
 * 워치는 폰과 블루투스로 이어져 있으면 배터리를 아끼려고 Wi-Fi 를 꺼 두므로, 켜 달라고 요청해야 한다.
 */
private class WifiShare(
    context: Context,
    private val picked: SharedGpx,
    private val all: List<SharedGpx>,
    private val onEvent: (Event) -> Unit
) {
    sealed class Event {
        data class Ready(val url: String) : Event()
        object NoWifi : Event()
        object Downloaded : Event()
    }

    private val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var server: GpxServer? = null
    private var address: Inet4Address? = null
    private var stopped = false
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            val a = linkProperties.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress } ?: return
            open(a)
        }

        override fun onLost(network: Network) {
            closeServer()
            notifyIfActive(Event.NoWifi)
        }

        override fun onUnavailable() = notifyIfActive(Event.NoWifi)
    }

    fun start() {
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.requestNetwork(req, callback, WIFI_WAIT_MS)
            registered = true
        } catch (_: Exception) {
            notifyIfActive(Event.NoWifi)
        }
    }

    fun stop() {
        synchronized(this) { stopped = true }
        if (registered) {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
        closeServer()
    }

    private fun open(a: Inet4Address) {
        val url = synchronized(this) {
            if (stopped || a == address) return
            server?.close()
            val s = GpxServer(a, picked, all) { notifyIfActive(Event.Downloaded) }
            try {
                s.start()
            } catch (_: Exception) {
                server = null
                address = null
                null
            }?.let {
                server = s
                address = a
                s.url
            }
        }
        notifyIfActive(if (url != null) Event.Ready(url) else Event.NoWifi)
    }

    private fun closeServer() = synchronized(this) {
        server?.close()
        server = null
        address = null
    }

    private fun notifyIfActive(e: Event) {
        if (!synchronized(this) { stopped }) onEvent(e)
    }
}
