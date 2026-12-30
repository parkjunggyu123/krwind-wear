package com.krwind.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.krwind.wear.data.AppPrefs
import com.krwind.wear.data.Gear
import com.krwind.wear.data.SessionStorage
import com.krwind.wear.data.Sports
import com.krwind.wear.net.Cloud
import com.krwind.wear.sync.PhoneSync
import com.krwind.wear.service.RecordingStateHolder
import com.krwind.wear.ui.GearScreen
import com.krwind.wear.ui.GpsReadyScreen
import com.krwind.wear.ui.HistoryScreen
import com.krwind.wear.ui.HomeScreen
import com.krwind.wear.ui.KW
import com.krwind.wear.ui.RecordingScreen
import com.krwind.wear.ui.SettingsScreen
import com.krwind.wear.ui.SetupScreen
import com.krwind.wear.ui.SportPickerScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 모든 화면은 지름 200 인 원을 기준으로 그린다 */
private const val DESIGN_WIDTH = 200f

/** 처음 설치했을 때 한 번 */
private const val SCR_SETUP = "setup"
private const val SCR_SPORT = "sport"
private const val SCR_GEAR = "gear"
private const val SCR_GPS = "gps"
private const val SCR_RECORD = "record"
private const val SCR_HISTORY = "history"
private const val SCR_SETTINGS = "settings"

/** 옆으로 넘기는 기록 전 화면들 (점 순서) */
private val HOME = listOf(SCR_SPORT, SCR_HISTORY, SCR_SETTINGS)

private val NoOpenRequest = MutableStateFlow(0L)

/**
 * 화면 흐름 (별도 내비게이션 라이브러리 없이 가벼운 상태 전환):
 *   (처음 설치했을 때만) 처음 설정 → 아래와 같음
 *   종목 선택 → 장비 선택 → GPS 준비 → 기록(스와이프 5페이지) → 종료 시 활동 기록
 *   종목 선택 ↔ 활동 기록 ↔ 설정 (옆으로 밀기 · 아래 점)
 */
@Composable
fun KrWindApp(openRecordingRequest: StateFlow<Long> = NoOpenRequest) {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    val live by RecordingStateHolder.state.collectAsState()

    var screen by rememberSaveable {
        mutableStateOf(
            when {
                RecordingStateHolder.state.value.recording -> SCR_RECORD
                // 이미 쓰던 사람(설정이나 기록이 있음)에게는 보여 주지 않는다
                !prefs.setupDone && SessionStorage.loadIndex(context).isEmpty() -> SCR_SETUP
                else -> SCR_SPORT
            }
        )
    }
    var selectedSportKey by rememberSaveable { mutableStateOf(prefs.lastSport) }
    /** GO 로 새로 시작할 때만 true — 기록 화면이 잠긴 채로 열린다 */
    var lockOnStart by remember { mutableStateOf(false) }
    var settingsVersion by remember { mutableStateOf(0) }

    // 기록 알림을 터치하면 기록 화면으로
    val openToken by openRecordingRequest.collectAsState()
    LaunchedEffect(openToken) {
        if (openToken > 0L && RecordingStateHolder.state.value.recording) {
            screen = SCR_RECORD
        }
    }

    // 지난번에 앱 · 워치가 꺼져서 저장되지 못한 기록이 있으면 되살린다
    LaunchedEffect(Unit) {
        if (RecordingStateHolder.state.value.recording) return@LaunchedEffect
        val back = withContext(Dispatchers.IO) { SessionStorage.recoverInterrupted(context) } ?: return@LaunchedEffect
        Cloud.finished(context, back, back.startTs + back.elapsedSec * 1000L, null)
        if (back.maxKts > prefs.getPb(back.sportKey)) prefs.setPb(back.sportKey, back.maxKts)
        if (!RecordingStateHolder.state.value.recording) {
            RecordingStateHolder.update { it.copy(savedMessage = "끊긴 기록을 복구했어요 · " + back.sportName) }
            screen = SCR_HISTORY
        }
    }

    // 아직 폰으로 못 넘긴 기록 넘기기 · 전에 올린 기록에 10초 최고 채우기(한 번)
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            if (!RecordingStateHolder.state.value.recording) PhoneSync.later(context)
            Cloud.fillSpeeds(context, SessionStorage.loadIndex(context))
        }
    }

    // GPS 화면에 있는데 기록이 시작되면(알림·외부 트리거 포함) 기록 화면으로 이동
    LaunchedEffect(live.recording) {
        if (live.recording) selectedSportKey = live.sportKey
        if (live.recording && screen == SCR_GPS) {
            screen = SCR_RECORD
        }
    }

    // 어떤 크기의 워치든 화면 폭을 200 으로 보고 그린다 → 40mm 도 47mm 도 똑같이 꽉 찬다
    val cfg = LocalConfiguration.current
    val base = LocalDensity.current
    val fitted = remember(cfg.screenWidthDp, cfg.screenHeightDp, base.density) {
        Density(base.density * minOf(cfg.screenWidthDp, cfg.screenHeightDp) / DESIGN_WIDTH, 1f)
    }

    CompositionLocalProvider(LocalDensity provides fitted) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KW.Black)
    ) {
        when (screen) {
            SCR_SETUP -> SetupScreen(prefs) { sport ->
                if (sport == null) screen = SCR_SPORT
                else {
                    selectedSportKey = sport.key
                    screen = if (Gear.fieldsFor(sport.key).isEmpty()) SCR_GPS else SCR_GEAR
                }
            }

            SCR_GEAR -> GearScreen(
                sport = Sports.byKey(selectedSportKey),
                prefs = prefs,
                onBack = { screen = SCR_SPORT },
                onDone = { screen = SCR_GPS }
            )

            SCR_GPS -> GpsReadyScreen(
                sport = Sports.byKey(selectedSportKey),
                prefs = prefs,
                live = live,
                onBack = { screen = if (live.recording || Gear.fieldsFor(selectedSportKey).isEmpty()) SCR_SPORT else SCR_GEAR },
                onGo = {
                    lockOnStart = true
                    screen = SCR_RECORD
                },
                onResumeRecording = { screen = SCR_RECORD }
            )

            SCR_RECORD -> RecordingScreen(
                sport = Sports.byKey(selectedSportKey),
                prefs = prefs,
                live = live,
                lockOnStart = lockOnStart,
                onBack = {
                    lockOnStart = false
                    screen = SCR_GPS
                },
                onStopped = {
                    lockOnStart = false
                    screen = SCR_HISTORY
                }
            )

            else -> HomeScreen(
                page = HOME.indexOf(screen).coerceAtLeast(0),
                onPage = {
                    if (screen == SCR_HISTORY) RecordingStateHolder.clearSavedMessage()
                    screen = HOME[it]
                }
            ) { page, onInner ->
                when (HOME[page]) {
                    SCR_SPORT -> SportPickerScreen(
                        prefs = prefs,
                        live = live,
                        onSelect = { sport ->
                            if (live.recording) {
                                // 기록 중에는 종목을 바꾸지 않고 지금 기록 화면으로
                                screen = SCR_RECORD
                            } else {
                                selectedSportKey = sport.key
                                prefs.lastSport = sport.key
                                screen = if (Gear.fieldsFor(sport.key).isEmpty()) SCR_GPS else SCR_GEAR
                            }
                        },
                        onOpenRecording = { screen = SCR_RECORD },
                        onOpenHistory = { screen = SCR_HISTORY },
                        onOpenSettings = { screen = SCR_SETTINGS }
                    )

                    SCR_HISTORY -> HistoryScreen(
                        prefs = prefs,
                        live = live,
                        onInner = onInner,
                        onBack = {
                            RecordingStateHolder.clearSavedMessage()
                            screen = SCR_SPORT
                        }
                    )

                    else -> SettingsScreen(
                        prefs = prefs,
                        onChanged = { settingsVersion++ },
                        onInner = onInner,
                        onBack = { screen = SCR_SPORT }
                    )
                }
            }
        }
    }
    }
}
