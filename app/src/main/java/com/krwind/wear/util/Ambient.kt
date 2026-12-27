package com.krwind.wear.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 워치가 손목을 내려 어두운 화면(AOD)으로 들어갔는지. MainActivity 가 바꾸고 기록 화면이 읽는다. */
object Ambient {
    var on by mutableStateOf(false)

    /** 약 1분마다 1씩 늘어난다 — 어두운 화면을 이때만 새로 그리고, 글자 자리도 조금씩 옮긴다 */
    var tick by mutableStateOf(0)
}
