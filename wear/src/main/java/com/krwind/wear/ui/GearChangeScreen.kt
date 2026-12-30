package com.krwind.wear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Gear
import com.krwind.wear.data.Sport

/**
 * 타는 중에 장비 바꾸기 — 등록한 내 장비만 나오고, 바꾼 것만 누르면 된다.
 * "바꾸기"를 누르기 전에는 아무것도 저장하지 않는다. 기록은 뒤에서 계속된다.
 */
@Composable
fun GearChangeScreen(sport: Sport, prefs: AppPrefs, onBack: () -> Unit, onDone: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var rev by remember { mutableStateOf(0) }
    if (adding) {
        fun close() {
            rev++
            adding = false
        }
        OwnGearScreen(sport, prefs, onBack = ::close, onDone = ::close)
        return
    }
    BackHandler(onBack = onBack)

    val mine = remember(rev) { Gear.fieldsFor(sport.key).map { it to prefs.ownGear(sport.key, it.key) }.filter { it.second.isNotEmpty() && it.first.key != "angle" } }
    val before = remember { prefs.gearFor(sport.key) }
    var pick by remember(rev) { mutableStateOf(prefs.gearFor(sport.key)) }
    val changed = mine.any { (f, _) -> pick[f.key].orEmpty() != before[f.key].orEmpty() }

    Box(modifier = Modifier.fillMaxSize().background(KW.Black)) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(initialCenterItemIndex = 0),
            autoCentering = null,
            contentPadding = PaddingValues(top = 13.dp, bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            item { WText(if (mine.isEmpty()) "등록한 장비가 없어요" else "뭘로 바꿨어요?", color = KW.Teal, size = 15.sp, weight = FontWeight.Black) }
            items(mine.size) { i ->
                val (f, list) = mine[i]
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    WText(f.label, color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold)
                    list.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { v -> GearChip(f, v, v == pick[f.key]) { pick = pick + (f.key to v) } }
                        }
                    }
                }
            }
            item { SmallPill(if (mine.isEmpty()) "+ 내 장비 등록" else "+ 장비 추가", onClick = { adding = true }) }
            item { SmallPill("‹ 그만두기", onClick = onBack) }
        }
        if (mine.isNotEmpty()) BottomButton("바꾸기", 98.dp, on = changed) {
            if (changed) {
                for ((f, _) in mine) prefs.setGear(sport.key, f.key, pick[f.key].orEmpty())
                onDone()
            }
        }
    }
}
