package com.krwind.wear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Sport
import com.krwind.wear.data.Sports
import com.krwind.wear.gps.KMH_FROM_KTS
import com.krwind.wear.service.ACTION_PAUSE
import com.krwind.wear.service.ACTION_RESUME
import com.krwind.wear.service.ACTION_STOP
import com.krwind.wear.service.LiveState
import com.krwind.wear.service.sendKrWindAction
import com.krwind.wear.util.Format
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val FACE_KEYS = listOf("classic", "bigspeed", "pro")
private const val PAGE_CLASSIC = "classic"
private const val PAGE_BIGSPEED = "bigspeed"
private const val PAGE_PRO = "pro"
private const val PAGE_BEST = "best"
private const val PAGE_PADDLE = "paddle"
private const val PAGE_SURF = "surf"
private const val PAGE_CONTROLS = "controls"

/**
 * 스와이프 페이지 순서.
 *  기본: 클래식 · 초대형 · 프로 · 베스트 · 컨트롤 (기존과 동일)
 *  패들 종목(SUP · Kayak · Surfski · Rowing): + 패들(페이스 · spm · 스트로크)
 *  서핑 종목(Surf · SUPFoil · ProneFoil · Wakesurf): + 서핑(파도)
 */
private fun pagesFor(sport: Sport): List<String> {
    val out = ArrayList<String>(6)
    out.add(PAGE_CLASSIC)
    out.add(PAGE_BIGSPEED)
    out.add(PAGE_PRO)
    out.add(PAGE_BEST)
    if (Sports.isPaddle(sport.key)) out.add(PAGE_PADDLE)
    if (Sports.isSurfWave(sport.key)) out.add(PAGE_SURF)
    out.add(PAGE_CONTROLS)
    return out
}

/**
 * 3) 기록 화면 — HorizontalPager 로 좌우 스와이프:
 *     0 클래식 / 1 초대형 스피드 / 2 프로 데이터 / 3 롤링 베스트 / (패들 · 서핑) / 컨트롤
 *    컨트롤: 종료 · 일시정지 · 화면 잠금(물방울 터치 잠금, 길게 눌러 해제) · 뒤로
 *    패들 · 서핑 종목은 페이스 · 스트로크 / 파도 페이지가 자동으로 끼워지고 첫 화면이 된다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordingScreen(
    sport: Sport,
    prefs: AppPrefs,
    live: LiveState,
    onBack: () -> Unit,
    onStopped: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val unit = prefs.unit

    var locked by remember { mutableStateOf(false) }
    var everRecording by remember { mutableStateOf(live.recording) }

    val pages = remember(sport.key) { pagesFor(sport) }
    val startPage = remember(sport.key) {
        when {
            Sports.isPaddle(sport.key) -> pages.indexOf(PAGE_PADDLE).coerceAtLeast(0)
            Sports.isSurfWave(sport.key) -> pages.indexOf(PAGE_SURF).coerceAtLeast(0)
            else -> FACE_KEYS.indexOf(prefs.faceStyle).let { if (it < 0) 0 else it }
        }
    }
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { pages.size })

    LaunchedEffect(live.recording) {
        if (live.recording) {
            everRecording = true
        } else if (everRecording) {
            locked = false
            onStopped()
        }
    }

    // 화면이 켜져 있는 동안(잠금 전) 꺼지지 않게 유지
    DisposableEffect(locked) {
        view.keepScreenOn = !locked
        onDispose { view.keepScreenOn = false }
    }

    BackHandler {
        if (!locked) onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        if (!live.recording && !everRecording) {
            // 서비스가 아직 recording 상태를 올리기 전 (보통 수백 ms)
            StartingScreen(sportName = sport.koreanName, errorText = live.lastError, onCancel = {
                context.sendKrWindAction(ACTION_STOP)
                onBack()
            })
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !locked
            ) { page ->
                when (pages[page]) {
                    PAGE_CLASSIC -> ClassicFace(live, unit)
                    PAGE_BIGSPEED -> BigSpeedFace(live, unit)
                    PAGE_PRO -> ProFace(live, unit)
                    PAGE_BEST -> BestSpeedsPage(live, unit)
                    PAGE_PADDLE -> PaddleFace(live)
                    PAGE_SURF -> SurfFace(live)
                    else -> ControlsPage(
                        live = live,
                        onEnd = { context.sendKrWindAction(ACTION_STOP) },
                        onPauseResume = {
                            context.sendKrWindAction(if (live.paused) ACTION_RESUME else ACTION_PAUSE)
                        },
                        onLock = { locked = true },
                        onBack = onBack
                    )
                }
            }

            PagerDots(
                count = pages.size,
                current = pagerState.currentPage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 9.dp)
            )

            BuzzFlash(
                live = live,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
            )
        }

        // GPS 가 끊기면 0 으로 보이는 이유를 알려 준다
        if (live.recording && live.gpsLost && !live.paused && !locked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(KW.Amber)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                WText("GPS 찾는 중…", color = KW.Ink, size = 10.sp, weight = FontWeight.Black)
            }
        }

        // 물방울 터치 잠금 오버레이 — 화면 전체를 덮어 페이지 스와이프·버튼 터치를 막는다
        if (locked) {
            LockOverlay(live = live, unit = unit, onUnlock = { locked = false })
        }
    }
}

// ---------------------------------------------------------------------------- 시작 대기

@Composable
private fun StartingScreen(sportName: String, errorText: String, onCancel: () -> Unit) {
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(6000L)
        waited = true
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(sportName + " · 기록 시작 중…", color = KW.Teal, size = 12.sp, weight = FontWeight.ExtraBold)
        WText("GPS 연결 준비", color = KW.TextDim, size = 9.5.sp, weight = FontWeight.Bold)
        if (errorText.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            WText(errorText, color = KW.Red, size = 8.sp, weight = FontWeight.Bold, maxLines = 2)
        } else if (waited) {
            Spacer(Modifier.height(4.dp))
            WText("지연되면 위치 권한을 확인하세요", color = KW.Amber, size = 8.sp, weight = FontWeight.Bold, maxLines = 2)
        }
        Spacer(Modifier.height(8.dp))
        SmallPill("취소", onClick = onCancel)
    }
}

// ---------------------------------------------------------------------------- 공용 조각

@Composable
private fun BuzzFlash(live: LiveState, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(live.lastBuzzSeq) {
        if (live.lastBuzzSeq > 0L) {
            visible = true
            delay(2200L)
            visible = false
        }
    }
    if (visible && live.buzzText.isNotBlank()) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(50))
                .background(if (live.lastBuzzIsPb) KW.Amber else KW.Teal)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            WText(live.buzzText, color = KW.Ink, size = 9.sp, weight = FontWeight.Black)
        }
    }
}

@Composable
private fun LockOverlay(live: LiveState, unit: String, onUnlock: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { /* 물방울 터치 무시 */ },
                    onLongPress = { onUnlock() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText("🔒", color = KW.Teal, size = 24.sp)
            WText("화면 잠금", color = KW.Text, size = 12.sp, weight = FontWeight.ExtraBold)
            WText(
                Format.speedText(live.speedKts, unit) + " " + Format.unitLabel(unit),
                color = KW.LockDim,
                size = 10.sp,
                weight = FontWeight.Bold
            )
            WText("길게 눌러 잠금 해제", color = KW.LockDim, size = 8.5.sp, weight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------------------- 얼굴 1 · 클래식

@Composable
private fun ClassicFace(live: LiveState, unit: String) {
    val speedColor = if (live.paused) KW.TextDim else SpeedColors.atKts(live.speedKts)
    val curKmh = live.speedKts * KMH_FROM_KTS.toFloat()
    val maxKmh = live.maxKts * KMH_FROM_KTS.toFloat()
    val scale = max(30f, ((maxKmh * 1.2f) / 10f).toInt() * 10f + 10f)
    val frac = (curKmh / scale).coerceIn(0f, 1f)
    val maxFrac = (maxKmh / scale).coerceIn(0f, 1f)
    val foiling = live.speedKts >= 8f && !live.paused

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = w * 0.065f
            val inset = stroke * 0.9f + w * 0.05f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(w - inset * 2f, h - inset * 2f)
            val startAngle = 135f
            val sweep = 270f

            // 배경 트랙
            drawArc(
                color = KW.BorderSoft,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            // 현재 속도 아크 (Windguru 색)
            if (frac > 0.004f) {
                drawArc(
                    color = speedColor,
                    startAngle = startAngle,
                    sweepAngle = sweep * frac,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            // 세션 최고 속도 눈금 (빨간 점)
            if (live.maxKts > 0.5f) {
                val ang = Math.toRadians((startAngle + sweep * maxFrac).toDouble())
                val cx = w / 2f
                val cy = h / 2f
                val r = (w - inset * 2f) / 2f
                val px = cx + (r * cos(ang)).toFloat()
                val py = cy + (r * sin(ang)).toFloat()
                drawCircle(color = KW.Red, radius = stroke * 0.36f, center = Offset(px, py))
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText(
                Format.heading(live.headingDeg) + " · " + Format.elapsedCompact(live.elapsedSec),
                color = KW.Sky,
                size = 9.sp,
                weight = FontWeight.Bold
            )
            WText(
                Format.speedText(live.speedKts, unit),
                color = KW.Text,
                size = 38.sp,
                weight = FontWeight.Black
            )
            WText(Format.unitLabel(unit), color = KW.TextDim, size = 10.sp, weight = FontWeight.Bold)
            if (foiling) {
                WText("포일링 중 ✈", color = KW.Teal, size = 8.5.sp, weight = FontWeight.Black)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WText(
                    "최고 " + Format.speedText(live.maxKts, unit),
                    color = KW.Red,
                    size = 9.5.sp,
                    weight = FontWeight.Bold
                )
                if (live.hrBpm > 0) {
                    WText("♥ " + live.hrBpm, color = KW.TextMid, size = 9.5.sp, weight = FontWeight.Bold)
                }
            }
            if (live.paused) {
                WText("일시정지", color = KW.Amber, size = 9.sp, weight = FontWeight.Black)
            }
        }
    }
}

// ---------------------------------------------------------------------------- 얼굴 2 · 초대형 스피드

@Composable
private fun BigSpeedFace(live: LiveState, unit: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            WText(Format.elapsed(live.elapsedSec), color = KW.Yellow, size = 10.sp, weight = FontWeight.Black)
            if (live.paused) {
                WText("일시정지", color = KW.Amber, size = 9.sp, weight = FontWeight.Black)
            }
        }

        Box(
            modifier = Modifier
                .width(148.dp)
                .height(92.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WText(
                    Format.speedText(live.speedKts, unit),
                    color = KW.Black,
                    size = 43.sp,
                    weight = FontWeight.Black
                )
                WText(Format.unitLabel(unit), color = Color(0xFF0E7490), size = 11.sp, weight = FontWeight.Black)
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(KW.Yellow)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            val hr = if (live.hrBpm > 0) "  ♥ " + live.hrBpm else ""
            WText(
                "최고 " + Format.speedText(live.maxKts, unit) + hr,
                color = KW.Black,
                size = 9.5.sp,
                weight = FontWeight.Black
            )
        }
    }
}

// ---------------------------------------------------------------------------- 얼굴 3 · 프로 데이터

@Composable
private fun ProFace(live: LiveState, unit: String) {
    val foiling = live.speedKts >= 8f && !live.paused
    val spColor = if (live.paused) KW.TextDim else SpeedColors.atKts(live.speedKts)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 22.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(
            Format.elapsed(live.elapsedSec) + (if (live.paused) " · 일시정지" else ""),
            color = KW.TextDim,
            size = 8.5.sp,
            weight = FontWeight.Bold
        )
        WText(Format.speedText(live.speedKts, unit), color = spColor, size = 33.sp, weight = FontWeight.Black)
        WText(
            Format.unitLabel(unit) + (if (foiling) " · 포일링 중 ✈" else ""),
            color = if (foiling) KW.Teal else KW.TextDim,
            size = 8.5.sp,
            weight = FontWeight.Bold
        )

        Spacer(Modifier.height(5.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile("최고", Format.speedText(live.maxKts, unit), KW.Orange, Modifier.weight(1f))
            ProTile("평균", Format.speedText(live.avgKts, unit), KW.Text, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile("거리", Format.distShort(live.distM, unit), KW.Text, Modifier.weight(1f))
            ProTile("포일링", live.foilPct.toString() + "%", KW.Text, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        val hr = if (live.hrBpm > 0) "♥ " + live.hrBpm + " bpm · " else ""
        WText(hr + Format.heading(live.headingDeg), color = KW.TextDim, size = 8.5.sp, weight = FontWeight.Bold)
    }
}

@Composable
private fun ProTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(KW.Tile)
            .border(1.dp, KW.BorderSoft, RoundedCornerShape(9.dp))
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WText(label, color = KW.TextDim, size = 7.5.sp, weight = FontWeight.Bold)
        WText(value, color = valueColor, size = 12.5.sp, weight = FontWeight.Black)
    }
}

// ---------------------------------------------------------------------------- 페이지 3 · 롤링 베스트

@Composable
private fun BestSpeedsPage(live: LiveState, unit: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 26.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText("롤링 베스트 · 이번 세션", color = KW.Teal, size = 9.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BestTile("2초", live.best2s, unit, Modifier.weight(1f))
            BestTile("5초", live.best5s, unit, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BestTile("10초", live.best10s, unit, Modifier.weight(1f))
            BestTile("20초", live.best20s, unit, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BestTile("100m", live.best100m, unit, Modifier.weight(1f))
            BestTile("500m", live.best500m, unit, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        WText(
            "PB " + Format.speedText(live.pbBeforeKts, unit) + " " + Format.unitLabel(unit) + "  →  지금 최고 " + Format.speedText(live.maxKts, unit),
            color = if (live.maxKts > live.pbBeforeKts && live.maxKts > 0f) KW.Amber else KW.TextDim,
            size = 8.sp,
            weight = FontWeight.Bold
        )
    }
}

@Composable
private fun BestTile(label: String, kts: Float?, unit: String, modifier: Modifier = Modifier) {
    val v: Float? = if (kts != null && !kts.isNaN()) kts else null
    val valueColor = if (v != null) SpeedColors.atKts(v) else KW.LockDim
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(KW.Tile)
            .border(1.dp, KW.BorderSoft, RoundedCornerShape(9.dp))
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WText(label, color = KW.TextDim, size = 7.5.sp, weight = FontWeight.Bold)
        WText(Format.speedTextOrDash(v, unit), color = valueColor, size = 12.5.sp, weight = FontWeight.Black)
    }
}

// ---------------------------------------------------------------------------- 패들 페이지 (SUP · 카약 · 서프스키 · 조정)

@Composable
private fun PaddleFace(live: LiveState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 18.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(
            "패들 · 페이스" + (if (live.paused) " · 일시정지" else ""),
            color = KW.Teal,
            size = 8.sp,
            weight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WText(
                Format.pace(live.paceSecPerKm),
                color = if (live.paused) KW.TextDim else KW.Text,
                size = 26.sp,
                weight = FontWeight.Black
            )
            WText(
                "/km",
                color = KW.TextDim,
                size = 9.sp,
                weight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        WText(
            "실시간 spm " + live.spm,
            color = KW.Sky,
            size = 8.5.sp,
            weight = FontWeight.Bold
        )

        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile("평균 페이스", Format.pace(live.avgPaceSecPerKm), KW.Text, Modifier.weight(1f))
            ProTile("이동 페이스", Format.pace(live.movingPaceSecPerKm), KW.Text, Modifier.weight(1f))
        }
        Spacer(Modifier.height(3.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile("최고 페이스", Format.pace(live.bestPaceSecPerKm), KW.Orange, Modifier.weight(1f))
            ProTile("평균 spm", live.avgSpm.toString(), KW.Text, Modifier.weight(1f))
        }
        Spacer(Modifier.height(3.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile("총 스트로크", live.strokes.toString(), KW.Text, Modifier.weight(1f))
            ProTile(
                "스트로크당 거리",
                if (live.distPerStrokeM > 0.0) String.format(Locale.US, "%.2f m", live.distPerStrokeM) else "—",
                KW.Text,
                Modifier.weight(1f)
            )
        }
    }
}

// ---------------------------------------------------------------------------- 서핑 페이지 (Surf · SUPFoil · ProneFoil · Wakesurf)

@Composable
private fun SurfFace(live: LiveState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 20.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(
            "서핑 · 총 파도 수" + (if (live.paused) " · 일시정지" else ""),
            color = KW.Teal,
            size = 8.5.sp,
            weight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            WText(
                live.waves.toString(),
                color = if (live.inWave) KW.Sky else KW.Text,
                size = 32.sp,
                weight = FontWeight.Black
            )
            WText(
                "개",
                color = KW.TextDim,
                size = 10.sp,
                weight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }
        WText(
            if (live.inWave) "🌊 파도 타는 중!" else "세션 타임 " + Format.elapsed(live.elapsedSec),
            color = if (live.inWave) KW.Sky else KW.TextDim,
            size = 8.sp,
            weight = FontWeight.Bold
        )

        Spacer(Modifier.height(5.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile(
                "가장 긴 파도",
                if (live.longestWaveM > 0.0) Math.round(live.longestWaveM).toString() + " m" else "—",
                KW.Text,
                Modifier.weight(1f)
            )
            ProTile("최고 속도 km/h", Format.kmhText(live.maxKts), KW.Orange, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.width(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            ProTile("서핑 시간", Format.elapsed(live.surfSec), KW.Sky, Modifier.weight(1f))
            ProTile("세션 타임", Format.elapsed(live.elapsedSec), KW.Text, Modifier.weight(1f))
        }
    }
}

// ---------------------------------------------------------------------------- 페이지 4 · 2×2 컨트롤

@Composable
private fun ControlsPage(
    live: LiveState,
    onEnd: () -> Unit,
    onPauseResume: () -> Unit,
    onLock: () -> Unit,
    onBack: () -> Unit
) {
    var endArmed by remember { mutableStateOf(false) }
    LaunchedEffect(endArmed) {
        if (endArmed) {
            delay(3000L)
            endArmed = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 26.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText("컨트롤", color = KW.Teal, size = 9.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CtrlBtn(
                label = if (endArmed) "정말 종료?" else "종료",
                icon = "■",
                tint = KW.Red,
                onClick = {
                    if (endArmed) {
                        endArmed = false
                        onEnd()
                    } else {
                        endArmed = true
                    }
                }
            )
            CtrlBtn(
                label = if (live.paused) "재개" else "일시정지",
                icon = if (live.paused) "▶" else "II",
                tint = KW.Amber,
                onClick = onPauseResume
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CtrlBtn(label = "화면 잠금", icon = "🔒", tint = KW.Teal, onClick = onLock)
            CtrlBtn(label = "뒤로", icon = "‹", tint = KW.TextDim, onClick = onBack)
        }

        if (endArmed) {
            Spacer(Modifier.height(4.dp))
            WText("3초 안에 한 번 더 누르면 저장하고 종료", color = KW.Red, size = 7.5.sp, weight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CtrlBtn(label: String, icon: String, tint: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .size(61.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(tint.copy(alpha = 0.16f))
            .border(1.2.dp, tint.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(icon, color = tint, size = 14.sp, weight = FontWeight.Black)
        WText(label, color = KW.Text, size = 8.5.sp, weight = FontWeight.ExtraBold)
    }
}
