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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Gear
import com.krwind.wear.data.GearField
import com.krwind.wear.data.OwnGear
import com.krwind.wear.data.Sport

/** 내 장비 등록 — 항목마다 크기를 숫자로 직접 넣는다. 넣거나 뺄 때마다 바로 저장한다. */
@Composable
fun OwnGearScreen(sport: Sport, prefs: AppPrefs, onBack: () -> Unit, onDone: () -> Unit) {
    // 각도는 가진 물건이 아니라서 뺀다
    val fields = remember(sport.key) { Gear.fieldsFor(sport.key).filter { it.key != "angle" } }
    var at by remember { mutableStateOf(0) }
    var typing by remember { mutableStateOf(false) }
    var rev by remember { mutableStateOf(0) }
    val f = fields[at.coerceIn(0, fields.size - 1)]
    val own = remember(rev, f.key) { prefs.ownGear(sport.key, f.key) }

    if (typing) {
        key(f.key) {
            SizePad(f, sport, onBack = { typing = false }) { v ->
                prefs.setOwnGear(sport.key, f.key, OwnGear.add(own, v))
                rev++
                typing = false
            }
        }
        return
    }

    BackHandler { if (at > 0) at-- else onBack() }
    Box(modifier = Modifier.fillMaxSize().background(KW.Black)) {
        key(f.key) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                // 맨 위에서 시작해야 배의 폭까지 버튼에 가리지 않는다
                state = rememberScalingLazyListState(initialCenterItemIndex = 0),
                autoCentering = null,
                contentPadding = PaddingValues(top = 14.dp, bottom = 58.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        WText("내 " + f.label, color = KW.Teal, size = 16.sp, weight = FontWeight.Black)
                        WText(if (own.isEmpty()) "몇 개든 넣을 수 있어요" else "누르면 빠져요", color = KW.TextMid, size = 12.sp, weight = FontWeight.Bold)
                    }
                }
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(136.dp, 36.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF0F2A31))
                            .border(1.5.dp, KW.Teal, RoundedCornerShape(50))
                            .clickable { typing = true }
                    ) { WText("+ 직접 입력", size = 15.sp, weight = FontWeight.Black) }
                }
                val other = if (own.isEmpty()) prefs.gearElsewhere(sport.key, f.key) else null
                if (other != null) item {
                    SmallPill(other.koreanName + " 것 가져오기", textSize = 13.sp) {
                        prefs.setOwnGear(sport.key, f.key, prefs.ownGear(other.key, f.key))
                        rev++
                    }
                }
                val rows = own.chunked(3)
                items(rows.size) { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        rows[r].forEach { v ->
                            GearChip(f, v, false) {
                                prefs.setOwnGear(sport.key, f.key, own - v)
                                rev++
                            }
                        }
                    }
                }
            }
        }
        BottomButton(if (own.isEmpty()) "없어요" else "다음 (" + own.size + ")", 94.dp, own.isNotEmpty()) {
            if (at < fields.size - 1) at++ else onDone()
        }
    }
}

/** 장비 한 개. 배는 리터 아래에 폭을 작게 보여 준다. */
@Composable
fun GearChip(f: GearField, v: String, on: Boolean, onClick: () -> Unit) {
    val sub = if (f.key == "board" && v.contains('/')) v.substringAfter('/') else ""
    val text = if (f.key == "board") f.show(v) else v
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .size(52.dp, if (f.key == "board") 40.dp else 34.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (on) KW.Teal else KW.SurfaceHi)
            .border(1.5.dp, if (on) KW.Teal else Color(0xFF36546B), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        WText(text, color = if (on) KW.Ink else KW.Text, size = fitSp(text, 42f, 16f), weight = FontWeight.Black)
        if (sub.isNotEmpty()) WText(sub, color = if (on) KW.Ink else KW.TextMid, size = 11.5.sp, weight = FontWeight.Bold)
    }
}

/** 목록 위에 떠 있는 아래쪽 버튼. 뒤로 지나가는 목록이 비치지 않게 어두운 바탕을 깐다. */
@Composable
fun androidx.compose.foundation.layout.BoxScope.BottomButton(text: String, width: Dp, on: Boolean = true, lift: Dp = 0.dp, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .size(200.dp, 50.dp + lift)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black))
            .padding(top = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width, 32.dp)
                .clip(RoundedCornerShape(50))
                .background(if (on) KW.Teal else Color(0xFF26343F))
                .clickable(onClick = onClick)
        ) { WText(text, color = if (on) KW.Ink else KW.Text, size = 14.sp, weight = FontWeight.Black) }
    }
}

/** 숫자판. 배는 리터 → 폭 두 번 넣는다 (폭은 몰라도 된다). */
@Composable
private fun SizePad(f: GearField, sport: Sport, onBack: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var liter by remember { mutableStateOf("") }   // 배의 리터를 넣은 뒤 폭을 넣는 중이면 값이 있다
    var bad by remember { mutableStateOf(false) }
    val board = f.key == "board"
    val wide = board && liter.isNotEmpty()
    val example = if (wide) OwnGear.widthExample(sport.key) else OwnGear.example(f.key, sport.key)
    val dot = wide || OwnGear.hasDecimal(f.key)

    BackHandler {
        if (wide) {
            text = liter
            liter = ""
            bad = false
        } else onBack()
    }

    fun press(k: String) {
        bad = false
        when {
            k == "⌫" -> text = text.dropLast(1)
            (k == "." || k == "00") && text.isEmpty() -> Unit
            k == "." && text.contains('.') -> Unit
            text.length + k.length <= 4 -> text += k
        }
    }

    fun save() {
        when {
            wide -> OwnGear.value(f.key, liter, text)?.let(onAdd) ?: run { bad = true }
            text.isEmpty() -> onBack()
            OwnGear.value(f.key, text, "") == null -> bad = true
            board -> {
                liter = text
                text = ""
            }
            else -> OwnGear.value(f.key, text, "")?.let(onAdd)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().background(KW.Black).padding(top = 9.dp)
    ) {
        WText(
            when {
                bad -> example + "처럼 넣어 주세요"
                wide -> liter + "L " + f.label + " 폭"
                else -> f.label + " 크기"
            },
            color = if (bad) KW.Amber else KW.Teal, size = 12.sp, weight = FontWeight.ExtraBold
        )
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.height(27.dp)) {
            WText(text.ifEmpty { example }, color = if (text.isEmpty()) Color(0xFF5F7686) else KW.Text, size = 22.sp, weight = FontWeight.Black)
            Spacer(Modifier.width(3.dp))
            WText(if (wide) "cm" else f.unit, color = KW.TextMid, size = 13.sp, weight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
        }
        Spacer(Modifier.height(3.dp))
        listOf(listOf("1", "2", "3", "⌫"), listOf("4", "5", "6", if (dot) "." else "00"), listOf("7", "8", "9", "0")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 3.dp)) {
                row.forEach { k ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(39.dp, 32.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (k.length == 1 && k[0].isDigit()) KW.SurfaceHi else Color(0xFF24435A))
                            .clickable { press(k) }
                    ) { WText(k, size = 17.sp, weight = FontWeight.Black) }
                }
            }
        }
        Spacer(Modifier.height(1.dp))
        val on = text.isNotEmpty() || wide
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(if (wide && text.isEmpty()) 104.dp else 82.dp, 30.dp)
                .clip(RoundedCornerShape(50))
                .background(if (on) KW.Teal else Color(0xFF26343F))
                .clickable { save() }
        ) {
            WText(
                when {
                    wide && text.isEmpty() -> "폭 없이 추가"
                    !on -> "닫기"
                    board && !wide -> "다음"
                    else -> "추가"
                },
                color = if (on) KW.Ink else KW.Text, size = 14.sp, weight = FontWeight.Black
            )
        }
    }
}
