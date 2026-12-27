package com.krwind.wear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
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
                    PAGE_PADDLE2 -> PaddleDetailPage(live)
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
        // 잠긴 채로 타는 시간이 길어서 속도와 시간을 크게 보여 준다
        val sp = speedOrDash(live, unit)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText("🔒 " + Format.elapsed(live.elapsedSec), color = KW.Teal, size = 18.sp, weight = FontWeight.Bold)
            WText(sp, color = KW.Text, size = fitSp(sp, 180f, 80f), weight = FontWeight.Black)
            WText(statusLine(live, unit), color = statusColor(live), size = 16.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            WText("길게 눌러 잠금 해제", color = KW.TextDim, size = 13.sp, weight = FontWeight.Bold)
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

// ---------------------------------------------------------------------------- 컨트롤 (가운데 일시정지 + 둘레 세 버튼)

private enum class Zone { PAUSE, END, LOCK, BACK }

private const val HUB_R = 48f      // 가운데 원 반지름 (화면 지름 200 기준)
private const val RING_IN = 53f    // 둘레 버튼 안쪽 반지름

/** 누른 자리가 어느 버튼인지: 가운데 원 / 위 = 종료 / 왼쪽 아래 = 잠금 / 오른쪽 아래 = 뒤로 */
private fun zoneAt(p: Offset, w: Float, h: Float): Zone {
    val x = (p.x - w / 2f) / w * 200f
    val y = (p.y - h / 2f) / w * 200f
    if (hypot(x, y) <= RING_IN - 2f) return Zone.PAUSE
    val deg = (Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 360.0) % 360.0
    return when {
        deg in 210.0..330.0 -> Zone.END
        deg in 90.0..210.0 -> Zone.LOCK
        else -> Zone.BACK
    }
}

@Composable
private fun ControlsPage(
    live: LiveState,
    onEnd: () -> Unit,
    onPauseResume: () -> Unit,
    onLock: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val hold = remember { Animatable(0f) }
    var pressed by remember { mutableStateOf<Zone?>(null) }
    var hint by remember { mutableStateOf(false) }
    val end by rememberUpdatedState(onEnd)
    val pause by rememberUpdatedState(onPauseResume)
    val lock by rememberUpdatedState(onLock)
    val back by rememberUpdatedState(onBack)

    LaunchedEffect(hint) {
        if (hint) {
            delay(2500L)
            hint = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onPress = { pos ->
                    val z = zoneAt(pos, size.width.toFloat(), size.height.toFloat())
                    pressed = z
                    if (z == Zone.END) {
                        // 물방울이나 실수로 끝나지 않게 1초 동안 눌러야 끝난다. 테두리가 차오르며 보여 준다.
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
                    } else if (tryAwaitRelease()) {
                        when (z) {
                            Zone.PAUSE -> pause()
                            Zone.LOCK -> lock()
                            else -> back()
                        }
                    }
                    pressed = null
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val u = size.width / 200f
            val c = Offset(size.width / 2f, size.height / 2f)
            val band = 100f - RING_IN
            val r = (RING_IN + band / 2f) * u
            fun seg(from: Float, color: Color, zone: Zone) {
                drawArc(
                    color = if (pressed == zone) lerp(color, Color.White, 0.22f) else color,
                    startAngle = from + 1.4f,
                    sweepAngle = 117.2f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = band * u)
                )
            }
            seg(210f, Color(0xFF6E1B22), Zone.END)
            seg(90f, Color(0xFF1B3245), Zone.LOCK)
            seg(330f, Color(0xFF1B3245), Zone.BACK)
            val hub = if (live.paused) KW.Amber else KW.Teal
            drawCircle(if (pressed == Zone.PAUSE) lerp(hub, Color.White, 0.35f) else hub, HUB_R * u, c)

            fun at(x: Float, y: Float) = Offset(c.x + x * u, c.y + y * u)
            fun rect(x: Float, y: Float, w: Float, h: Float, rad: Float, color: Color) =
                drawRoundRect(color, at(x, y), Size(w * u, h * u), CornerRadius(rad * u, rad * u))
            // 종료 ■
            rect(-8f, -92f, 16f, 16f, 3.5f, Color(0xFFFF8A80))
            // 가운데 ‖ 또는 ▶
            if (live.paused) {
                drawPath(Path().apply {
                    moveTo(at(-10f, -28f).x, at(-10f, -28f).y)
                    lineTo(at(16f, -12f).x, at(16f, -12f).y)
                    lineTo(at(-10f, 4f).x, at(-10f, 4f).y)
                    close()
                }, KW.Ink)
            } else {
                rect(-14f, -28f, 10f, 32f, 3f, KW.Ink)
                rect(4f, -28f, 10f, 32f, 3f, KW.Ink)
            }
            // 잠금 자물쇠
            drawArc(
                color = KW.Text, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = at(-72.5f, 15f), size = Size(11f * u, 13f * u), style = Stroke(width = 3f * u)
            )
            rect(-76f, 21.5f, 18f, 14f, 3f, KW.Text)
            // 뒤로 ‹
            drawPath(Path().apply {
                moveTo(at(71f, 16f).x, at(71f, 16f).y)
                lineTo(at(61f, 26f).x, at(61f, 26f).y)
                lineTo(at(71f, 36f).x, at(71f, 36f).y)
            }, KW.Text, style = Stroke(width = 4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // 길게 누르는 동안 테두리가 차오른다
            if (hold.value > 0f) {
                val pr = 95f * u
                drawArc(
                    color = Color(0xFFFF5449), startAngle = 270f, sweepAngle = 360f * hold.value, useCenter = false,
                    topLeft = Offset(c.x - pr, c.y - pr), size = Size(pr * 2f, pr * 2f),
                    style = Stroke(width = 9f * u, cap = StrokeCap.Round)
                )
            }
        }
        WText("종료", size = 18.sp, weight = FontWeight.ExtraBold, modifier = Modifier.offset(y = (-64).dp))
        WText("잠금", size = 18.sp, weight = FontWeight.ExtraBold, modifier = Modifier.offset(x = (-67).dp, y = 48.dp))
        WText("뒤로", size = 18.sp, weight = FontWeight.ExtraBold, modifier = Modifier.offset(x = 67.dp, y = 48.dp))
        val center = when {
            hint || hold.value > 0f -> "꾹 눌러 종료"
            live.paused -> "다시 시작"
            else -> "일시정지"
        }
        WText(center, color = KW.Ink, size = fitSp(center, 78f, 18f), weight = FontWeight.Black, modifier = Modifier.offset(y = 21.dp))
    }
}
