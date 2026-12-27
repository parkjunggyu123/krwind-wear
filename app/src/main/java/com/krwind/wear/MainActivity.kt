package com.krwind.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.wear.ambient.AmbientLifecycleObserver
import com.krwind.wear.service.EXTRA_OPEN_RECORDING
import com.krwind.wear.service.RecordingStateHolder
import com.krwind.wear.util.Ambient
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** 기록 알림을 터치해 들어오면 1씩 증가하는 토큰 (onCreate / onNewIntent 공통) */
    private val openRecordingRequest = MutableStateFlow(0L)

    /**
     * 손목을 내려도 기록 화면이 앱에서 빠져나가지 않게 한다. 다시 손목을 들면 기록 화면이 바로 나온다.
     * 기록 중이 아닐 때는 보통 앱처럼 시계 화면으로 돌아간다.
     */
    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            if (RecordingStateHolder.state.value.recording) {
                Ambient.on = true
            } else {
                moveTaskToBack(true)
            }
        }

        override fun onUpdateAmbient() {
            Ambient.tick++
        }

        override fun onExitAmbient() {
            Ambient.on = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        lifecycle.addObserver(AmbientLifecycleObserver(this, ambientCallback))
        setContent {
            KrWindApp(openRecordingRequest = openRecordingRequest)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_RECORDING, false) == true) {
            openRecordingRequest.value = System.currentTimeMillis()
        }
    }
}
