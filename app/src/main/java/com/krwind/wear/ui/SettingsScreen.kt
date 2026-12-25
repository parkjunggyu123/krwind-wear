package com.krwind.wear.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.util.Buzz
import com.krwind.wear.util.Format
import java.util.Locale

private data class SettingsSnapshot(
    val faceStyle: String,
    val unit: String,
    val hrOn: Boolean,
    val buzzOn: Boolean,
    val buzzStrength: Int,
    val buzzDurationMs: Int,
    val buzzCount: Int,
    val buzzMinKts: Float,
    val autoTrimNote: Boolean
)

private fun snapshotOf(p: AppPrefs) = SettingsSnapshot(
    faceStyle = p.faceStyle,
    unit = p.unit,
    hrOn = p.hrOn,
    buzzOn = p.buzzOn,
    buzzStrength = p.buzzStrength,
    buzzDurationMs = p.buzzDurationMs,
    buzzCount = p.buzzCount,
    buzzMinKts = p.buzzMinKts,
    autoTrimNote = p.autoTrimNote
)

private val FACE_OPTIONS = listOf("classic" to "클래식", "bigspeed" to "초대형 스피드", "pro" to "프로 데이터")
private val MIN_KTS_OPTIONS = listOf(5f, 8f, 10f, 12f, 15f)

/**
 * 5) 설정 화면 — SharedPreferences 에 저장되고, 행을 터치할 때마다 다음 값으로 순환한다.
 *    화면 스타일 · 단위(km/h↔kts) · 심박(기본 OFF) · 진동(켜기/세기/길이/횟수/최소속도/테스트) · 자동 트림 메모
 */
@Composable
fun SettingsScreen(prefs: AppPrefs, onChanged: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var rev by remember { mutableStateOf(0) }
    val s = remember(rev) { snapshotOf(prefs) }

    BackHandler { onBack() }

    fun bump() {
        rev++
        onChanged()
    }

    val hrPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) prefs.hrOn = true
        bump()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(),
            contentPadding = PaddingValues(top = 36.dp, bottom = 36.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WText("설정", color = KW.Teal, size = 11.sp, weight = FontWeight.Bold)
                    WText("항목을 터치해 바꿉니다 · 자동 저장", color = KW.TextDim, size = 8.sp, weight = FontWeight.Bold)
                }
            }

            item {
                SettingRow(
                    title = "화면 스타일",
                    value = FACE_OPTIONS.firstOrNull { it.first == s.faceStyle }?.second ?: "클래식",
                    note = "기록 화면 3종 (좌우 스와이프로 전환)",
                    onClick = {
                        val keys = FACE_OPTIONS.map { it.first }
                        val i = keys.indexOf(s.faceStyle)
                        prefs.faceStyle = keys[(i + 1) % keys.size]
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "속도 단위",
                    value = Format.unitLabel(s.unit),
                    note = "km/h ↔ kts · 거리도 km ↔ NM 로 바뀜",
                    onClick = {
                        prefs.unit = if (s.unit == "kmh") "kts" else "kmh"
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "심박 센서",
                    value = if (s.hrOn) "켜짐" else "꺼짐",
                    note = "기본 OFF · 배터리 약 25~30% 절약",
                    valueColor = if (s.hrOn) KW.Teal else KW.TextDim,
                    onClick = {
                        if (s.hrOn) {
                            prefs.hrOn = false
                            bump()
                        } else if (ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.BODY_SENSORS
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            prefs.hrOn = true
                            bump()
                        } else {
                            hrPermLauncher.launch(Manifest.permission.BODY_SENSORS)
                        }
                    }
                )
            }

            item {
                SettingRow(
                    title = "진동 알림",
                    value = if (s.buzzOn) "켜짐" else "꺼짐",
                    note = "세션 최고 · PB 갱신 시 진동 (쿨다운 5초)",
                    valueColor = if (s.buzzOn) KW.Teal else KW.TextDim,
                    onClick = {
                        prefs.buzzOn = !s.buzzOn
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "진동 세기",
                    value = strengthLabel(s.buzzStrength) + " " + s.buzzStrength + "/255",
                    note = "약 60 · 중 120 · 강 180 · 최대 255",
                    onClick = {
                        prefs.buzzStrength = when {
                            s.buzzStrength < 120 -> 120
                            s.buzzStrength < 180 -> 180
                            s.buzzStrength < 255 -> 255
                            else -> 60
                        }
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "진동 길이",
                    value = s.buzzDurationMs.toString() + " ms",
                    note = "200 ~ 1000 ms (100ms 단위)",
                    onClick = {
                        prefs.buzzDurationMs = if (s.buzzDurationMs >= 1000) 200 else s.buzzDurationMs + 100
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "진동 횟수",
                    value = s.buzzCount.toString() + "회",
                    note = "1 ~ 3회 · 회 사이 간격 0.12초",
                    onClick = {
                        prefs.buzzCount = if (s.buzzCount >= 3) 1 else s.buzzCount + 1
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "진동 최소 속도",
                    value = String.format(Locale.US, "%.1f kts", s.buzzMinKts),
                    note = "이 속도 이상일 때만 최고 경신 진동",
                    onClick = {
                        val idx = MIN_KTS_OPTIONS.indexOfFirst { it >= s.buzzMinKts - 0.01f }
                        prefs.buzzMinKts = MIN_KTS_OPTIONS[(idx + 1) % MIN_KTS_OPTIONS.size]
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "진동 테스트",
                    value = "▶ 울려보기",
                    note = "지금 설정한 세기 · 길이 · 횟수로 진동",
                    onClick = {
                        Buzz.vibrate(context, prefs)
                        bump()
                    }
                )
            }

            item {
                SettingRow(
                    title = "자동 트림 메모",
                    value = if (s.autoTrimNote) "켜짐" else "꺼짐",
                    note = "차량 이동 같은 지속 고속 구간이 있으면 기록에 '트림 권장' 메모",
                    valueColor = if (s.autoTrimNote) KW.Teal else KW.TextDim,
                    onClick = {
                        prefs.autoTrimNote = !s.autoTrimNote
                        bump()
                    }
                )
            }

            item {
                WText(
                    "기록 · GPX 저장: Android/data/com.krwind.wear/files/tracks",
                    color = KW.LockDim,
                    size = 7.sp,
                    weight = FontWeight.Bold,
                    maxLines = 2
                )
            }

            item { SmallPill("‹ 종목 선택", onClick = onBack) }
        }
    }
}

private fun strengthLabel(v: Int): String = when {
    v < 120 -> "약"
    v < 180 -> "중"
    v < 255 -> "강"
    else -> "최대"
}

@Composable
private fun SettingRow(
    title: String,
    value: String,
    note: String,
    valueColor: Color = KW.Teal,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(KW.Surface)
            .border(1.dp, KW.Border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WText(
                title,
                color = KW.Text,
                size = 10.5.sp,
                weight = FontWeight.ExtraBold,
                align = TextAlign.Start,
                modifier = Modifier.weight(1f)
            )
            WText(
                value + " ›",
                color = valueColor,
                size = 9.5.sp,
                weight = FontWeight.Black,
                align = TextAlign.End
            )
        }
        WText(note, color = KW.TextDim, size = 7.sp, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2)
    }
}
