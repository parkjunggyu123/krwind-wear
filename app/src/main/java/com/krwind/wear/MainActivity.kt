package com.krwind.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.krwind.wear.service.EXTRA_OPEN_RECORDING
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** 기록 알림을 터치해 들어오면 1씩 증가하는 토큰 (onCreate / onNewIntent 공통) */
    private val openRecordingRequest = MutableStateFlow(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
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
