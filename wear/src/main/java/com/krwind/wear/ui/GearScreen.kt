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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.krwind.wear.data.Gear
import com.krwind.wear.data.GearField
import com.krwind.wear.data.Sport

/**
 * 종목 선택 다음 화면 — 오늘 쓸 장비.
 * 마지막에 고른 장비가 그대로 나오므로, 바꿀 것이 없으면 "이대로 시작" 한 번이면 된다.
 */
@Composable
fun GearScreen(sport: Sport, prefs: AppPrefs, onBack: () -> Unit, onDone: () -> Unit) {
    val fields = remember(sport.key) { Gear.fieldsFor(sport.key) }
    var gear by remember(sport.key) { mutableStateOf(prefs.gearFor(sport.key)) }
    var editing by remember(sport.key) { mutableStateOf<GearField?>(null) }

    var own by remember(sport.key) { mutableStateOf(prefs.hasOwnGear(sport.key)) }
    var adding by remember(sport.key) { mutableStateOf(false) }

    if (adding) {
        fun close() {
            own = prefs.hasOwnGear(sport.key)
            gear = prefs.gearFor(sport.key)
            adding = false
        }
        OwnGearScreen(sport, prefs, onBack = ::close, onDone = ::close)
        return
    }

    val f = editing
    BackHandler { if (editing != null) editing = null else onBack() }

    Box(modifier = Modifier.fillMaxSize().background(KW.Black)) {
        if (f == null && own) {
            TodayGear(sport, prefs, fields, gear, onPick = { k, v -> gear = prefs.setGear(sport.key, k, v) }, onAngle = { editing = it }, onAdd = { adding = true }, onBack = onBack, onDone = onDone)
        } else if (f == null) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = rememberScalingLazyListState(),
                contentPadding = PaddingValues(top = 30.dp, bottom = 40.dp, start = 6.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                item { WText(sport.koreanName + " 장비", color = KW.Teal, size = 17.sp, weight = FontWeight.ExtraBold) }
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(50))
                            .background(KW.Teal)
                            .clickable(onClick = onDone),
                        contentAlignment = Alignment.Center
                    ) {
                        WText("이대로 시작", color = KW.Ink, size = 23.sp, weight = FontWeight.Black)
                    }
                }
                item { SmallPill("+ 내 장비 등록", borderColor = KW.Teal, onClick = { adding = true }) }
                items(fields.size) { i ->
                    val field = fields[i]
                    val v = gear[field.key].orEmpty()
                    GearRow(field.label, field.show(v), v.isNotEmpty()) { editing = field }
                }
                item { SmallPill("‹ 종목", onClick = onBack) }
            }
            // 종목 → 장비 → GO 가운데 두 번째
            FloatingDots(count = 3, current = 1, modifier = Modifier.align(Alignment.BottomCenter))
        } else {
            key(f.key) {
                val current = gear[f.key].orEmpty()
                // 고른 값이 가운데에 보이도록 그 자리에서 시작한다 (0 번은 제목, 끝은 "선택 안 함")
                val start = f.values.indexOf(current).coerceAtLeast(0) + 1
                ScalingLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = rememberScalingLazyListState(initialCenterItemIndex = start),
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    item { WText(f.label, color = KW.Teal, size = 18.sp, weight = FontWeight.ExtraBold) }
                    items(f.values.size) { i ->
                        val v = f.values[i]
                        ValueRow(f.show(v), f.sub(v), v == current) {
                            gear = prefs.setGear(sport.key, f.key, v)
                            editing = null
                        }
                    }
                    item {
                        ValueRow("선택 안 함", "", current.isEmpty()) {
                            gear = prefs.setGear(sport.key, f.key, "")
                            editing = null
                        }
                    }
                }
            }
        }
    }
}

/** 등록한 장비만 보여 주고 오늘 쓸 것을 누른다. 지난번에 쓴 것이 먼저 골라져 있다. */
@Composable
private fun TodayGear(
    sport: Sport,
    prefs: AppPrefs,
    fields: List<GearField>,
    gear: Map<String, String>,
    onPick: (String, String) -> Unit,
    onAngle: (GearField) -> Unit,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val mine = remember(sport.key) { fields.map { it to prefs.ownGear(sport.key, it.key) }.filter { it.second.isNotEmpty() } }
    val angle = fields.firstOrNull { it.key == "angle" && !gear["back"].isNullOrEmpty() }
    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(initialCenterItemIndex = 0),
            autoCentering = null,
            contentPadding = PaddingValues(top = 13.dp, bottom = 66.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            item { WText("오늘 뭐 탈까요?", color = KW.Teal, size = 15.sp, weight = FontWeight.Black) }
            items(mine.size) { i ->
                val (f, list) = mine[i]
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    WText(if (f.key == "sail" || f.key == "wing" || f.key == "kite") f.label + " m²" else f.label, color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold)
                    list.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { v -> GearChip(f, v, v == gear[f.key]) { onPick(f.key, v) } }
                        }
                    }
                }
            }
            if (angle != null) item { SmallPill("백윙 각도 " + gear["angle"].orEmpty().ifEmpty { "없음" }, onClick = { onAngle(angle) }) }
            item { SmallPill("+ 장비 추가", onClick = onAdd) }
            item { SmallPill("‹ 종목", onClick = onBack) }
        }
        BottomButton("이걸로 시작", 98.dp, lift = 6.dp, onClick = onDone)
        FloatingDots(count = 3, current = 1, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun GearRow(label: String, value: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(50))
            .background(KW.SurfaceHi)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp)
    ) {
        WText(
            label,
            color = KW.TextMid,
            size = fitSp(label, 74f, 18f),
            weight = FontWeight.Bold,
            align = TextAlign.Start,
            modifier = Modifier.weight(1f)
        )
        WText(
            value,
            color = if (chosen) KW.Text else KW.TextDim,
            size = fitSp(value, 76f, 23f),
            weight = FontWeight.Black,
            align = TextAlign.End
        )
    }
}

@Composable
private fun ValueRow(value: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) KW.Teal else KW.SurfaceHi)
            .border(1.5.dp, if (selected) KW.Teal else Color.Transparent, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WText(value, color = if (selected) KW.Ink else KW.Text, size = fitSp(value, 150f, if (sub.isEmpty()) 30f else 26f), weight = FontWeight.Black)
        if (sub.isNotEmpty()) WText(sub, color = if (selected) KW.Ink else KW.TextMid, size = 13.sp, weight = FontWeight.Bold)
    }
}
