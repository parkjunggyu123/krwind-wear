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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Sports
import com.krwind.wear.net.CloudPrefs
import com.krwind.wear.service.LiveState
import com.krwind.wear.util.Buzz
import com.krwind.wear.util.Format

internal val FACE_OPTIONS = listOf("classic" to "클래식", "bigspeed" to "초대형", "pro" to "프로")
private val MIN_KTS_OPTIONS = listOf(5f, 8f, 10f, 12f, 15f)

/** 진동 느낌 한 가지 = 세기 · 길이 · 횟수 묶음. 저장은 예전처럼 세 값으로 한다. */
private class BuzzFeel(val name: String, val strength: Int, val durationMs: Int, val count: Int)

private val BUZZ_FEELS = listOf(
    BuzzFeel("약하게", 100, 300, 1),
    BuzzFeel("보통", 180, 500, 2),
    BuzzFeel("강하게", 255, 800, 3)
)

/** 예전 버전에서 따로 고른 세기도 가장 가까운 이름으로 보여 준다 (누르기 전에는 값이 바뀌지 않는다). */
private fun feelOf(p: AppPrefs): Int = when {
    p.buzzStrength < 140 -> 0
    p.buzzStrength < 230 -> 1
    else -> 2
}

/** 미리보기에 넣는 예시 값 */
internal val SAMPLE = LiveState(
    recording = true, sportKey = "Windfoil", speedKts = 18.24f, maxKts = 22.31f, avgKts = 14.6f, distM = 8420.0,
    elapsedSec = 1935L, headingDeg = 45f, foilPct = 62, hrBpm = 128, best2s = 22.1f, best10s = 21.4f, best500m = 19.8f
)

private const val VIEW_MAIN = 0
private const val VIEW_EDIT = 1
private const val VIEW_MORE = 2
private const val VIEW_PUBLIC = 3

/**
 * 5) 설정 화면 — 첫 화면이 곧 내 기록 화면의 그림이다.
 *    화살표로 스타일을 바꾸고, "수치 바꾸기"에서 바꿀 숫자를 직접 누른다.
 *    아래로 내리면 자주 쓰는 설정, 나머지는 "더 보기".
 */
@Composable
fun SettingsScreen(prefs: AppPrefs, onChanged: () -> Unit, onInner: (Boolean) -> Unit, onBack: () -> Unit) {
    var rev by remember { mutableStateOf(0) }
    var view by remember { mutableStateOf(VIEW_MAIN) }
    // 수치를 고르는 중인 자리 (없으면 -1)
    var slot by remember { mutableStateOf(-1) }
    // 안쪽 화면에 다녀와도 보던 자리에 그대로
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)

    fun bump() {
        rev++
        onChanged()
    }

    LaunchedEffect(view, slot) { onInner(view != VIEW_MAIN || slot >= 0) }

    val face = remember(rev) { prefs.faceStyle }
    val slots = remember(rev) { prefs.slotsFor(prefs.faceStyle) }
    when {
        slot >= 0 -> MetricPicker(
            title = SLOT_NAMES[face]?.getOrNull(slot) ?: "",
            current = slots.getOrNull(slot) ?: "",
            onPick = {
                prefs.setSlot(face, slot, it)
                slot = -1
                bump()
            },
            onBack = { slot = -1 }
        )

        view == VIEW_EDIT -> SlotEditor(face, prefs.unit, slots, onSlot = { slot = it }, onBack = { view = VIEW_MAIN })

        view == VIEW_MORE -> MoreSettings(prefs, rev, ::bump, onBack = { view = VIEW_MAIN })

        view == VIEW_PUBLIC -> PublicSettings(onBack = {
            view = VIEW_MAIN
            bump()
        })

        else -> MainSettings(prefs, rev, face, slots, listState, ::bump, onEdit = { view = VIEW_EDIT }, onMore = { view = VIEW_MORE }, onPublic = { view = VIEW_PUBLIC }, onBack = onBack)
    }
}

@Composable
private fun MainSettings(
    prefs: AppPrefs,
    rev: Int,
    face: String,
    slots: List<String>,
    listState: ScalingLazyListState,
    bump: () -> Unit,
    onEdit: () -> Unit,
    onMore: () -> Unit,
    onPublic: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val hrPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) prefs.hrOn = true
        bump()
    }

    SettingsList(listState) {
        item {
            fun turn(step: Int) {
                val at = FACE_OPTIONS.indexOfFirst { it.first == face }.coerceAtLeast(0)
                prefs.faceStyle = FACE_OPTIONS[(at + step + FACE_OPTIONS.size) % FACE_OPTIONS.size].first
                bump()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                WText(FACE_OPTIONS.firstOrNull { it.first == face }?.second ?: "클래식", color = KW.Teal, size = 17.sp, weight = FontWeight.ExtraBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Arrow("‹") { turn(-1) }
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, KW.Border, CircleShape)
                            .clickable(onClick = onEdit)
                    ) {
                        RecordFace(face, SAMPLE, prefs.unit, slots, false)
                    }
                    Arrow("›") { turn(1) }
                }
                SmallPill("수치 바꾸기", background = KW.Teal, borderColor = KW.Teal, textColor = KW.Ink, onClick = onEdit)
            }
        }
        item {
            val always = remember(rev) { prefs.screenAlwaysOn }
            SettingRow("화면 켜짐", if (always) "항상" else "손목 들 때", note = if (always) "배터리를 더 써요" else null) {
                prefs.screenAlwaysOn = !always
                bump()
            }
        }
        item {
            val on = remember(rev) { prefs.hrOn }
            SettingRow("심박", if (on) "켜짐" else "꺼짐", on = on, note = if (on) "배터리를 더 써요" else null) {
                val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.BODY_SENSORS) == PackageManager.PERMISSION_GRANTED
                if (on || allowed) {
                    prefs.hrOn = !on
                    bump()
                } else {
                    hrPermLauncher.launch(Manifest.permission.BODY_SENSORS)
                }
            }
        }
        item {
            val on = remember(rev) { prefs.buzzOn }
            SettingRow("최고 속도 진동", if (on) "켜짐" else "꺼짐", on = on) {
                prefs.buzzOn = !on
                bump()
            }
        }
        item {
            val cloud = remember { CloudPrefs(context) }
            val on = remember(rev) { cloud.sharing }
            SettingRow("공개 · 별명", if (on) cloud.nickname.ifEmpty { "공개" } else "나만", on = on, onClick = onPublic)
        }
        item { SmallPill("더 보기 ›", onClick = onMore) }
        item { SmallPill("‹ 종목 선택", onClick = onBack) }
    }
}

/** 어쩌다 한 번 바꾸는 설정 */
@Composable
private fun MoreSettings(prefs: AppPrefs, rev: Int, bump: () -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var askClearPb by remember { mutableStateOf(false) }

    SettingsList(rememberScalingLazyListState(initialCenterItemIndex = 1)) {
        item { WText("더 보기", color = KW.Teal, size = 17.sp, weight = FontWeight.ExtraBold) }
        item {
            val unit = remember(rev) { prefs.unit }
            SettingRow("속도 단위", Format.unitLabel(unit)) {
                prefs.unit = if (unit == "kmh") "kts" else "kmh"
                bump()
            }
        }
        item {
            val all = remember(rev) { prefs.allPages }
            SettingRow("화면 개수", if (all) "전부" else "간단히", note = if (all) "밀어서 모든 화면을 봐요" else "고른 화면과 컨트롤만") {
                prefs.allPages = !all
                bump()
            }
        }
        item {
            val feel = remember(rev) { feelOf(prefs) }
            // 누르면 바로 한 번 울려서 느낌을 알 수 있다
            SettingRow("진동 느낌", BUZZ_FEELS[feel].name) {
                val next = BUZZ_FEELS[(feel + 1) % BUZZ_FEELS.size]
                prefs.buzzStrength = next.strength
                prefs.buzzDurationMs = next.durationMs
                prefs.buzzCount = next.count
                Buzz.vibrate(context, prefs)
                bump()
            }
        }
        item {
            val min = remember(rev) { prefs.buzzMinKts }
            SettingRow("진동 시작", Format.speedText(min, prefs.unit) + " " + Format.unitLabel(prefs.unit), note = "이보다 빠를 때만 울려요") {
                val at = MIN_KTS_OPTIONS.indexOfFirst { it >= min - 0.01f }
                prefs.buzzMinKts = MIN_KTS_OPTIONS[(at + 1) % MIN_KTS_OPTIONS.size]
                bump()
            }
        }
        item {
            val on = remember(rev) { prefs.autoTrimNote }
            SettingRow("차 이동 알림", if (on) "켜짐" else "꺼짐", on = on, note = "차로 간 구간을 알려 줘요") {
                prefs.autoTrimNote = !on
                bump()
            }
        }
        item {
            // 잘못 저장된 최고 속도를 지운다 (활동 기록은 그대로). 실수 방지로 두 번 눌러야 한다.
            val sport = Sports.byKey(prefs.lastSport)
            val pb = remember(rev) { prefs.getPb(sport.key) }
            SettingRow(
                "내 최고 지우기",
                if (pb > 0f) Format.speedText(pb, prefs.unit) else "없음",
                on = pb > 0f,
                warn = askClearPb,
                note = if (askClearPb) "한 번 더 누르면 지워져요" else sport.koreanName + " 최고 속도만"
            ) {
                if (askClearPb) prefs.setPb(sport.key, 0f)
                askClearPb = !askClearPb && pb > 0f
                bump()
            }
        }
        item { SmallPill("‹ 설정", onClick = onBack) }
    }
}

/** 화면별로 누를 수 있는 자리 (지름 200 기준 x, y, 폭, 높이 — 순서는 SLOT_NAMES 와 같다) */
private class Zone(val x: Int, val y: Int, val w: Int, val h: Int)

private val ZONES: Map<String, List<Zone>> = mapOf(
    "classic" to listOf(Zone(22, 31, 156, 29), Zone(9, 107, 182, 34), Zone(33, 146, 65, 40), Zone(102, 146, 65, 40)),
    "bigspeed" to listOf(Zone(41, 129, 57, 40), Zone(102, 129, 57, 40)),
    "pro" to listOf(Zone(19, 88, 79, 35), Zone(102, 88, 79, 35), Zone(19, 127, 79, 35), Zone(102, 127, 79, 35))
)

/** 실제 크기의 기록 화면에서 바꿀 숫자를 직접 누른다. 시각 자리에는 "완료"가 온다. */
@Composable
private fun SlotEditor(face: String, unit: String, slots: List<String>, onSlot: (Int) -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        RecordFace(face, SAMPLE, unit, slots, false)
        (ZONES[face] ?: emptyList()).forEachIndexed { i, z ->
            Box(
                modifier = Modifier
                    .offset(z.x.dp, z.y.dp)
                    .size(z.w.dp, z.h.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KW.Amber.copy(alpha = 0.10f))
                    .border(1.5.dp, KW.Amber, RoundedCornerShape(10.dp))
                    .clickable { onSlot(i) }
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopCenter)
                // 시각 글자를 가리는 자리 (화면마다 높이가 다르다)
                .padding(top = when (face) { "bigspeed" -> 23.dp; "pro" -> 12.dp; else -> 4.dp })
                .size(if (face == "pro") 108.dp else 86.dp, 26.dp)
                .clip(CircleShape)
                .background(KW.Teal)
                .clickable(onClick = onBack)
        ) {
            WText("완료", color = KW.Ink, size = 15.sp, weight = FontWeight.Black)
        }
    }
}

@Composable
internal fun Arrow(text: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp, 72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        WText(text, color = KW.Teal, size = 38.sp, weight = FontWeight.Black)
    }
}

@Composable
internal fun SettingsList(state: ScalingLazyListState, content: ScalingLazyListScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            contentPadding = PaddingValues(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

/** 한 자리에 보여 줄 수치를 목록에서 고른다. */
@Composable
private fun MetricPicker(title: String, current: String, onPick: (String) -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(),
            contentPadding = PaddingValues(top = 36.dp, bottom = 36.dp, start = 6.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item { WText(title + "에 보일 수치", color = KW.Teal, size = 16.sp, weight = FontWeight.Bold) }
            items(METRIC_OPTIONS.size) { i ->
                val (key, name) = METRIC_OPTIONS[i]
                val on = key == current
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (on) KW.Teal else KW.SurfaceHi)
                        .clickable { onPick(key) }
                        .padding(vertical = 12.dp)
                ) {
                    WText(name, color = if (on) KW.Ink else KW.Text, size = 20.sp, weight = FontWeight.ExtraBold)
                }
            }
            item { SmallPill("‹ 뒤로", onClick = onBack) }
        }
    }
}

/** 제목과 값만 크게. 꼭 알아야 할 때만 [note] 한 줄. */
@Composable
internal fun SettingRow(
    title: String,
    value: String,
    on: Boolean = true,
    warn: Boolean = false,
    note: String? = null,
    onClick: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(KW.SurfaceHi)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WText(title, color = KW.Text, size = fitSp(title, 98f, 17f), weight = FontWeight.ExtraBold, align = TextAlign.Start, modifier = Modifier.weight(1f))
            WText(value, color = if (warn) KW.Red else if (on) KW.Teal else KW.TextDim, size = fitSp(value, 70f, 17f), weight = FontWeight.Black, align = TextAlign.End)
        }
        if (note != null) WText(note, color = if (warn) KW.Red else KW.TextMid, size = 12.sp, weight = FontWeight.Bold, align = TextAlign.Start)
    }
}
