package com.zardov.grandfather

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UiState(
    val status: String = "Нажмите кнопку",
    val busy: Boolean = false,
)

class AssistantViewModel(app: Application) : AndroidViewModel(app) {

    private val main = Handler(Looper.getMainLooper())
    private val speaker = Speaker.get(app)
    private val voice = VoiceListener(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        // Единая точка входа: экранная кнопка и (позже) BLE-брелок.
        viewModelScope.launch {
            ButtonEvents.events.collect { kind ->
                when (kind) {
                    ButtonEvents.Kind.SHORT -> onButton()
                    ButtonEvents.Kind.LONG -> Unit // зарезервировано: экстренный вызов родным
                }
            }
        }
    }

    private fun onButton() {
        if (_state.value.busy) return
        if (!voice.isAvailable()) {
            say("Распознавание речи недоступно на этом телефоне")
            return
        }
        _state.value = UiState(status = "Слушаю…", busy = true)
        speaker.speak("Слушаю") {
            // Слушать начинаем только когда договорили, иначе распознаем свой же голос.
            main.post { voice.listen(::handle) }
        }
    }

    private fun handle(heard: String?) {
        val app = getApplication<Application>()
        when (val cmd = CommandParser.parse(heard)) {
            is Command.Call -> {
                val contact = ContactResolver.findByName(app, cmd.name)
                if (contact == null) {
                    say("Не нашёл в контактах: ${cmd.name}")
                } else {
                    _state.value = UiState(status = "Звоню: ${contact.name}", busy = true)
                    speaker.speak("Звоню ${contact.name}") { main.post { dial(contact) } }
                }
            }

            Command.ReadSms -> readSms()
            Command.Unknown -> say("Не понял. Нажмите кнопку и повторите.")
        }
    }

    private fun readSms() {
        val app = getApplication<Application>()
        val list = try {
            SmsInbox.takeUnread(app)
        } catch (e: SecurityException) {
            say("Нет разрешения читать сообщения")
            return
        }
        if (list.isEmpty()) {
            say("Новых сообщений нет")
            return
        }
        val text = list.joinToString(" ") {
            "Сообщение от ${ContactResolver.nameByNumber(app, it.from)}. ${it.body}."
        }
        say(text, shown = "Читаю сообщения")
    }

    private fun dial(contact: Contact) {
        val app = getApplication<Application>()
        try {
            app.startActivity(
                Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(contact.number)}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            _state.value = UiState()
        } catch (e: SecurityException) {
            say("Нет разрешения на звонки")
        }
    }

    /** Говорит вслух, показывает текст на экране и по окончании снова освобождает кнопку. */
    private fun say(text: String, shown: String = text) {
        _state.value = UiState(status = shown, busy = true)
        speaker.speak(text) { _state.value = UiState() }
    }

    override fun onCleared() {
        voice.cancel()
        speaker.stop()
    }
}
