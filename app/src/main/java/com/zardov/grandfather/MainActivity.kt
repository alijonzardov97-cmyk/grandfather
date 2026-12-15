package com.zardov.grandfather

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    private val viewModel: AssistantViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        val lastCrash = CrashLog.take(this)
        setContent {
            var crash by remember { mutableStateOf(lastCrash) }
            if (crash.isNotBlank()) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { crash = "" },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { crash = "" }) { Text("Закрыть") }
                    },
                    title = { Text("Прошлый запуск закончился ошибкой") },
                    text = { Text(crash, fontSize = 11.sp) },
                )
            }
            val state by viewModel.state.collectAsStateWithLifecycle()
            var showSettings by remember { mutableStateOf(false) }
            RequestPermissionsOnce()

            if (showSettings) {
                SettingsScreen(onClose = { showSettings = false })
            } else {
                MainScreen(
                    status = state.status,
                    busy = state.busy,
                    onOpenSettings = { showSettings = true },
                )
            }
        }
        runCatching { Pills.rescheduleAll(this) }
        handleAssistLaunch(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAssistLaunch(intent)
    }

    /** Запуск долгим нажатием боковой кнопки равносилен нажатию большой кнопки. */
    private fun handleAssistLaunch(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_FROM_ASSIST, false) == true) {
            intent.removeExtra(EXTRA_FROM_ASSIST)
            viewModel // гарантируем, что ViewModel уже подписана на ButtonEvents
            ButtonEvents.press()
        }
    }

    companion object {
        const val EXTRA_FROM_ASSIST = "from_assist"
    }
}

private val REQUIRED_PERMISSIONS = arrayOf(
    Manifest.permission.RECORD_AUDIO,
    Manifest.permission.CAMERA,
    Manifest.permission.READ_CONTACTS,
    Manifest.permission.CALL_PHONE,
    Manifest.permission.RECEIVE_SMS,
    Manifest.permission.READ_SMS,
    Manifest.permission.SEND_SMS,
    Manifest.permission.READ_CALL_LOG,
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.ANSWER_PHONE_CALLS,
    Manifest.permission.READ_CALENDAR,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

@Composable
private fun RequestPermissionsOnce() {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { /* результат не нужен: без разрешения команда ответит голосом */ }
    LaunchedEffect(Unit) { launcher.launch(REQUIRED_PERMISSIONS) }
}

@Composable
private fun MainScreen(status: String, busy: Boolean, onOpenSettings: () -> Unit) {
    val yellow = Color(0xFFFFD600)
    val dim = Color(0xFF8A7500)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(32.dp))
                .background(if (busy) dim else yellow)
                .clickable(enabled = !busy) { ButtonEvents.press() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (busy) "ПОДОЖДИТЕ" else "НАЖМИТЕ\nИ ГОВОРИТЕ",
                color = Color.Black,
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = status,
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        // Шестерёнка для родных: открывается только долгим нажатием, чтобы не нажать случайно.
        Text(
            text = "⚙ настройки (удерживайте)",
            color = Color(0xFF555555),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenSettings() }) },
        )
    }
}
