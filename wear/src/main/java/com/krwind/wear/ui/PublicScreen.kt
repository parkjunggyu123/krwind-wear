package com.krwind.wear.ui

import android.app.RemoteInput
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.input.RemoteInputIntentHelper
import com.krwind.wear.data.Places
import com.krwind.wear.net.Cloud
import com.krwind.wear.net.CloudPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 워치의 글자 입력 화면(키보드·음성)을 연다 */
@Composable
private fun rememberTextInput(onText: (String) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence("text")?.toString()?.trim()
        if (!t.isNullOrEmpty()) onText(t)
    }
    return { label ->
        val i = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(i, listOf(RemoteInput.Builder("text").setLabel(label).build()))
        try {
            launcher.launch(i)
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun Choose(text: String, main: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(124.dp, 34.dp)
            .clip(RoundedCornerShape(50))
            .background(if (main) KW.Teal else KW.SurfaceHi)
            .clickable(onClick = onClick)
    ) { WText(text, color = if (main) KW.Ink else KW.Text, size = 14.sp, weight = FontWeight.Black) }
}

/**
 * 첫 기록 직전에 한 번만: 입수 중 · 랭킹에 보일지 고른다. 고르기 전에는 서버에 아무것도 보내지 않는다.
 * 공개를 골랐을 때만 별명을 묻는다. 나중에 설정 → 공개에서 바꿀 수 있다.
 */
@Composable
fun AskPublicScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var naming by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val input = rememberTextInput { t ->
        busy = true
        msg = "저장 중…"
        scope.launch {
            val e = Cloud.saveProfile(context, t, "", "")
            busy = false
            if (e == null) onDone() else msg = e
        }
    }
    BackHandler { if (naming) onDone() else onBack() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().background(KW.Black).padding(top = 20.dp)
    ) {
        if (!naming) {
            WText("입수 중 · 랭킹에\n나를 보여 줄까요?", size = 16.5.sp, weight = FontWeight.Black, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            WText("별명·클럽·종목·스팟과\n거리·시간·속도만 보여요\n위치와 경로는 안 보내요", color = KW.TextMid, size = 11.5.sp, weight = FontWeight.Bold, maxLines = 3)
            Spacer(Modifier.height(6.dp))
            Choose("보여 주기", true) {
                Cloud.setShare(context, live = true, rank = true)
                naming = true
            }
            Spacer(Modifier.height(5.dp))
            Choose("나만 보기", false) {
                Cloud.setShare(context, live = false, rank = false)
                onDone()
            }
        } else {
            Spacer(Modifier.height(8.dp))
            WText("별명을 정해 주세요", size = 16.5.sp, weight = FontWeight.Black)
            Spacer(Modifier.height(5.dp))
            WText(msg.ifEmpty { "안 정하면 '라이더…'로 나와요\n설정에서 바꿀 수 있어요" }, color = if (msg.isEmpty() || busy) KW.TextMid else KW.Amber, size = 12.sp, weight = FontWeight.Bold, maxLines = 2)
            Spacer(Modifier.height(12.dp))
            Choose("입력하기", true) { if (!busy) input("별명 (12글자까지)") }
            Spacer(Modifier.height(5.dp))
            Choose("나중에", false) { onDone() }
        }
    }
}

/** 설정 → 공개 · 별명 */
@Composable
fun PublicSettings(onBack: () -> Unit) {
    val context = LocalContext.current
    val p = remember { CloudPrefs(context) }
    val scope = rememberCoroutineScope()
    var rev by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var clubs by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf(false) }

    if (pairing) {
        PairScreen { linked ->
            pairing = false
            if (linked) msg = "폰과 연결했어요"
            rev++
        }
        return
    }

    fun save(name: String = p.nickname, sail: String = p.sailNo, club: String = p.club) {
        msg = "저장 중…"
        scope.launch {
            msg = Cloud.saveProfile(context, name, sail, club) ?: "저장했어요"
            rev++
        }
    }

    val nameInput = rememberTextInput { save(name = it) }
    val sailInput = rememberTextInput { save(sail = if (it == "없음") "" else it) }

    if (clubs) {
        BackHandler { clubs = false }
        SettingsList(rememberScalingLazyListState(initialCenterItemIndex = 1)) {
            item { WText("내 클럽", color = KW.Teal, size = 17.sp, weight = FontWeight.ExtraBold) }
            val all = listOf("") + Places.clubs
            items(all.size) { i ->
                val on = all[i] == p.club
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (on) KW.Teal else KW.SurfaceHi)
                        .clickable {
                            clubs = false
                            save(club = all[i])
                        }
                        .padding(vertical = 12.dp)
                ) {
                    val t = all[i].ifEmpty { "클럽 없음" }
                    WText(t, color = if (on) KW.Ink else KW.Text, size = fitSp(t, 150f, 17f), weight = FontWeight.ExtraBold)
                }
            }
        }
        return
    }

    BackHandler { onBack() }
    SettingsList(rememberScalingLazyListState(initialCenterItemIndex = 1)) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WText("공개 · 별명", color = KW.Teal, size = 17.sp, weight = FontWeight.ExtraBold)
                if (msg.isNotEmpty()) WText(msg, color = KW.Amber, size = 13.sp, weight = FontWeight.Bold, maxLines = 2)
            }
        }
        item {
            val on = remember(rev) { p.shareLive }
            SettingRow("입수 중 공개", if (on) "켜짐" else "꺼짐", on = on, note = "위치는 보내지 않아요") {
                Cloud.setShare(context, !on, p.shareRank)
                rev++
            }
        }
        item {
            val on = remember(rev) { p.shareRank }
            SettingRow("랭킹 공개", if (on) "켜짐" else "꺼짐", on = on, note = "거리·시간·속도") {
                Cloud.setShare(context, p.shareLive, !on)
                rev++
            }
        }
        val open = p.sharing
        if (open) {
            item {
                val v = remember(rev) { p.nickname }
                SettingRow("별명", v.ifEmpty { "정하기" }, on = v.isNotEmpty(), note = "30일에 한 번 바꿔요") { nameInput("별명 (12글자까지)") }
            }
            item {
                val v = remember(rev) { p.sailNo }
                SettingRow("세일넘버", v.ifEmpty { "없음" }, on = v.isNotEmpty()) { sailInput("세일넘버 (지우려면 없음)") }
            }
            item {
                val v = remember(rev) { p.club }
                SettingRow("클럽", v.ifEmpty { "없음" }, on = v.isNotEmpty()) { clubs = true }
            }
        }
        item { SettingRow("폰과 연결", "", on = false, note = "폰 앱에 숫자 6개를 넣어요") { pairing = true } }
        item {
            val has = remember(rev) { p.refreshToken.isNotEmpty() }
            SettingRow(
                "서버 기록 지우기", if (has) "" else "없음", on = has, warn = askDelete,
                note = if (askDelete) "한 번 더 누르면 지워져요" else "워치 안의 기록은 그대로"
            ) {
                if (askDelete) {
                    msg = "지우는 중…"
                    scope.launch {
                        msg = Cloud.deleteAll(context) ?: "모두 지웠어요"
                        rev++
                    }
                }
                askDelete = !askDelete && has
            }
        }
        item { SmallPill("‹ 설정", onClick = onBack) }
    }
}

/** 폰 앱(내 정보 → 갤럭시 워치)에 넣을 6자리. 연결되면 저절로 닫힌다 */
@Composable
private fun PairScreen(onClose: (Boolean) -> Unit) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var left by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var turn by remember { mutableStateOf(0) }
    BackHandler { onClose(false) }
    LaunchedEffect(turn) {
        failed = false
        code = ""
        val before = Cloud.profile(context)?.optInt("devices") ?: 1
        val c = Cloud.pairCode(context)
        if (c == null) {
            failed = true
            return@LaunchedEffect
        }
        code = c.first
        left = c.second
        while (left > 0) {
            delay(1000L)
            left--
            // 6초마다 폰에서 넣었는지 확인한다 (이 화면을 보는 동안만)
            if (left % 6 == 0 && (Cloud.profile(context)?.optInt("devices") ?: 0) > before) {
                onClose(true)
                return@LaunchedEffect
            }
        }
        failed = true
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().background(KW.Black)
    ) {
        if (failed) {
            WText(if (code.isEmpty()) "인터넷 연결을\n확인해 주세요" else "시간이 지났어요", size = 17.sp, weight = FontWeight.Black, maxLines = 2)
            Spacer(Modifier.height(12.dp))
            Choose("다시 하기", true) { turn++ }
        } else {
            WText("폰에 입력하세요", color = KW.Teal, size = 14.sp, weight = FontWeight.ExtraBold)
            Spacer(Modifier.height(4.dp))
            WText(if (code.isEmpty()) "…" else code.take(3) + " " + code.drop(3), size = 40.sp, weight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            WText(if (code.isEmpty()) "숫자를 받는 중" else "${left / 60}분 ${left % 60}초 남음", color = KW.TextMid, size = 13.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            WText("폰 앱 → 내 정보\n→ 갤럭시 워치", color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold, maxLines = 2)
        }
    }
}
