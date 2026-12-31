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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Gear
import com.krwind.wear.data.GearLog
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.SessionSummary
import com.krwind.wear.data.Sports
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
 *      · 서핑 종목(Surf · SUPFoil · ProneFoil · Wakesurf): 총 파도 수 · 가장 긴 파도 · 최고 속도(km/h) · 서핑 시간 · 전체 시간
 *    행을 터치하면 상세(포일링% · 포인트 수 · 롤링 베스트 · 트림 메모 · GPX 파일명)를 펼친다.
 */
@Composable
fun HistoryScreen(prefs: AppPrefs, live: LiveState, onInner: (Boolean) -> Unit, onBack: () -> Unit) {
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

    // 폰으로 보내기 화면이 열려 있으면 목록 대신 그것만 보여 준다
    var sharing by remember { mutableStateOf<SessionSummary?>(null) }
    val target = sharing
    LaunchedEffect(target != null) { onInner(target != null) }
    if (target != null) {
        ShareScreen(picked = target, all = sessions, unit = unit, onClose = { sharing = null })
        return
    }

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
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    HText("활동 기록 · " + sessions.size + "개", color = KW.Teal, size = 16.sp, weight = FontWeight.Bold)
                }
            }

            // ---- 종료 직후 요약 카드 (방금 저장한 세션) ----
            val saved = if (live.savedSessionId != null) sessions.firstOrNull { it.id == live.savedSessionId } else null
            if (saved != null) {
                item { SavedSummaryCard(saved, unit) }
                // 요약 카드가 길어지면 목록이 중간부터 보여서 따로 둔다
                if (saved.gearLog.size > 1) item { Column(horizontalAlignment = Alignment.CenterHorizontally) { GearParts(saved, unit) } }
                item { SendPill { sharing = saved } }
            } else if (live.savedMessage.isNotBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KW.Teal.copy(alpha = 0.18f))
                            .border(1.dp, KW.Teal, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        HText(live.savedMessage, color = KW.Teal, size = 13.sp, weight = FontWeight.Bold)
                    }
                }
            }

            item { SmallPill("‹ 종목 선택", onClick = onBack) }

            if (loaded && sessions.isEmpty()) {
                item {
                    HText(
                        "아직 기록이 없어요.\n한 번 타고 오면\n여기에 쌓여요!",
                        color = KW.TextDim,
                        size = 14.sp,
                        weight = FontWeight.Bold,
                        maxLines = 4
                    )
                }
            }

            items(sessions.size) { i ->
                val s = sessions[i]
                HistoryRow(
                    summary = s,
                    unit = unit,
                    expanded = expandedId == s.id,
                    onSend = { sharing = s },
                    onClick = { expandedId = if (expandedId == s.id) null else s.id }
                )
            }
        }
    }
}

/** 타는 중에 장비를 바꿨으면 장비마다 나눠서 보여 준다 */
@Composable
private fun GearParts(summary: SessionSummary, unit: String) {
    val log = summary.gearLog.takeIf { it.size > 1 } ?: return
    val names = remember(log) { GearLog.names(log) }
    val foil = Sports.byKey(summary.sportKey).foilSport && summary.sportKey != "Windsurf"
    val best = log.indices.maxByOrNull { log[it].maxKts } ?: 0
    Spacer(Modifier.height(4.dp))
    HText("장비별 기록", color = KW.Teal, size = 14.sp, weight = FontWeight.Black)
    log.indices.chunked(2).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { i ->
                val x = log[i]
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(KW.Tile)
                        .border(1.5.dp, if (i == best) KW.Teal else KW.BorderSoft, RoundedCornerShape(14.dp))
                        .padding(vertical = 5.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HText(names[i], size = 13.sp, weight = FontWeight.Black)
                    HText(if (x.sec >= 60L) Math.round(x.sec / 60.0).toString() + "분" else x.sec.toString() + "초", color = KW.TextDim, size = 11.sp, weight = FontWeight.Bold)
                    HText(Format.speedText(x.maxKts, unit), color = KW.Orange, size = 20.sp, weight = FontWeight.Black)
                    HText("최고 " + Format.unitLabel(unit), color = KW.TextMid, size = 10.5.sp, weight = FontWeight.Bold)
                    HText(Format.distText(x.distM, unit), size = 13.sp, weight = FontWeight.ExtraBold)
                    if (foil) HText("포일링 " + x.foilPct + "%", color = KW.Teal, size = 12.sp, weight = FontWeight.ExtraBold)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(4.dp))
}

/** 이 기록에서 쓴 배터리 (예전 기록에는 없다) */
@Composable
private fun BatteryLines(summary: SessionSummary) {
    val b = summary.battery ?: return
    HText(b.line(), color = KW.Amber, size = 16.sp, weight = FontWeight.ExtraBold)
    HText(b.detail(), color = KW.TextMid, size = 13.sp, weight = FontWeight.Bold)
}

@Composable
private fun SendPill(onClick: () -> Unit) {
    SmallPill("폰으로 보내기", background = KW.Teal, borderColor = KW.Teal, textColor = KW.Ink, textSize = 17.sp, onClick = onClick)
}

/** 기록 화면용 글자 — 길면 자르지 않고 다음 줄로 넘긴다. */
@Composable
private fun HText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = KW.Text,
    size: TextUnit = 13.sp,
    weight: FontWeight = FontWeight.Medium,
    align: TextAlign = TextAlign.Center,
    maxLines: Int = 3
) = WText(text, modifier, color, size, weight, align, maxLines)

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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HText("✓ 저장 완료 · " + summary.sportName, color = KW.Teal, size = 14.sp, weight = FontWeight.ExtraBold)
        HText(
            Format.dateTime(summary.startTs),
            color = KW.TextDim,
            size = 12.sp,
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
            HText(
                "평균 " + Format.kmhAsUnit(p.avgKmh, unit) + " " + Format.unitLabel(unit) +
                    " · 이동 " + Format.kmhAsUnit(p.movingKmh, unit) +
                    " · 최고 " + Format.kmhAsUnit(p.maxKmh, unit),
                color = KW.TextMid,
                size = 11.5.sp,
                weight = FontWeight.Bold
            )
            HText(
                "이동 " + Format.elapsed(p.movingSec) + " · 거리 " + Format.distText(summary.distM, unit) + " · 최대 spm " + Math.round(p.maxSpm),
                color = KW.TextDim,
                size = 11.5.sp,
                weight = FontWeight.Bold
            )
            if (p.strokes == 0) {
                HText("스트로크가 감지되지 않았어요 · 노 젓는 쪽 손목에 차 보세요", color = KW.TextDim, size = 11.sp, weight = FontWeight.Bold)
            }
        } else if (sf != null) {
            // ---- 서핑 종목: 총 파도 수 · 가장 긴 파도(m) · 최고 속도(km/h) · 서핑 시간 · 전체 시간 ----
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
                SumTile("전체 시간", Format.elapsed(sf.sessionSec), KW.Text, Modifier.weight(1f))
                SumTile(
                    "가장 긴 파도 시간",
                    if (sf.longestWaveSec > 0f) Format.elapsed(sf.longestWaveSec.roundToLong()) else "—",
                    KW.Text,
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            HText(
                "거리 " + Format.distText(summary.distM, unit) + " · 평균 " + Format.speedText(summary.avgKts, unit) + " " + Format.unitLabel(unit) +
                    " · 파도는 최고 속도의 42% 이상 구간(5초 · 25m 이상)",
                color = KW.TextDim,
                size = 11.sp,
                weight = FontWeight.Bold,
                maxLines = 4
            )
            if (sf.waves == 0) {
                HText("파도 구간이 감지되지 않았어요", color = KW.TextDim, size = 11.5.sp, weight = FontWeight.Bold)
            }
        } else {
            // ---- 기존 종목(윈드포일 · 윈드서핑 · 윙포일 등) 요약 그대로 ----
            HText(
                Format.elapsed(summary.elapsedSec) + " · " + Format.distText(summary.distM, unit),
                color = KW.TextMid,
                size = 15.sp,
                weight = FontWeight.Bold
            )
            HText(
                "최고 " + Format.speedText(summary.maxKts, unit) + " " + Format.unitLabel(unit),
                color = maxColor,
                size = 18.sp,
                weight = FontWeight.Black
            )
            HText(
                "평균 " + Format.speedText(summary.avgKts, unit) + " · 포일링 " + summary.foilPct + "%",
                color = KW.TextMid,
                size = 13.sp,
                weight = FontWeight.Bold
            )
            val b = summary.best.upTo(summary.maxKts)
            HText(
                "2초 " + Format.speedTextOrDash(b.best2sKts, unit) +
                    " · 5초 " + Format.speedTextOrDash(b.best5sKts, unit) +
                    " · 10초 " + Format.speedTextOrDash(b.best10sKts, unit),
                color = KW.TextDim,
                size = 11.5.sp,
                weight = FontWeight.Bold
            )
        }
        BatteryLines(summary)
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
        HText(label, color = KW.TextDim, size = fitSp(label, 76f, 12f), weight = FontWeight.Bold)
        HText(value, color = valueColor, size = fitSp(value, 74f, 18f), weight = FontWeight.Black)
    }
}

// ---------------------------------------------------------------------------- 기록 목록 행

@Composable
private fun HistoryRow(summary: SessionSummary, unit: String, expanded: Boolean, onSend: () -> Unit, onClick: () -> Unit) {
    val maxColor = SpeedColors.atKts(summary.maxKts)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(KW.Surface)
            .border(1.dp, if (expanded) KW.Teal else KW.Border, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                HText(
                    summary.sportName + " · " + Format.dateTime(summary.startTs),
                    color = KW.Text,
                    size = 15.sp,
                    weight = FontWeight.ExtraBold,
                    align = TextAlign.Start
                )
                HText(
                    Format.elapsed(summary.elapsedSec) + " · " + Format.distText(summary.distM, unit) +
                        " · 평균 " + Format.speedText(summary.avgKts, unit),
                    color = KW.TextDim,
                    size = 11.5.sp,
                    weight = FontWeight.Bold,
                    align = TextAlign.Start
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                HText(
                    Format.speedText(summary.maxKts, unit) + " " + Format.unitLabel(unit),
                    color = maxColor,
                    size = 18.sp,
                    weight = FontWeight.Black,
                    align = TextAlign.End
                )
                if (summary.pbBroken) {
                    HText("최고 갱신!", color = KW.Amber, size = 11.5.sp, weight = FontWeight.Black, align = TextAlign.End)
                } else if (summary.trimSuggested) {
                    HText("트림 권장", color = KW.Orange, size = 11.5.sp, weight = FontWeight.Black, align = TextAlign.End)
                }
            }
        }

        if (expanded) {
            Spacer(Modifier.height(6.dp))
            SendPill(onSend)
            Spacer(Modifier.height(6.dp))
            GearParts(summary, unit)
            val gearText = if (summary.gearLog.size > 1) "" else Gear.shortText(summary.gear)
            if (gearText.isNotEmpty()) HText(gearText, color = KW.Teal, size = 14.sp, weight = FontWeight.ExtraBold)
            BatteryLines(summary)
            val b = summary.best.upTo(summary.maxKts)
            HText(
                "포일링 " + summary.foilPct + "% · " + summary.pointCount + "포인트 · 이전 최고 " +
                    Format.speedText(summary.pbAtStartKts, unit) + " " + Format.unitLabel(unit),
                color = KW.TextMid,
                size = 12.sp,
                weight = FontWeight.Bold
            )
            HText(
                "최고 2초 " + Format.speedTextOrDash(b.best2sKts, unit) +
                    " · 5초 " + Format.speedTextOrDash(b.best5sKts, unit) +
                    " · 10초 " + Format.speedTextOrDash(b.best10sKts, unit),
                color = KW.TextMid,
                size = 11.5.sp,
                weight = FontWeight.Bold
            )
            HText(
                "20초 " + Format.speedTextOrDash(b.best20sKts, unit) +
                    " · 100m " + Format.speedTextOrDash(b.best100mKts, unit) +
                    " · 500m " + Format.speedTextOrDash(b.best500mKts, unit),
                color = KW.TextMid,
                size = 11.5.sp,
                weight = FontWeight.Bold
            )

            val p = summary.paddle
            if (p != null) {
                HText(
                    "평균 페이스 " + Format.pace(p.avgPaceSecPerKm) + " · 이동 " + Format.pace(p.movingPaceSecPerKm) +
                        " · 최고 " + Format.pace(p.bestPaceSecPerKm),
                    color = KW.Sky,
                    size = 12.sp,
                    weight = FontWeight.Bold
                )
                HText(
                    "평균 spm " + Math.round(p.avgSpm) + " · 총 스트로크 " + p.strokes +
                        " · 스트로크당 " + String.format(Locale.US, "%.2f", p.distPerStrokeM) + " m",
                    color = KW.TextMid,
                    size = 11.5.sp,
                    weight = FontWeight.Bold
                )
            }

            val sf = summary.surf
            if (sf != null) {
                HText(
                    "파도 " + sf.waves + "개 · 가장 긴 파도 " + Math.round(sf.longestWaveM) + " m · 최고 " +
                        String.format(Locale.US, "%.1f", sf.maxKmh) + " km/h",
                    color = KW.Sky,
                    size = 12.sp,
                    weight = FontWeight.Bold
                )
                HText(
                    "서핑 시간 " + Format.elapsed(sf.surfSec.roundToLong()) + " · 전체 시간 " + Format.elapsed(sf.sessionSec),
                    color = KW.TextMid,
                    size = 11.5.sp,
                    weight = FontWeight.Bold
                )
            }

            if (summary.trimSuggested && summary.trimNote != null) {
                HText("⚠ " + summary.trimNote, color = KW.Amber, size = 11.5.sp, weight = FontWeight.Bold, maxLines = 4)
            }
            if (summary.water == false) HText("물 위에서 탄 기록이 아닌 것 같아 랭킹에 안 올렸어요", color = KW.Amber, size = 11.5.sp, weight = FontWeight.Bold, maxLines = 4)
            HText("GPX: " + summary.gpxFileName, color = KW.LockDim, size = 11.sp, weight = FontWeight.Bold)
        }
    }
}
