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

/**
 * 4) 활동 기록 화면 — tracks/index.json 의 저장 세션을 최신순으로 보여 준다.
 *    행을 터치하면 상세(포일링% · 포인트 수 · 롤링 베스트 · 트림 메모 · GPX 파일명)를 펼친다.
 */
@Composable
fun HistoryScreen(prefs: AppPrefs, live: LiveState, onBack: () -> Unit) {
    val context = LocalContext.current
    val unit = prefs.unit

    var sessions by remember { mutableStateOf<List<SessionSummary>>(emptyList()) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        sessions = SessionStorage.loadIndex(context)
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

            if (live.savedMessage.isNotBlank()) {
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
            if (summary.trimSuggested && summary.trimNote != null) {
                WText("⚠ " + summary.trimNote, color = KW.Amber, size = 7.5.sp, weight = FontWeight.Bold, maxLines = 2)
            }
            WText("GPX: " + summary.gpxFileName, color = KW.LockDim, size = 7.sp, weight = FontWeight.Bold)
        }
    }
}
