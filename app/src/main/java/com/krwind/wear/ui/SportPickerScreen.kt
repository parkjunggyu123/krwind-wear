package com.krwind.wear.ui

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Sport
import com.krwind.wear.data.SportCategory
import com.krwind.wear.data.Sports
import com.krwind.wear.service.LiveState
import com.krwind.wear.util.Format
import kotlinx.coroutines.delay

/**
 * 1) 종목 선택 화면 — Wear OS 세로 스크롤 리스트(ScalingLazyColumn).
 *    화면 중앙에 큰 알약 행 2~3개가 보이고, ★ 즐겨찾기 종목이 맨 위에 고정된다.
 *    - 짧게 터치: 종목 선택 → GPS 준비 화면
 *    - 길게 누르기: 즐겨찾기 ★ 고정 / 해제 (SharedPreferences 저장)
 */
@Composable
fun SportPickerScreen(
    prefs: AppPrefs,
    live: LiveState,
    onSelect: (Sport) -> Unit,
    onOpenRecording: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var favorites by remember { mutableStateOf(prefs.favorites) }
    var clock by remember { mutableStateOf(Format.nowClock()) }

    LaunchedEffect(Unit) {
        while (true) {
            clock = Format.nowClock()
            delay(15_000L)
        }
    }

    val favList = Sports.ALL.filter { favorites.contains(it.key) }
    val listState = rememberScalingLazyListState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = 36.dp, bottom = 36.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WText(clock, color = KW.TextDim, size = 10.sp, weight = FontWeight.Bold)
                    WText("종목 선택 · 아래로 스크롤", color = KW.Teal, size = 10.5.sp, weight = FontWeight.Bold)
                }
            }

            if (live.recording) {
                item { RecordingBanner(live, prefs.unit, onOpenRecording) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallPill("기록", onClick = onOpenHistory)
                    SmallPill("설정", onClick = onOpenSettings)
                }
            }

            if (favList.isNotEmpty()) {
                item { CatHeader("★ 즐겨찾기") }
                items(favList.size) { i ->
                    val s = favList[i]
                    SportRow(
                        sport = s,
                        favorite = true,
                        onClick = { onSelect(s) },
                        onLongClick = { favorites = toggleFav(prefs, s.key) }
                    )
                }
            }

            for (cat in SportCategory.values()) {
                val list = Sports.inCategory(cat).filter { !favorites.contains(it.key) }
                if (list.isEmpty()) continue
                item { CatHeader(cat.label) }
                items(list.size) { i ->
                    val s = list[i]
                    SportRow(
                        sport = s,
                        favorite = false,
                        onClick = { onSelect(s) },
                        onLongClick = { favorites = toggleFav(prefs, s.key) }
                    )
                }
            }

            item {
                WText(
                    "★ 길게 누르면 즐겨찾기 고정 · 해제",
                    color = KW.LockDim,
                    size = 8.sp,
                    weight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

private fun toggleFav(prefs: AppPrefs, key: String): Set<String> {
    prefs.toggleFavorite(key)
    return prefs.favorites
}

@Composable
private fun RecordingBanner(live: LiveState, unit: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF2A1215))
            .border(1.2.dp, KW.Red, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        WText("●", color = KW.Red, size = 9.sp, weight = FontWeight.Black)
        Spacer(Modifier.width(4.dp))
        WText(
            "기록 중 · " + Format.speedText(live.speedKts, unit) + " " + Format.unitLabel(unit) + " · " + Format.elapsed(live.elapsedSec),
            color = KW.Text,
            size = 9.sp,
            weight = FontWeight.ExtraBold,
            align = TextAlign.Start,
            modifier = Modifier.weight(1f)
        )
        WText("열기 ›", color = KW.Teal, size = 9.sp, weight = FontWeight.Black)
    }
}
