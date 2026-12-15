package com.zardov.grandfather

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Экран для родных (открывается долгим нажатием на значок шестерёнки). */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { AppPrefs(ctx) }

    var aliases by remember { mutableStateOf(prefs.aliases) }
    var sos by remember { mutableStateOf(prefs.sosPhones) }
    var emergency by remember { mutableStateOf(prefs.emergencyNumber) }
    var pillTimes by remember { mutableStateOf(prefs.pillTimes) }
    var pillText by remember { mutableStateOf(prefs.pillText) }
    var ussd by remember { mutableStateOf(prefs.ussd) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Настройки для родных", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.Black)

                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it },
                    label = { Text("Прозвища: по строке «сын = Алижон»") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                )
                OutlinedTextField(
                    value = sos,
                    onValueChange = { sos = it },
                    label = { Text("Номера для сигнала «Помогите» (через запятую, с кодом страны)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = emergency,
                    onValueChange = { emergency = it },
                    label = { Text("Номер скорой помощи") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = pillTimes,
                    onValueChange = { pillTimes = it },
                    label = { Text("Время приёма лекарств: 08:00, 13:30, 20:00") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pillText,
                    onValueChange = { pillText = it },
                    label = { Text("Что говорить при напоминании") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = ussd,
                    onValueChange = { ussd = it },
                    label = { Text("USSD-код баланса у оператора, например *100#") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                Button(
                    onClick = {
                        prefs.aliases = aliases
                        prefs.sosPhones = sos
                        prefs.emergencyNumber = emergency.trim()
                        prefs.pillTimes = pillTimes
                        prefs.pillText = pillText.trim()
                        prefs.ussd = ussd.trim()
                        Pills.rescheduleAll(ctx)
                        onClose()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Сохранить") }

                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Назад без сохранения") }
            }
        }
    }
}
