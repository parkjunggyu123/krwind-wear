package com.krwind.wear.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.krwind.wear.data.Sport

/** 모든 글자는 BasicText 로 직접 그린다 (Material 테마 없이 색·크기를 고정). */
@Composable
fun WText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = KW.Text,
    size: TextUnit = 12.sp,
    weight: FontWeight = FontWeight.Medium,
    align: TextAlign = TextAlign.Center,
    maxLines: Int = 1,
    letterSpacing: TextUnit = TextUnit.Unspecified
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            fontFamily = FontFamily.Default,
            textAlign = align,
            lineHeight = size * 1.18f,
            letterSpacing = letterSpacing
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        softWrap = maxLines > 1
    )
}

/** 글자 폭을 어림해 maxWidth 안에 들어가는 가장 큰 크기를 고른다 (자릿수가 늘어도 잘리지 않게). */
fun fitSp(text: String, maxWidth: Float, maxSize: Float): TextUnit {
    var em = 0f
    for (c in text) {
        em += when {
            c == '.' || c == ':' || c == ' ' || c == '/' || c == '(' || c == ')' -> 0.33f
            c.code in 0x3131..0xD7A3 -> 0.95f
            c == 'M' || c == 'W' || c == 'm' || c == '%' || c == '—' -> 0.92f
            else -> 0.62f
        }
    }
    val fit = if (em > 0f) maxWidth / em else maxSize
    return minOf(fit, maxSize).sp
}

/** 작은 둥근 칩 버튼 (뒤로 · 기록 · 설정 등). */
@Composable
fun SmallPill(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = KW.Surface,
    borderColor: Color = KW.Border,
    textColor: Color = KW.Text,
    textSize: TextUnit = 15.sp,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        WText(text, color = textColor, size = textSize, weight = FontWeight.ExtraBold)
    }
}

/** 실루엣 PNG 아이콘 (mini-apps/water-speed/assets/sport_*.png). */
@Composable
fun SportIcon(sport: Sport, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = sport.iconRes),
        contentDescription = sport.koreanName,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(KW.IconBg)
    )
}

@Composable
fun CatHeader(label: String) {
    WText(
        label,
        color = KW.Teal,
        size = 14.sp,
        weight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp, bottom = 1.dp)
    )
}

/**
 * 종목 선택 리스트의 큰 둥근 알약 행.
 * 짧게 터치 = 선택, 길게 누르기 = ★ 즐겨찾기 고정/해제.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SportRow(
    sport: Sport,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(50))
            .background(if (favorite) Color(0xFF0F2A31) else KW.Surface)
            .border(1.5.dp, if (favorite) KW.Teal else KW.Border, RoundedCornerShape(50))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 5.dp, end = 11.dp)
    ) {
        SportIcon(sport, 56.dp)
        Spacer(Modifier.width(8.dp))
        WText(
            sport.koreanName,
            color = KW.Text,
            size = fitSp(sport.koreanName, if (favorite) 86f else 106f, 22f),
            weight = FontWeight.ExtraBold,
            align = TextAlign.Start,
            modifier = Modifier.weight(1f)
        )
        if (favorite) {
            WText("★", color = KW.Amber, size = 17.sp, weight = FontWeight.Bold)
        }
    }
}

/** 기록 화면 페이지 점 (클래식 · 초대형 · 프로 · 베스트 · 컨트롤). */
@Composable
fun PagerDots(count: Int, current: Int, modifier: Modifier = Modifier, onLight: Boolean = false) {
    val on = if (onLight) Color(0xFF0B4F92) else KW.Teal
    val off = if (onLight) Color(0xFFA9B8C4) else Color(0xFF4A6478)
    Row(
        modifier = modifier,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until count) {
            Box(
                modifier = Modifier
                    .size(if (i == current) 6.dp else 4.5.dp)
                    .clip(CircleShape)
                    .background(if (i == current) on else off)
            )
        }
    }
}
