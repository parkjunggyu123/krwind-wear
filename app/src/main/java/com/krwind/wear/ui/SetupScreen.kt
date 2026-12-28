package com.krwind.wear.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Gear
import com.krwind.wear.data.Sport
import com.krwind.wear.data.SportCategory
import com.krwind.wear.data.Sports
import com.krwind.wear.util.Format

private const val HELLO = 0
private const val SPORT = 1
private const val FACE = 2
private const val BASIC = 3
private const val GEAR_ASK = 4
private const val GEAR = 5
private const val LOCATION = 6
private const val READY = 7

private fun faceName(key: String) = when (key) {
    "bigspeed" -> "초대형 스피드"
    "pro" -> "프로 데이터"
    else -> "클래식"
}

/**
 * 처음 설치한 사람에게 한 번만 나오는 설정: 인사 → 종목 → 기록 화면 → 꼭 필요한 설정 3개 → 내 장비 → 위치 → 끝.
 * 고른 값은 마지막 화면에 왔을 때 한꺼번에 저장한다. 건너뛰면 기본값을 그대로 쓴다.
 * [onDone] 에는 처음 고른 종목을 준다 (건너뛰었으면 null).
 */
@Composable
fun SetupScreen(prefs: AppPrefs, onDone: (Sport?) -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(HELLO) }
    var skipped by rememberSaveable { mutableStateOf(false) }
    var pickedText by rememberSaveable { mutableStateOf("") }   // 고른 순서대로 key 를 쉼표로
    var pickedFace by rememberSaveable { mutableStateOf("") }   // 빈 글자 = 종목 추천 화면
    var unit by rememberSaveable { mutableStateOf(prefs.unit) }
    var buzz by rememberSaveable { mutableStateOf(prefs.buzzOn) }
    var always by rememberSaveable { mutableStateOf(prefs.screenAlwaysOn) }

    val picked = pickedText.split(',').filter { it.isNotEmpty() }
    val main = Sports.byKey(picked.firstOrNull())
    val face = pickedFace.ifEmpty { main.recommendedFace }

    fun located() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun finish() {
        if (!skipped) {
            prefs.favorites = picked.toSet()
            prefs.lastSport = main.key
            prefs.faceStyle = face
            prefs.unit = unit
            prefs.buzzOn = buzz
            prefs.screenAlwaysOn = always
        }
        prefs.setupDone = true
        step = READY
    }

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { finish() }

    // 고른 종목에 쓰는 장비만 (각도는 가진 물건이 아니라서 뺀다)
    val gearFields = picked.flatMap { Gear.fieldsFor(it) }.distinctBy { it.key }.filter { it.key != "angle" }
    fun toLocation() {
        if (located()) finish() else step = LOCATION
    }

    BackHandler(enabled = step != HELLO) {
        step = when {
            skipped -> HELLO
            step == LOCATION -> if (gearFields.isEmpty()) BASIC else GEAR_ASK
            else -> step - 1
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(KW.Black)) {
        when (step) {
            HELLO -> Page(top = 13.dp) {
                Logo(40.dp)
                Spacer(Modifier.height(4.dp))
                WText("윈드로그", size = 18.sp, weight = FontWeight.Black)
                Spacer(Modifier.height(2.dp))
                WText("내 종목에 맞게\n먼저 맞춰 볼까요?", color = KW.TextMid, size = 12.5.sp, weight = FontWeight.Bold, maxLines = 2)
                Spacer(Modifier.height(7.dp))
                BigButton("시작하기", 118.dp) {
                    skipped = false
                    step = SPORT
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(90.dp, 32.dp).clip(CircleShape).clickable {
                        skipped = true
                        step = LOCATION
                    }
                ) { WText("건너뛰기", color = KW.TextMid, size = 12.5.sp, weight = FontWeight.Bold) }
            }

            SPORT -> SportStep(
                picked = picked,
                onToggle = { key ->
                    pickedText = (if (key in picked) picked - key else picked + key).joinToString(",")
                    pickedFace = ""
                },
                onNext = { step = FACE }
            )

            FACE -> Page(top = 9.dp) {
                val at = FACE_OPTIONS.indexOfFirst { it.first == face }.coerceAtLeast(0)
                fun turn(d: Int) {
                    pickedFace = FACE_OPTIONS[(at + d + FACE_OPTIONS.size) % FACE_OPTIONS.size].first
                }
                WText(faceName(face), color = KW.Teal, size = 14.sp, weight = FontWeight.Black)
                WText(if (face == main.recommendedFace) "★ " + main.koreanName + " 추천" else " ", color = KW.Amber, size = 11.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Arrow("‹") { turn(-1) }
                    Box(modifier = Modifier.size(108.dp).clip(CircleShape).border(1.5.dp, KW.Border, CircleShape)) {
                        RecordFace(face, SAMPLE, unit, prefs.slotsFor(face), false)
                    }
                    Arrow("›") { turn(1) }
                }
                Spacer(Modifier.height(3.dp))
                BigButton("이걸로 할게요", 104.dp, 32.dp) { step = BASIC }
            }

            BASIC -> Page(top = 14.dp) {
                WText("눌러서 바꿔요", color = KW.Teal, size = 13.sp, weight = FontWeight.Black)
                Spacer(Modifier.height(4.dp))
                Choice("속도 단위", if (unit == "kmh") "km/h" else "노트") { unit = if (unit == "kmh") "kts" else "kmh" }
                Choice("최고 속도 진동", if (buzz) "켜짐" else "꺼짐", buzz) { buzz = !buzz }
                Choice("화면 켜짐", if (always) "항상" else "손목 들 때") { always = !always }
                BigButton("다음", 84.dp, 32.dp) { if (gearFields.isEmpty()) toLocation() else step = GEAR_ASK }
            }

            GEAR_ASK -> Page(top = 17.dp) {
                WText("내 장비를\n등록할까요?", size = 16.5.sp, weight = FontWeight.Black, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                WText("한 번만 등록하면\n내 장비만 골라 기록하고\n나중에 비교하기 좋아요", color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold, maxLines = 3)
                Spacer(Modifier.height(6.dp))
                BigButton("등록하기", 114.dp, 32.dp) { step = GEAR }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(90.dp, 32.dp).clip(CircleShape).clickable { toLocation() }
                ) { WText("건너뛰기", color = KW.TextMid, size = 12.5.sp, weight = FontWeight.Bold) }
            }

            GEAR -> if (gearFields.isNotEmpty()) OwnGearScreen(gearFields, prefs, onBack = { step = GEAR_ASK }, onDone = { toLocation() })

            LOCATION -> Page(top = 22.dp) {
                Pin()
                Spacer(Modifier.height(5.dp))
                WText("위치를 켜 주세요", size = 15.sp, weight = FontWeight.Black)
                Spacer(Modifier.height(3.dp))
                WText("속도와 거리를\n재는 데 써요", color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold, maxLines = 2)
                Spacer(Modifier.height(9.dp))
                BigButton("허용하기", 112.dp) {
                    if (located()) finish()
                    else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            }

            else -> Page(top = 15.dp) {
                if (skipped) Logo(51.dp) else SportIcon(main, 51.dp)
                Spacer(Modifier.height(3.dp))
                WText("준비 끝!", size = 16.5.sp, weight = FontWeight.Black)
                val who = when {
                    skipped -> "기본 설정"
                    picked.size > 1 -> main.koreanName + " 외 " + (picked.size - 1) + "개"
                    else -> main.koreanName
                }
                WText(who + "\n" + faceName(prefs.faceStyle) + " · " + Format.unitLabel(prefs.unit), color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                BigButton("기록하러 가기", 116.dp) { onDone(if (skipped) null else main) }
                Spacer(Modifier.height(3.dp))
                WText(
                    if (located()) "설정에서\n바꿀 수 있어요" else "위치는 기록할 때\n다시 물어봐요",
                    color = if (located()) KW.TextMid else KW.Amber, size = 11.sp, weight = FontWeight.Bold, maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun Page(top: Dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().padding(top = top),
        content = content
    )
}

@Composable
private fun SportStep(picked: List<String>, onToggle: (String) -> Unit, onNext: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 60.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WText("뭐 타세요?", color = KW.Teal, size = 15.sp, weight = FontWeight.Black)
                    WText("여러 개 골라도 돼요", color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold)
                }
            }
            for (cat in SportCategory.values()) {
                val list = Sports.inCategory(cat)
                item { CatHeader(cat.label) }
                items(list.size) { i -> PickRow(list[i], list[i].key in picked) { onToggle(list[i].key) } }
            }
        }
        // 아래 버튼 뒤로 지나가는 목록이 비치지 않게
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(200.dp, 50.dp)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black))
                .padding(top = 8.dp)
        ) {
            val on = picked.isNotEmpty()
            BigButton(if (on) "다음 (" + picked.size + ")" else "골라 주세요", 94.dp, 32.dp, on) { if (on) onNext() }
        }
    }
}

@Composable
private fun PickRow(sport: Sport, on: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .size(176.dp, 46.dp)
            .clip(CircleShape)
            .background(if (on) Color(0xFF0F2A31) else KW.Surface)
            .border(1.5.dp, if (on) KW.Teal else Color(0xFF36546B), CircleShape)
            .clickable(onClick = onClick)
            .padding(start = 5.dp, end = 11.dp)
    ) {
        SportIcon(sport, 37.dp)
        Spacer(Modifier.width(7.dp))
        WText(sport.koreanName, size = fitSp(sport.koreanName, 88f, 17f), weight = FontWeight.ExtraBold, align = TextAlign.Start, modifier = Modifier.weight(1f))
        Canvas(modifier = Modifier.size(18.dp)) {
            val u = size.width / 24f
            if (!on) drawCircle(Color(0xFF36546B), 10f * u, style = Stroke(2f * u))
            else {
                drawCircle(KW.Teal, 11f * u)
                val tick = Path().apply {
                    moveTo(7f * u, 12.5f * u)
                    lineTo(10.4f * u, 15.9f * u)
                    lineTo(17f * u, 9f * u)
                }
                drawPath(tick, KW.Ink, style = Stroke(2.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun Choice(title: String, value: String, on: Boolean = true, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(bottom = 4.dp)
            .size(168.dp, 35.dp)
            .clip(CircleShape)
            .background(KW.SurfaceHi)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
    ) {
        WText(title, size = 13.sp, weight = FontWeight.Bold, align = TextAlign.Start, modifier = Modifier.weight(1f))
        WText(value, color = if (on) KW.Teal else KW.TextDim, size = 13.sp, weight = FontWeight.Black, align = TextAlign.End)
    }
}

@Composable
private fun BigButton(text: String, width: Dp, height: Dp = 34.dp, on: Boolean = true, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width, height)
            .clip(RoundedCornerShape(50))
            .background(if (on) KW.Teal else Color(0xFF26343F))
            .clickable(onClick = onClick)
    ) { WText(text, color = if (on) KW.Ink else KW.TextMid, size = 14.sp, weight = FontWeight.Black) }
}

/** 앱 아이콘과 같은 W 모양 (512 기준 좌표) */
@Composable
private fun Logo(size: Dp) {
    Canvas(modifier = Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF19C9BC), Color(0xFF0A56B0))))) {
        val k = this.size.width / 512f * 0.8f
        val o = this.size.width * 0.1f
        fun Path.c(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int) =
            cubicTo(o + a * k, o + b * k, o + c * k, o + d * k, o + e * k, o + f * k)
        val w = Path().apply {
            moveTo(o + 112 * k, o + 172 * k)
            c(122, 270, 142, 352, 180, 352)
            c(222, 352, 218, 236, 256, 236)
            c(294, 236, 290, 352, 332, 352)
            c(370, 352, 388, 270, 398, 184)
        }
        drawPath(w, Color.White, style = Stroke(46f * k, cap = StrokeCap.Round))
        drawCircle(Color(0xFFF0322B), 44f * k, Offset(o + 398 * k, o + 172 * k))
        drawCircle(Color.White, 21f * k, Offset(o + 398 * k, o + 172 * k))
    }
}

@Composable
private fun Pin() {
    Canvas(modifier = Modifier.size(35.dp, 39.dp)) {
        val k = size.width / 50f
        val p = Path().apply {
            moveTo(25 * k, 3 * k)
            cubicTo(13 * k, 3 * k, 4 * k, 12 * k, 4 * k, 23.5f * k)
            cubicTo(4 * k, 38 * k, 25 * k, 53 * k, 25 * k, 53 * k)
            cubicTo(25 * k, 53 * k, 46 * k, 38 * k, 46 * k, 23.5f * k)
            cubicTo(46 * k, 12 * k, 37 * k, 3 * k, 25 * k, 3 * k)
            close()
        }
        drawPath(p, KW.Teal)
        drawCircle(Color.Black, 8 * k, Offset(25 * k, 23 * k))
    }
}
