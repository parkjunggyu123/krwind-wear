package com.krwind.wear.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.service.LiveState
import com.krwind.wear.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 4) 활동 기록 화면 — tracks/index.json 의 저장 세션을 최신순으로 보여 준다.
 *    맨 위에는 방금 종료한 세션의 요약 카드(종료 요약 화면)가 뜬다.
 *      · 패들 종목(SUP · Kayak · Surfski · Rowing): 페이스 · spm · 총 스트로크 · 스트로크당 거리
 *      · 서핑 종목(Surf · SUPFoil · ProneFoil · Wakesurf): 총 파도 수 · 가장 긴 파도 · 최고 속도(km/h) · 서핑 시간 · 세션 타임
 *    행을 터치하면 상세(포일링% · 포인트 수 · 롤링 베스트 · 트림 메모 · GPX 파일명)를 펼친다.
 */
@Composable
fun HistoryScreen(prefs: AppPrefs, live: LiveState, onBack: () -> Unit) {
    val context = LocalContext.current
    val unit = prefs.unit

    var sessions by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    // 저장이 끝나면(savedSessionId · 메시지 변경) 목록을 다시 읽는다
    LaunchedEffect(live.savedSessionId, live.savedMessage) {
        sessions = withContext(Dispatchers.IO) { SessionStorage.loadIndex(context) }
        loaded = true
    }
    BackHandler { onBack() }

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
                    WText("활동 기록 · " + sessions.size + "개", color = KW.Teal, size = 11.sp, weight = FontWeight.Bold)
                    WText(
                        "저장 위치: Android/data/com.krwind.wear/files/tracks",
                        color = KW.TextDim,
                        size = 7.sp,
                        weight = FontWeight.Bold
                    )
                }
            }

            // ---- 종료 직후 요약 카드 (방금 저장한 세션) ----
            val saved = if (live.savedSessionId != null) sessions.firstOrNull { it.id == live.savedSessionId } else null
            if (saved != null) {
                item { SavedSummaryCard(saved, unit) }
            } else if (live.savedMessage.isNotBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KW.Teal.copy(alpha = 0.18f))
                            .border(1.dp, KW.Teal, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        WText(live.savedMessage, color = KW.Teal, size = 9.sp, weight = FontWeight.Bold)
                    }
                }
            }

            item { SmallPill("‹ 종목 선택", onClick = onBack) }

            if (loaded && sessions.isEmpty()) {
                item {
                    WText(
                        "저장된 기록이 아직 없습니다.\n종목 선택 → GO → 종료 하면 여기에 쌓입니다.",
                        color = KW.TextDim,
                        size = 9.5.sp,
                        weight = FontWeight.Bold,
                        maxLines = 3
                    )
                }
            }

            items(sessions.size) { i ->
                val s = sessions[i]
                HistoryRow(
                    summary = s,
                    unit = unit,
                    expanded = expandedId == s.id,
                    onClick = { expandedId = if (expandedId == s.id) null else s.id }
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------- 종료 요약 카드

@Composable
private fun SavedSummaryCard(summary: SessionSummary, unit: String) {
    val maxColor = SpeedColors.atKts(summary.maxKts)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(KW.Surface)
            .border(1.2.dp, KW.Teal, RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WText("✓ 저장 완료 · " + summary.sportName, color = KW.Teal, size = 9.5.sp, weight = FontWeight.ExtraBold)
        WText(
            Format.dateTime(summary.startTs) + " · " + Format.elapsed(summary.elapsedSec) + " · " + summary.pointCount + "포인트",
            color = KW.TextDim,
            size = 7.5.sp,
            weight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))

        val p = summary.paddle
        val sf = summary.surf
        if (p != null) {
            // ---- 패들 종목: 페이스 · spm · 총 스트로크 · 스트로크당 거리 ----
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SumTile("평균 페이스", Format.pace(p.avgPaceSecPerKm), KW.Text, Modifier.weight(1f))
                SumTile("이동 페이스", Format.pace(p.movingPaceSecPerKm), KW.Text, Modifier.weight(1f))
            }
            Spacer(Modifier.height(3.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SumTile("최고 페이스", Format.pace(p.bestPaceSecPerKm), KW.Orange, Modifier.weight(1f))
                SumTile("평균 spm", Math.round(p.avgSpm).toString(), KW.Text, Modifier.weight(1f))
            }
            Spacer(Modifier.height(3.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SumTile("총 스트로크", p.strokes.toString(), KW.Text, Modifier.weight(1f))
                SumTile(
                    "스트로크당 거리",
                    if (p.distPerStrokeM > 0.0) String.format(Locale.US, "%.2f m", p.distPerStrokeM) else "—",
                    KW.Text,
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            WText(
                "평균 " + Format.kmhAsUnit(p.avgKmh, unit) + " " + Format.unitLabel(unit) +
                    " · 이동 " + Format.kmhAsUnit(p.movingKmh, unit) +
                    " · 최고 " + Format.kmhAsUnit(p.maxKmh, unit),
                color = KW.TextMid,
                size = 7.5.sp,
                weight = FontWeight.Bold
            )
            WText(
                "이동 " + Format.elapsed(p.movingSec) + " · 거리 " + Format.distText(summary.distM, unit) + " · 최대 spm " + Math.round(p.maxSpm),
                color = KW.TextDim,
                size = 7.5.sp,
                weight = FontWeight.Bold
            )
            if (p.strokes == 0) {
                WText("스트로크가 감지되지 않았어요 · 노 젓는 쪽 손목에 차 보세요", color = KW.TextDim, size = 7.sp, weight = FontWeight.Bold)
            }
        } else if (sf != null) {
            // ---- 서핑 종목: 총 파도 수 · 가장 긴 파도(m) · 최고 속도(km/h) · 서핑 시간 · 세션 타임 ----
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SumTile("총 파도 수", sf.waves.toString() + "개", KW.Sky, Modifier.weight(1f))
                SumTile(
                    "가장 긴 파도",
                    if (sf.longestWaveM > 0.0) Math.round(sf.longestWaveM).toString() + " m" else "—",
                    KW.Text,
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SumTile("최고 속도", String.format(Locale.US, "%.1f km/h", sf.maxKmh), KW.Orange, Modifier.weight(1f))
                SumTile("서핑 시간", Format.elapsed(sf.surfSec.roundToLong()), KW.Sky, Modifier.weight(1f))
            }
            Spacer(Modifier.height(3.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SumTile("세션 타임", Format.elapsed(sf.sessionSec), KW.Text, Modifier.weight(1f))
                SumTile(
                    "가장 긴 파도 시간",
                    if (sf.longestWaveSec > 0f) Format.elapsed(sf.longestWaveSec.roundToLong()) else "—",
                    KW.Text,
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            WText(
                "거리 " + Format.distText(summary.distM, unit) + " · 평균 " + Format.speedText(summary.avgKts, unit) + " " + Format.unitLabel(unit) +
                    " · 파도는 최고 속도의 42% 이상 구간(5초 · 25m 이상)",
                color = KW.TextDim,
                size = 7.sp,
                weight = FontWeight.Bold,
                maxLines = 2
            )
            if (sf.waves == 0) {
                WText("파도 구간이 감지되지 않았어요", color = KW.TextDim, size = 7.5.sp, weight = FontWeight.Bold)
            }
        } else {
            // ---- 기존 종목(윈드포일 · 윈드서핑 · 윙포일 등) 요약 그대로 ----
            WText(
                Format.elapsed(summary.elapsedSec) + " · " + Format.distText(summary.distM, unit) + " · 평균 " + Format.speedText(summary.avgKts, unit) + " " + Format.unitLabel(unit),
                color = KW.TextMid,
                size = 8.5.sp,
                weight = FontWeight.Bold
            )
            WText(
                "최고 " + Format.speedText(summary.maxKts, unit) + " " + Format.unitLabel(unit) + " · 포일링 " + summary.foilPct + "%",
                color = maxColor,
                size = 10.sp,
                weight = FontWeight.Black
            )
            val b = summary.best
            WText(
                "베스트 2초 " + Format.speedTextOrDash(b.best2sKts, unit) +
                    " · 5초 " + Format.speedTextOrDash(b.best5sKts, unit) +
                    " · 10초 " + Format.speedTextOrDash(b.best10sKts, unit),
                color = KW.TextDim,
                size = 7.5.sp,
                weight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SumTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(KW.Tile)
            .border(1.dp, KW.BorderSoft, RoundedCornerShape(10.dp))
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WText(label, color = KW.TextDim, size = 7.sp, weight = FontWeight.Bold)
        WText(value, color = valueColor, size = 11.sp, weight = FontWeight.Black)
    }
}

// ---------------------------------------------------------------------------- 기록 목록 행

@Composable
private fun HistoryRow(summary: SessionSummary, unit: String, expanded: Boolean, onClick: () -> Unit) {
    val maxColor = SpeedColors.atKts(summary.maxKts)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(KW.Surface)
            .border(1.dp, if (expanded) KW.Teal else KW.Border, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                WText(
                    summary.sportName + " · " + Format.dateTime(summary.startTs),
                    color = KW.Text,
                    size = 10.sp,
                    weight = FontWeight.ExtraBold,
                    align = TextAlign.Start
                )
                WText(
                    Format.elapsed(summary.elapsedSec) + " · " + Format.distText(summary.distM, unit) +
                        " · 평균 " + Format.speedText(summary.avgKts, unit),
                    color = KW.TextDim,
                    size = 7.5.sp,
                    weight = FontWeight.Bold,
                    align = TextAlign.Start
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                WText(
                    Format.speedText(summary.maxKts, unit) + " " + Format.unitLabel(unit),
                    color = maxColor,
                    size = 12.sp,
                    weight = FontWeight.Black,
                    align = TextAlign.End
                )
                if (summary.pbBroken) {
                    WText("PB 갱신!", color = KW.Amber, size = 7.5.sp, weight = FontWeight.Black, align = TextAlign.End)
                } else if (summary.trimSuggested) {
                    WText("트림 권장", color = KW.Orange, size = 7.5.sp, weight = FontWeight.Black, align = TextAlign.End)
                }
            }
        }

        if (expanded) {
            Spacer(Modifier.height(4.dp))
            val b = summary.best
            WText(
                "포일링 " + summary.foilPct + "% · " + summary.pointCount + "포인트 · PB 이전 " +
                    Format.speedText(summary.pbAtStartKts, unit) + " " + Format.unitLabel(unit),
                color = KW.TextMid,
                size = 8.sp,
                weight = FontWeight.Bold
            )
            WText(
                "베스트 2초 " + Format.speedTextOrDash(b.best2sKts, unit) +
                    " · 5초 " + Format.speedTextOrDash(b.best5sKts, unit) +
                    " · 10초 " + Format.speedTextOrDash(b.best10sKts, unit),
                color = KW.TextMid,
                size = 7.5.sp,
                weight = FontWeight.Bold
            )
            WText(
                "20초 " + Format.speedTextOrDash(b.best20sKts, unit) +
                    " · 100m " + Format.speedTextOrDash(b.best100mKts, unit) +
                    " · 500m " + Format.speedTextOrDash(b.best500mKts, unit),
                color = KW.TextMid,
                size = 7.5.sp,
                weight = FontWeight.Bold
            )

            val p = summary.paddle
            if (p != null) {
                WText(
                    "평균 페이스 " + Format.pace(p.avgPaceSecPerKm) + " · 이동 " + Format.pace(p.movingPaceSecPerKm) +
                        " · 최고 " + Format.pace(p.bestPaceSecPerKm),
                    color = KW.Sky,
                    size = 8.sp,
                    weight = FontWeight.Bold
                )
                WText(
                    "평균 spm " + Math.round(p.avgSpm) + " · 총 스트로크 " + p.strokes +
                        " · 스트로크당 " + String.format(Locale.US, "%.2f", p.distPerStrokeM) + " m",
                    color = KW.TextMid,
                    size = 7.5.sp,
                    weight = FontWeight.Bold
                )
            }

            val sf = summary.surf
            if (sf != null) {
                WText(
                    "파도 " + sf.waves + "개 · 가장 긴 파도 " + Math.round(sf.longestWaveM) + " m · 최고 " +
                        String.format(Locale.US, "%.1f", sf.maxKmh) + " km/h",
                    color = KW.Sky,
                    size = 8.sp,
                    weight = FontWeight.Bold
                )
                WText(
                    "서핑 시간 " + Format.elapsed(sf.surfSec.roundToLong()) + " · 세션 타임 " + Format.elapsed(sf.sessionSec),
                    color = KW.TextMid,
                    size = 7.5.sp,
                    weight = FontWeight.Bold
                )
            }

            if (summary.trimSuggested && summary.trimNote != null) {
                WText("⚠ " + summary.trimNote, color = KW.Amber, size = 7.5.sp, weight = FontWeight.Bold, maxLines = 2)
            }
            WText("GPX: " + summary.gpxFileName, color = KW.LockDim, size = 7.sp, weight = FontWeight.Bold)
        }
    }
}
