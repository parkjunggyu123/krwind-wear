package com.krwind.wear.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 기록 중 실시간 상태 — RecordingForegroundService 가 갱신하고 화면이 구독한다. */
data class LiveState(
    val recording: Boolean = false,
    val paused: Boolean = false,
    val sportKey: String = "Windfoil",
    val speedKts: Float = 0f,
    val maxKts: Float = 0f,
    val pbBeforeKts: Float = 0f,
    val pbKts: Float = 0f,
    val avgKts: Float = 0f,
    val distM: Double = 0.0,
    val elapsedSec: Long = 0L,
    val headingDeg: Float = 0f,
    val foilPct: Int = 0,
    val hrBpm: Int = 0,
    val best2s: Float? = null,
    val best5s: Float? = null,
    val best10s: Float? = null,
    val best20s: Float? = null,
    val best100m: Float? = null,
    val best500m: Float? = null,
    val gpsAccM: Float = 0f,
    val pointsCount: Int = 0,
    val buzzText: String = "",
    val lastBuzzKts: Float = 0f,
    val lastBuzzIsPb: Boolean = false,
    val lastBuzzSeq: Long = 0L,
    val savedSessionId: String? = null,
    val savedMessage: String = "",
    val lastError: String = ""
)

object RecordingStateHolder {
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    fun set(s: LiveState) {
        _state.value = s
    }

    fun update(transform: (LiveState) -> LiveState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = LiveState()
    }

    fun clearSavedMessage() {
        _state.update { it.copy(savedMessage = "", savedSessionId = null) }
    }
}
