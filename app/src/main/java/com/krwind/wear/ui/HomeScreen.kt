package com.krwind.wear.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * 기록 전 화면 묶음: 종목 선택 · 활동 기록 · 설정.
 * 옆으로 밀어 넘기고, 아래 점으로 몇 번째 화면인지 보여 준다. 버튼으로 바로 가도 점이 함께 움직인다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(page: Int, onPage: (Int) -> Unit, content: @Composable (page: Int, onInner: (Boolean) -> Unit) -> Unit) {
    val state = rememberPagerState(initialPage = page, pageCount = { HOME_PAGES })
    // 폰으로 보내기 · 수치 고르기처럼 안쪽 화면이 열려 있으면 넘기지 않는다
    var inner by remember { mutableStateOf(false) }

    LaunchedEffect(page) {
        if (state.currentPage != page) state.animateScrollToPage(page)
    }
    LaunchedEffect(state.settledPage) {
        if (state.settledPage != page) onPage(state.settledPage)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(state = state, modifier = Modifier.fillMaxSize(), userScrollEnabled = !inner) { p ->
            content(p) { open -> inner = open }
        }
        if (!inner) FloatingDots(count = HOME_PAGES, current = state.currentPage, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

private const val HOME_PAGES = 3
