package com.krwind.wear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.krwind.wear.util.Ambient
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
private const val PAGE_PADDLE2 = "paddle2"
private const val PAGE_SURF = "surf"
private const val PAGE_CONTROLS = "controls"

/**
 * 스와이프 페이지 순서.
 *  기본: 클래식 · 초대형 · 프로 · 베스트 · 컨트롤 (기존과 동일)
 *  패들 종목(SUP · Kayak · Surfski · Rowing): + 패들 2장(페이스 크게 · 자세히)
 *  서핑 종목(Surf · SUPFoil · ProneFoil · Wakesurf): + 서핑(파도)
 */
private fun pagesFor(sport: Sport): List<String> {
    val out = ArrayList<String>(7)
    out.add(PAGE_CLASSIC)
    out.add(PAGE_BIGSPEED)
    out.add(PAGE_PRO)
    out.add(PAGE_BEST)
    if (Sports.isPaddle(sport.key)) {
        out.add(PAGE_PADDLE)
        out.add(PAGE_PADDLE2)
    }
    if (Sports.isSurfWave(sport.key)) out.add(PAGE_SURF)
    out.add(PAGE_CONTROLS)
    return out
}

/**
 * 3) 기록 화면 — HorizontalPager 로 좌우 스와이프:
 *     0 클래식 / 1 초대형 스피드 / 2 프로 데이터 / 3 롤링 베스트 / (패들 · 서핑) / 컨트롤
 *    컨트롤: 종료(1초 누르기) · 화면 잠금(물방울 터치 잠금, 길게 눌러 해제) · 일시정지
 *    패들 · 서핑 종목은 페이스 · 스트로크 / 파도 페이지가 자동으로 끼워지고 첫 화면이 된다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordingScreen(
    sport: Sport,
    prefs: AppPrefs,
    live: LiveState,
    lockOnStart: Boolean,
    onBack: () -> Unit,
    onStopped: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val unit = prefs.unit

    // GO 로 막 시작했으면 바로 잠근 상태로 연다
    var locked by remember { mutableStateOf(lockOnStart) }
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

    // 기본은 손목을 들 때만 켜지고, 설정에서 고르면 계속 켜 둔다. 화면이 꺼져도 기록은 서비스가 이어 간다.
    DisposableEffect(Unit) {
        view.keepScreenOn = prefs.screenAlwaysOn
        onDispose { view.keepScreenOn = false }
    }

    val scope = rememberCoroutineScope()
    val controlsPage = pages.indexOf(PAGE_CONTROLS)
    var lastFace by remember(sport.key) { mutableStateOf(startPage) }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != controlsPage) lastFace = pagerState.currentPage
    }

    BackHandler {
        if (!locked || !everRecording) onBack()
    }

    if (Ambient.on && live.recording) {
        AmbientFace(live, unit)
        return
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
                    PAGE_PADDLE2 -> PaddleDetailPage(live)
                    PAGE_SURF -> SurfFace(live)
                    else -> ControlsPage(
                        live = live,
                        onEnd = { context.sendKrWindAction(ACTION_STOP) },
                        onPauseResume = {
                            context.sendKrWindAction(if (live.paused) ACTION_RESUME else ACTION_PAUSE)
                        },
                        onLock = {
                            // 잠그면 마지막에 보던 기록 화면으로 돌아간다
                            locked = true
                            scope.launch { pagerState.scrollToPage(lastFace) }
                        }
                    )
                }
            }

            if (!locked) PagerDots(
                count = pages.size,
                current = pagerState.currentPage,
                onLight = pages[pagerState.currentPage] == PAGE_BIGSPEED,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
            )

            BuzzFlash(
                live = live,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            )
        }

        // 물방울 터치 잠금 — 투명한 판으로 덮어 페이지 스와이프·버튼 터치를 막는다
        if (locked && everRecording) {
            LockOverlay(onUnlock = {
                // 푸는 이유는 대개 멈추거나 끝내려는 것이라 바로 컨트롤 화면을 보여 준다
                locked = false
                scope.launch { pagerState.scrollToPage(controlsPage) }
            })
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
        WText(sportName + " · 기록 시작 중…", color = KW.Teal, size = 16.sp, weight = FontWeight.ExtraBold)
        WText("GPS 연결 준비", color = KW.TextDim, size = 14.sp, weight = FontWeight.Bold)
        if (errorText.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            WText(errorText, color = KW.Red, size = 13.sp, weight = FontWeight.Bold, maxLines = 2)
        } else if (waited) {
            Spacer(Modifier.height(4.dp))
            WText("지연되면 위치 권한을 확인하세요", color = KW.Amber, size = 13.sp, weight = FontWeight.Bold, maxLines = 2)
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
            WText(live.buzzText, color = KW.Ink, size = 14.sp, weight = FontWeight.Black)
        }
    }
}

/**
 * 잠금 — 보던 기록 화면은 그대로 보이고, 터치만 막는다.
 * 물방울 · 소매가 닿아도 아무 일도 없고, 1초 길게 누르면 풀린다. 짧게 닿으면 푸는 방법을 잠깐 알려 준다.
 */
@Composable
private fun LockOverlay(onUnlock: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val hold = remember { Animatable(0f) }
    var hint by remember { mutableStateOf(true) }
    var touch by remember { mutableStateOf(0) }
    val unlock by rememberUpdatedState(onUnlock)

    LaunchedEffect(touch) {
        hint = true
        delay(2500L)
        hint = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    touch++
                    val job = scope.launch {
                        hold.snapTo(0f)
                        hold.animateTo(1f, tween(1000, easing = LinearEasing))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        unlock()
                    }
                    tryAwaitRelease()
                    if (hold.value < 1f) {
                        job.cancel()
                        scope.launch { hold.animateTo(0f, tween(180)) }
                    }
                })
            }
    ) {
        // 누르는 동안 테두리가 차오른다
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (hold.value > 0f) {
                val w = size.width * 0.05f
                drawArc(
                    color = KW.Teal, startAngle = 270f, sweepAngle = 360f * hold.value, useCenter = false,
                    topLeft = Offset(w / 2f, w / 2f), size = Size(size.width - w, size.height - w),
                    style = Stroke(width = w, cap = StrokeCap.Round)
                )
            }
        }
        if (hint) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(KW.Ink)
                    .padding(top = 6.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                WText("🔒 꾹 눌러 풀기", color = KW.Text, size = 17.sp, weight = FontWeight.ExtraBold)
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(KW.Ink)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                WText("🔒", size = 9.sp)
            }
        }
    }
}

/**
 * 손목을 내렸을 때의 어두운 화면(AOD). 약 1분마다만 새로 그리므로 지금 속도는 보여 주지 않는다
 * (지난 속도를 지금 속도로 착각하지 않게). 손목을 들면 원래 화면이 나온다.
 */
@Composable
private fun AmbientFace(live: LiveState, unit: String) {
    val tick = Ambient.tick
    val shown = remember(tick, live.paused) { live }
    // 같은 자리에 오래 켜 두면 화면에 자국이 남을 수 있어 1분마다 조금씩 옮긴다
    val dx = intArrayOf(0, 4, 0, -4)[tick % 4]
    val dy = intArrayOf(-4, 0, 4, 0)[tick % 4]
    val minutes = shown.elapsedSec / 60
    val time = if (minutes >= 60) (minutes / 60).toString() + "시간 " + (minutes % 60) + "분" else minutes.toString() + "분"
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(x = dx.dp, y = dy.dp)
        ) {
            WText(if (shown.paused) "일시정지" else "● 기록 중", color = Color(0xFFB8B8B8), size = 16.sp, weight = FontWeight.Medium)
            WText(time, color = Color(0xFFE0E0E0), size = fitSp(time, 150f, 38f), weight = FontWeight.Normal)
            WText(Format.distText(shown.distM, unit), color = Color(0xFFE0E0E0), size = 28.sp, weight = FontWeight.Normal)
            WText("최고 " + Format.speedText(shown.maxKts, unit) + " " + Format.unitLabel(unit), color = Color(0xFFB8B8B8), size = 18.sp, weight = FontWeight.Medium)
        }
    }
}

/** GPS 를 찾는 동안에는 0.0 대신 -- (멈춘 것과 헷갈리지 않게). */
private fun speedOrDash(live: LiveState, unit: String): String =
    if (live.gpsLost && !live.paused) "--" else Format.speedText(live.speedKts, unit)

/** 속도 아래 한 줄: 일시정지 > GPS 찾는 중 > 포일링 > 단위 */
private fun statusLine(live: LiveState, unit: String): String = when {
    live.paused -> "일시정지"
    live.gpsLost -> "GPS 찾는 중…"
    live.speedKts >= 8f && Sports.byKey(live.sportKey).foilSport -> Format.unitLabel(unit) + " · 포일링"
    else -> Format.unitLabel(unit)
}

private fun statusColor(live: LiveState): Color = when {
    live.paused || live.gpsLost -> KW.Amber
    live.speedKts >= 8f && Sports.byKey(live.sportKey).foilSport -> KW.Teal
    else -> KW.TextMid
}

private fun headingOrDash(live: LiveState): String =
    if (live.gpsLost) "방향 --" else Format.headingKo(live.headingDeg)

// ---------------------------------------------------------------------------- 얼굴 1 · 클래식

@Composable
private fun ClassicFace(live: LiveState, unit: String) {
    val speedColor = if (live.paused) KW.TextDim else SpeedColors.atKts(live.speedKts)
    val curKmh = live.speedKts * KMH_FROM_KTS.toFloat()
    val maxKmh = live.maxKts * KMH_FROM_KTS.toFloat()
    val scale = max(30f, ((maxKmh * 1.2f) / 10f).toInt() * 10f + 10f)
    val frac = (curKmh / scale).coerceIn(0f, 1f)
    val maxFrac = (maxKmh / scale).coerceIn(0f, 1f)
    val sp = speedOrDash(live, unit)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = w * 0.06f
            val inset = stroke * 0.5f + w * 0.012f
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
            WText(Format.elapsed(live.elapsedSec), color = KW.Sky, size = 17.sp, weight = FontWeight.Bold)
            WText(sp, color = KW.Text, size = fitSp(sp, 146f, 66f), weight = FontWeight.Black)
            WText(statusLine(live, unit), color = statusColor(live), size = 14.sp, weight = FontWeight.Bold)
            WText(
                "최고 " + Format.speedText(live.maxKts, unit) + (if (live.hrBpm > 0) "  ♥" + live.hrBpm else ""),
                color = KW.Red,
                size = 17.sp,
                weight = FontWeight.ExtraBold
            )
            WText(headingOrDash(live), color = KW.TextMid, size = 13.sp, weight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------------------- 얼굴 2 · 초대형 스피드

/** 화면 전체가 하얀 판 — 햇빛 아래에서도 숫자만 크게 보인다. */
@Composable
private fun BigSpeedFace(live: LiveState, unit: String) {
    val sp = speedOrDash(live, unit)
    val waiting = live.paused || live.gpsLost
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (waiting) Color(0xFFFFE08A) else Color.White)
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(Format.elapsed(live.elapsedSec), color = KW.Black, size = 22.sp, weight = FontWeight.ExtraBold)
        WText(sp, color = KW.Black, size = fitSp(sp, 170f, 78f), weight = FontWeight.Black)
        WText(statusLine(live, unit), color = Color(0xFF0B4F92), size = 18.sp, weight = FontWeight.Black)
        val hr = if (live.hrBpm > 0) " ♥" + live.hrBpm else ""
        WText("최고 " + Format.speedText(live.maxKts, unit) + hr, color = Color(0xFFC41E12), size = 22.sp, weight = FontWeight.Black)
    }
}

// ---------------------------------------------------------------------------- 얼굴 3 · 한눈에

/** 위 절반은 속도, 아래는 화면 끝까지 닿는 칸. */
@Composable
private fun ProFace(live: LiveState, unit: String) {
    val sp = speedOrDash(live, unit)
    val spColor = if (live.paused || live.gpsLost) KW.TextMid else SpeedColors.atKts(live.speedKts)

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GAP)) {
        TopHalf(height = 104) {
            WText(Format.elapsed(live.elapsedSec), color = KW.Text, size = 17.sp, weight = FontWeight.ExtraBold)
            WText(sp, color = spColor, size = fitSp(sp, 164f, 50f), weight = FontWeight.Black)
            WText(statusLine(live, unit), color = statusColor(live), size = 14.sp, weight = FontWeight.Bold)
        }
        CellRow(Modifier.height(48.dp)) {
            Cell("최고", Format.speedText(live.maxKts, unit), KW.Orange, 46f, 24f, Modifier.weight(1f), start = 12)
            Cell(if (unit == "kmh") "거리 km" else "거리 NM", distNumber(live.distM, unit), KW.Text, 58f, 24f, Modifier.weight(1f))
            Cell("평균", Format.speedText(live.avgKts, unit), KW.Text, 46f, 24f, Modifier.weight(1f), end = 12)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CELL)
                .padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 포일 종목은 떠서 간 비율, 나머지는 진행 방향
            WText(
                if (Sports.byKey(live.sportKey).foilSport) "포일링 " + live.foilPct + "%" else headingOrDash(live),
                color = KW.Teal,
                size = 17.sp,
                weight = FontWeight.ExtraBold
            )
            if (live.hrBpm > 0) WText("♥ " + live.hrBpm, color = KW.TextMid, size = 13.sp, weight = FontWeight.Bold)
        }
    }
}

private val GAP = 2.dp
private val CELL = Color(0xFF16293A)

private fun distNumber(distM: Double, unit: String): String =
    String.format(Locale.US, "%.2f", if (unit == "kmh") distM / 1000.0 else distM / 1852.0)

@Composable
private fun TopHalf(height: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
        content = content
    )
}

@Composable
private fun CellRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GAP), content = content)
}

/**
 * 화면 끝까지 닿는 칸. 둥근 화면에 잘리지 않게 start · end 만큼 글자를 가운데 쪽으로 민다.
 */
@Composable
private fun Cell(
    label: String,
    value: String,
    valueColor: Color,
    maxWidth: Float,
    maxSize: Float,
    modifier: Modifier,
    start: Int = 0,
    end: Int = 0,
    arrangement: Arrangement.Vertical = Arrangement.Center
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CELL)
            .padding(start = start.dp, end = end.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = arrangement
    ) {
        WText(label, color = KW.TextMid, size = fitSp(label, maxWidth, 13f), weight = FontWeight.Bold)
        WText(value, color = valueColor, size = fitSp(value, maxWidth, maxSize), weight = FontWeight.Black)
    }
}

private class CellData(val label: String, val value: String, val color: Color)

/** 화면 전체를 3줄 × 2칸으로 채운다. */
@Composable
private fun SixCells(c: List<CellData>, footer: String, footerColor: Color) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GAP)) {
            CellRow(Modifier.height(64.dp)) {
                Cell(c[0].label, c[0].value, c[0].color, 52f, 25f, Modifier.weight(1f), start = 34, arrangement = Arrangement.Bottom)
                Cell(c[1].label, c[1].value, c[1].color, 52f, 25f, Modifier.weight(1f), end = 34, arrangement = Arrangement.Bottom)
            }
            CellRow(Modifier.height(56.dp)) {
                Cell(c[2].label, c[2].value, c[2].color, 80f, 30f, Modifier.weight(1f), start = 8)
                Cell(c[3].label, c[3].value, c[3].color, 80f, 30f, Modifier.weight(1f), end = 8)
            }
            CellRow(Modifier.weight(1f)) {
                Cell(c[4].label, c[4].value, c[4].color, 62f, 25f, Modifier.weight(1f), start = 24, arrangement = Arrangement.Top)
                Cell(c[5].label, c[5].value, c[5].color, 62f, 25f, Modifier.weight(1f), end = 24, arrangement = Arrangement.Top)
            }
        }
        WText(
            footer,
            color = footerColor,
            size = fitSp(footer, 88f, 13f),
            weight = FontWeight.ExtraBold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 13.dp)
        )
    }
}

// ---------------------------------------------------------------------------- 이번 최고 속도 (2 · 5 · 10 · 20초, 100 · 500m)

@Composable
private fun BestSpeedsPage(live: LiveState, unit: String) {
    fun cell(label: String, kts: Float?): CellData {
        val v: Float? = if (kts != null && !kts.isNaN()) kts else null
        return CellData(label, if (v == null) "--" else Format.speedText(v, unit), if (v != null) SpeedColors.atKts(v) else KW.TextDim)
    }
    val lost = live.gpsLost && !live.paused
    val newBest = live.maxKts > live.pbBeforeKts && live.maxKts > 0f
    SixCells(
        listOf(
            cell("2초 최고", live.best2s), cell("5초 최고", live.best5s),
            cell("10초 최고", live.best10s), cell("20초 최고", live.best20s),
            cell("100m", live.best100m), cell("500m", live.best500m)
        ),
        footer = when {
            lost -> "GPS 찾는 중…"
            newBest -> "내 최고 갱신!"
            else -> "내 최고 " + Format.speedText(live.pbBeforeKts, unit)
        },
        footerColor = if (lost || newBest) KW.Amber else KW.Teal
    )
}

// ---------------------------------------------------------------------------- 패들 (SUP · 카약 · 서프스키 · 조정)

@Composable
private fun PaddleFace(live: LiveState) {
    val lost = live.gpsLost && !live.paused
    val pace = if (lost) "--" else Format.pace(live.paceSecPerKm)
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GAP)) {
        TopHalf(height = 118) {
            WText(Format.elapsed(live.elapsedSec), color = KW.Sky, size = 19.sp, weight = FontWeight.ExtraBold)
            WText(pace, color = if (live.paused) KW.TextDim else KW.Text, size = fitSp(pace, 156f, 60f), weight = FontWeight.Black)
            WText(
                if (live.paused) "일시정지" else if (lost) "GPS 찾는 중…" else "1km 페이스",
                color = if (live.paused || lost) KW.Amber else KW.TextMid,
                size = 14.sp,
                weight = FontWeight.Bold
            )
        }
        CellRow(Modifier.weight(1f)) {
            Cell("분당 젓기", live.spm.toString(), KW.Sky, 62f, 29f, Modifier.weight(1f), start = 24, arrangement = Arrangement.Top)
            Cell("총 젓기", live.strokes.toString(), KW.Text, 62f, 29f, Modifier.weight(1f), end = 24, arrangement = Arrangement.Top)
        }
    }
}

@Composable
private fun PaddleDetailPage(live: LiveState) {
    SixCells(
        listOf(
            CellData("평균", Format.pace(live.avgPaceSecPerKm), KW.Text),
            CellData("최고", Format.pace(live.bestPaceSecPerKm), KW.Orange),
            CellData("이동 페이스", Format.pace(live.movingPaceSecPerKm), KW.Text),
            CellData("평균 젓기/분", live.avgSpm.toString(), KW.Text),
            CellData("총 젓기", live.strokes.toString(), KW.Text),
            CellData(
                "한 번에",
                if (live.distPerStrokeM > 0.0) String.format(Locale.US, "%.1fm", live.distPerStrokeM) else "—",
                KW.Text
            )
        ),
        footer = "페이스 · 젓기",
        footerColor = KW.Teal
    )
}

// ---------------------------------------------------------------------------- 서핑 (Surf · SUPFoil · ProneFoil · Wakesurf)

@Composable
private fun SurfFace(live: LiveState) {
    val lost = live.gpsLost && !live.paused
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(GAP)) {
        TopHalf(height = 95) {
            WText(
                when {
                    live.paused -> "일시정지"
                    lost -> "GPS 찾는 중…"
                    live.inWave -> "파도 타는 중!"
                    else -> Format.elapsed(live.elapsedSec)
                },
                color = if (live.paused || lost) KW.Amber else KW.Sky,
                size = 17.sp,
                weight = FontWeight.ExtraBold
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WText("파도", color = KW.TextMid, size = 20.sp, weight = FontWeight.Bold)
                WText(live.waves.toString(), color = if (live.inWave) KW.Sky else KW.Text, size = 54.sp, weight = FontWeight.Black)
                WText("개", color = KW.TextMid, size = 20.sp, weight = FontWeight.Bold)
            }
        }
        CellRow(Modifier.height(52.dp)) {
            Cell("가장 긴 파도", if (live.longestWaveM > 0.0) Math.round(live.longestWaveM).toString() + "m" else "—", KW.Text, 80f, 27f, Modifier.weight(1f), start = 8)
            Cell("최고 km/h", Format.kmhText(live.maxKts), KW.Orange, 80f, 27f, Modifier.weight(1f), end = 8)
        }
        CellRow(Modifier.weight(1f)) {
            Cell("서핑한 시간", Format.elapsed(live.surfSec), KW.Sky, 110f, 21f, Modifier.weight(1f), arrangement = Arrangement.Top)
        }
    }
}

// ---------------------------------------------------------------------------- 컨트롤 (큰 줄 세 개: 종료 · 화면 잠금 · 일시정지)

@Composable
private fun ControlsPage(
    live: LiveState,
    onEnd: () -> Unit,
    onPauseResume: () -> Unit,
    onLock: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val hold = remember { Animatable(0f) }
    var hint by remember { mutableStateOf(false) }
    val end by rememberUpdatedState(onEnd)

    LaunchedEffect(hint) {
        if (hint) {
            delay(2500L)
            hint = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 물방울이나 실수로 끝나지 않게 1초 동안 눌러야 끝난다. 누르는 동안 왼쪽부터 밝게 차오른다.
        CtrlRow(
            y = 22, height = 52, width = 156,
            background = Color(0xFFC62F33),
            label = if (hint || hold.value > 0f) "꾹 누르세요" else "종료",
            textColor = KW.Text,
            icon = { u -> drawRoundRect(Color.White, Offset(2f * u, 2f * u), Size(20f * u, 20f * u), CornerRadius(4f * u)) },
            fill = { hold.value },
            modifier = Modifier.pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        hold.snapTo(0f)
                        hold.animateTo(1f, tween(1000, easing = LinearEasing))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        end()
                    }
                    tryAwaitRelease()
                    if (hold.value < 1f) {
                        job.cancel()
                        hint = true
                        scope.launch { hold.animateTo(0f, tween(180)) }
                    }
                })
            }
        )
        CtrlRow(
            y = 78, height = 46, width = 192,
            background = Color(0xFF1B3245),
            label = "화면 잠금",
            textColor = KW.Text,
            icon = { u ->
                drawArc(
                    color = Color.White, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(6.5f * u, 2.5f * u), size = Size(11f * u, 14f * u), style = Stroke(width = 3f * u)
                )
                drawRoundRect(Color.White, Offset(2f * u, 9.5f * u), Size(20f * u, 14f * u), CornerRadius(3.5f * u))
            },
            modifier = Modifier.clickable(onClick = onLock)
        )
        CtrlRow(
            y = 128, height = 50, width = 156,
            background = if (live.paused) KW.Amber else KW.Teal,
            label = if (live.paused) "다시 시작" else "일시정지",
            textColor = KW.Ink,
            icon = { u ->
                if (live.paused) {
                    drawPath(Path().apply {
                        moveTo(4f * u, 1f * u)
                        lineTo(23f * u, 12f * u)
                        lineTo(4f * u, 23f * u)
                        close()
                    }, KW.Ink)
                } else {
                    drawRoundRect(KW.Ink, Offset(3f * u, 0f), Size(7f * u, 24f * u), CornerRadius(2f * u))
                    drawRoundRect(KW.Ink, Offset(14f * u, 0f), Size(7f * u, 24f * u), CornerRadius(2f * u))
                }
            },
            modifier = Modifier.clickable(onClick = onPauseResume)
        )
    }
}

/** 가운데 정렬된 알약 모양 줄. 아이콘은 24×24 칸에 직접 그리고, 세 줄의 아이콘 · 글자 시작 위치를 맞춘다. */
@Composable
private fun CtrlRow(
    y: Int,
    height: Int,
    width: Int,
    background: Color,
    label: String,
    textColor: Color,
    icon: DrawScope.(Float) -> Unit,
    modifier: Modifier,
    fill: () -> Float = { 0f }
) {
    val left = (200 - width) / 2
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .offset(x = left.dp, y = y.dp)
            .width(width.dp)
            .height(height.dp)
            .clip(RoundedCornerShape(50))
            .background(background)
            .drawBehind {
                val f = fill()
                if (f > 0f) drawRect(Color(0xFFFF7A6E), size = Size(size.width * f, size.height))
            }
            .then(modifier)
            .padding(start = (40 - left).dp)
    ) {
        Canvas(modifier = Modifier.width(24.dp).height(24.dp)) { icon(size.width / 24f) }
        Spacer(Modifier.width(9.dp))
        WText(label, color = textColor, size = fitSp(label, 98f, 25f), weight = FontWeight.Black, align = TextAlign.Start)
    }
}
