package com.krwind.wear.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Sport
import com.krwind.wear.service.LiveState
import com.krwind.wear.service.startKrWindRecording
import com.krwind.wear.util.Format
import java.util.Locale

fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun gpsQuality(accM: Float): String = when {
    accM <= 12f -> "수신 양호"
    accM <= 25f -> "조금만 기다려 주세요"
    else -> "하늘이 트인 곳으로"
}

/**
 * 2) GPS 준비 화면 — FusedLocationProviderClient 실시간 정확도(m)를 보여 주고,
 *    준비되면 GO 버튼으로 기록(Foreground Service)을 시작한다.
 */
@Composable
fun GpsReadyScreen(
    sport: Sport,
    prefs: AppPrefs,
    live: LiveState,
    onBack: () -> Unit,
    onGo: () -> Unit,
    onResumeRecording: () -> Unit
) {
    val context = LocalContext.current
    val unit = prefs.unit

    var hasLocationPerm by remember { mutableStateOf(hasLocationPermission(context)) }
    var accM by remember { mutableStateOf<Float?>(null) }
    var ready by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var pendingStart by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    // 알림 권한(Android 13+) — 거부해도 기록은 시작한다
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        context.startKrWindRecording(sport.key)
        onGo()
    }

    // 위치 권한
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        hasLocationPerm = hasLocationPermission(context)
        if (pendingStart) {
            pendingStart = false
            if (hasLocationPerm) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startKrWindRecording(sport.key)
                    onGo()
                }
            } else {
                errorMsg = "위치 권한이 거부되었습니다"
            }
        }
    }

    fun beginRecordingWithChecks() {
        errorMsg = ""
        if (!hasLocationPermission(context)) {
            pendingStart = true
            permLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        context.startKrWindRecording(sport.key)
        onGo()
    }

    // 화면에 들어오면 위치 권한을 한 번 요청
    LaunchedEffect(Unit) {
        hasLocationPerm = hasLocationPermission(context)
        if (!hasLocationPerm && !live.recording) {
            permLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    // 실시간 GPS 정확도 구독 (기록 중이 아닐 때만)
    DisposableEffect(hasLocationPerm, live.recording) {
        if (!hasLocationPerm || live.recording) {
            return@DisposableEffect onDispose { }
        }
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .setMaxUpdateDelayMillis(2000L)
            .setWaitForAccurateLocation(false)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                if (loc.hasAccuracy()) {
                    accM = loc.accuracy
                    ready = loc.accuracy <= 12f
                }
            }
        }
        try {
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        onDispose {
            try {
                fused.removeLocationUpdates(callback)
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black),
        contentAlignment = Alignment.Center
    ) {
        if (live.recording) {
            // 이미 기록 중 — 기록 화면으로 돌아가기
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 22.dp)
            ) {
                SportIcon(sport, 36.dp)
                Spacer(Modifier.height(4.dp))
                WText(sport.koreanName, color = KW.Text, size = 12.sp, weight = FontWeight.ExtraBold)
                WText("● 기록 중", color = KW.Red, size = 11.sp, weight = FontWeight.Black)
                Spacer(Modifier.height(8.dp))
                SmallPill(
                    "기록 화면 열기",
                    background = KW.Teal,
                    borderColor = KW.Teal,
                    textColor = KW.Ink,
                    textSize = 11.sp,
                    onClick = onResumeRecording
                )
                Spacer(Modifier.height(6.dp))
                SmallPill("‹ 종목", onClick = onBack)
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 22.dp)
            ) {
                SportIcon(sport, 36.dp)
                Spacer(Modifier.height(3.dp))
                WText(sport.koreanName, color = KW.Text, size = 12.5.sp, weight = FontWeight.ExtraBold)

                val statusText = when {
                    !hasLocationPerm -> "위치 권한 필요"
                    ready -> "GPS 준비 완료 ✓"
                    else -> "GPS 수신 중…"
                }
                WText(
                    statusText,
                    color = if (ready) KW.Teal else KW.TextDim,
                    size = 10.sp,
                    weight = FontWeight.Bold
                )

                val detailText = when {
                    errorMsg.isNotBlank() -> errorMsg
                    !hasLocationPerm -> "GO 를 누르면 권한을 요청합니다"
                    accM != null -> String.format(Locale.US, "정확도 ±%.0f m · ", accM ?: 0f) + gpsQuality(accM ?: 0f)
                    else -> "정확도 측정 중"
                }
                WText(
                    detailText,
                    color = if (errorMsg.isNotBlank()) KW.Red else if (ready) KW.TealAlt else KW.TextDim,
                    size = 8.5.sp,
                    weight = FontWeight.Bold
                )

                Spacer(Modifier.height(5.dp))
                GoButton(enabled = hasLocationPerm, onClick = { beginRecordingWithChecks() })
                Spacer(Modifier.height(3.dp))

                val pb = prefs.getPb(sport.key)
                if (pb > 0f) {
                    WText(
                        "PB " + Format.speedText(pb, unit) + " " + Format.unitLabel(unit),
                        color = KW.Amber,
                        size = 8.5.sp,
                        weight = FontWeight.Bold
                    )
                } else {
                    WText("PB 없음 · 첫 기록", color = KW.TextDim, size = 8.5.sp, weight = FontWeight.Bold)
                }

                Spacer(Modifier.height(5.dp))
                if (!hasLocationPerm) {
                    SmallPill(
                        "권한 허용",
                        background = KW.Surface,
                        borderColor = KW.Teal,
                        textColor = KW.Teal,
                        textSize = 9.sp,
                        onClick = {
                            pendingStart = false
                            permLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                            )
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                }
                SmallPill("‹ 종목", textSize = 9.sp, onClick = onBack)
            }
        }
    }
}

@Composable
private fun GoButton(enabled: Boolean, onClick: () -> Unit) {
    val bg = if (enabled) {
        Brush.verticalGradient(listOf(KW.Teal, KW.TealAlt))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF1B3A44), Color(0xFF142A33)))
    }
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        WText(
            "GO",
            color = if (enabled) KW.Ink else KW.TextDim,
            size = 21.sp,
            weight = FontWeight.Black,
            letterSpacing = 1.sp
        )
    }
}
