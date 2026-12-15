package com.zardov.grandfather

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

data class UiState(
    val status: String = "Нажмите кнопку",
    val busy: Boolean = false,
)

class AssistantViewModel(app: Application) : AndroidViewModel(app) {

    private val main = Handler(Looper.getMainLooper())
    private val speaker = Speaker.get(app)
    private val voice = VoiceListener(app)
    private val actions = Actions(app)
    private val prefs = AppPrefs(app)
    private val notes = LogStore(app, "notes")
    private val bp = LogStore(app, "bp")
    private val pills = LogStore(app, "pills")

    private var lastReply = ""

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        // Единая точка входа: экранная кнопка, боковая кнопка и (позже) BLE-брелок.
        viewModelScope.launch {
            ButtonEvents.events.collect { kind -> onButtonEvent(kind) }
        }
    }

    private fun onButtonEvent(kind: ButtonEvents.Kind) {
        when (kind) {
            ButtonEvents.Kind.SHORT -> onButton()
            ButtonEvents.Kind.LONG -> {
                // Долгое нажатие во время звонка отклоняет его.
                if (CallState.ringing) guard { say(actions.hangUp()) }
            }
        }
    }

    // ---------- вход ----------

    private fun onButton() {
        // Пока звонит телефон, кнопка отвечает на звонок.
        if (CallState.ringing) {
            guard { actions.answerRinging() }
            return
        }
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
        guard { execute(CommandParser.parse(heard)) }
    }

    /** Любая ошибка в действии превращается в понятную фразу, а не в падение приложения. */
    private fun guard(block: () -> Unit) {
        try {
            block()
        } catch (e: SecurityException) {
            say("Не хватает разрешения. Откройте настройки приложения и разрешите всё")
        } catch (e: Exception) {
            say("Не получилось. Попробуйте ещё раз")
        }
    }

    // ---------- выполнение команд ----------

    private fun execute(cmd: Command) {
        val app = getApplication<Application>()
        when (cmd) {
            // звонки
            is Command.Call -> callByName(cmd.name)
            Command.CallBack -> {
                val m = actions.missedCalls().firstOrNull()
                if (m == null) say("Пропущенных звонков нет") else dialAfterSpeech(m.name, m.number)
            }
            Command.MissedCalls -> {
                val list = actions.missedCalls()
                if (list.isEmpty()) say("Пропущенных звонков нет")
                else say("Пропущенные звонки: " + list.joinToString(", ") { it.name })
            }
            Command.HangUp -> say(actions.hangUp())

            // сообщения
            is Command.SendSms -> {
                val contact = ContactResolver.findByName(app, actions.resolveAlias(cmd.name))
                if (contact == null) {
                    say("Не нашёл в контактах: ${cmd.name}")
                } else {
                    ask("Отправить ${contact.name}: ${cmd.text}. Скажите да или нет") {
                        actions.sendSms(contact.number, cmd.text)
                        say("Отправил")
                    }
                }
            }
            Command.ReadSms -> readSms()
            Command.ReadLastSms -> {
                val s = SmsInbox.last(app)
                if (s == null) say("Сообщений нет")
                else say("Сообщение от ${ContactResolver.nameByNumber(app, s.from)}. ${s.body}", shown = "Читаю сообщение")
            }

            // здоровье и заметки
            Command.PillTaken -> {
                pills.add("принял")
                say("Хорошо, отметил")
            }
            Command.PillToday -> {
                val start = startOfDay()
                val today = pills.all().filter { it.time >= start }
                if (today.isEmpty()) say("Сегодня вы ещё не отмечали приём таблеток")
                else say("Сегодня вы принимали таблетки в " + today.joinToString(", ") { hm(it.time) })
            }
            is Command.BpRecord -> {
                val v = cmd.values
                val text = if (v.size >= 3) "${v[0]} на ${v[1]}, пульс ${v[2]}" else "${v[0]} на ${v[1]}"
                bp.add(text)
                say("Записал давление $text")
            }
            Command.BpRead -> {
                val list = bp.all().takeLast(3)
                if (list.isEmpty()) say("Записей о давлении пока нет")
                else say(list.joinToString(". ") { "${actions.dateTimeText(it.time)}, ${it.text}" })
            }
            is Command.NoteAdd -> {
                notes.add(cmd.text)
                say("Записал")
            }
            Command.NoteRead -> {
                val list = notes.all().takeLast(5)
                if (list.isEmpty()) say("Заметок нет")
                else say("Ваши заметки. " + list.joinToString(". ") { it.text })
            }
            Command.NoteClear -> ask("Удалить все заметки? Скажите да или нет") {
                notes.clear()
                say("Заметки удалены")
            }

            // время
            is Command.SetAlarm -> say(actions.setAlarm(cmd.hour, cmd.minute))
            is Command.AlarmIn -> say(actions.alarmIn(cmd.seconds))
            is Command.SetTimer -> say(actions.setTimer(cmd.seconds))

            // сведения
            Command.Time -> say(actions.timeText())
            Command.Date -> say(actions.dateText())
            Command.Battery -> say(actions.batteryText())
            is Command.Calc -> {
                val r = Calc.evaluate(cmd.tokens)
                if (r == null) say("Не получилось посчитать. Скажите, например: сколько будет двенадцать умножить на семь")
                else say("Будет ${Calc.format(r)}")
            }
            Command.CalendarToday -> say(actions.calendarToday())
            Command.Birthdays -> say(actions.birthdaysToday())

            // телефон
            is Command.Torch -> say(actions.torch(cmd.on))
            Command.VolUp -> say(actions.volume(+3))
            Command.VolDown -> say(actions.volume(-3))
            Command.VolMax -> say(actions.volumeMax())
            Command.Mute -> say(actions.ringer(silent = true))
            Command.Unmute -> say(actions.ringer(silent = false))
            Command.BrightUp -> say(actions.brightness(+60))
            Command.BrightDown -> say(actions.brightness(-60))
            is Command.Dnd -> say(actions.dnd(cmd.on))
            is Command.OpenApp -> speakThen("Открываю ${actions.appTitle(cmd.target)}") {
                if (!actions.openApp(cmd.target)) say("Не нашёл это приложение на телефоне")
            }
            Command.Music -> speakThen("Включаю музыку") {
                if (!actions.openMusic()) say("Музыкальное приложение не найдено")
            }
            Command.Balance -> {
                _state.value = UiState(status = "Узнаю баланс…", busy = true)
                actions.balance { text -> main.post { say(text) } }
            }

            // развлечения
            Command.ReadText -> speakThen("Сейчас включу камеру") { openCamera(OcrActivity.MODE_TEXT) }
            Command.WhatColor -> speakThen("Сейчас включу камеру") { openCamera(OcrActivity.MODE_COLOR) }
            Command.ReadScreen -> {
                val t = com.zardov.grandfather.assist.ScreenText.fresh()
                say(
                    if (t.isBlank()) "Не вижу, что на экране. Откройте нужную программу и удерживайте боковую кнопку, потом скажите: что на экране."
                    else t,
                )
            }
            Command.Joke -> say(Fun.joke())
            Command.Riddle -> {
                val r = Fun.riddle()
                _state.value = UiState(status = r.question, busy = true)
                lastReply = r.question
                speaker.speak(r.question) {
                    main.postDelayed({ say("Ответ: ${r.answer}") }, 6000)
                }
            }
            Command.Compliment -> say(Fun.compliment())

            // безопасность
            Command.Ambulance -> {
                val n = prefs.emergencyNumber
                ask("Вызвать скорую по номеру $n? Скажите да или нет") {
                    speakThen("Звоню") { actions.dial(n) }
                }
            }
            Command.Sos -> sos()

            // служебные
            Command.Repeat -> say(lastReply.ifBlank { "Мне пока нечего повторять" })
            Command.Stop -> {
                speaker.stop()
                voice.cancel()
                _state.value = UiState()
            }
            Command.Help -> say(HELP)
            is Command.Hint -> say(cmd.text)
            Command.Unknown -> say("Не понял. Нажмите кнопку и повторите. Или скажите: что ты умеешь")
        }
    }

    private fun callByName(spoken: String) {
        val contact = ContactResolver.findByName(getApplication(), actions.resolveAlias(spoken))
        if (contact == null) say("Не нашёл в контактах: $spoken") else dialAfterSpeech(contact.name, contact.number)
    }

    private fun dialAfterSpeech(name: String, number: String) {
        speakThen("Звоню $name") { actions.dial(number) }
    }

    private fun readSms() {
        val app = getApplication<Application>()
        val list = SmsInbox.takeUnread(app)
        if (list.isEmpty()) {
            say("Новых сообщений нет")
            return
        }
        val text = list.joinToString(" ") {
            "Сообщение от ${ContactResolver.nameByNumber(app, it.from)}. ${it.body}."
        }
        say(text, shown = "Читаю сообщения")
    }

    private fun sos() {
        val phones = prefs.sosList()
        if (phones.isEmpty()) {
            say("Не заданы номера для помощи. Родным нужно открыть настройки приложения")
            return
        }
        val link = actions.locationLink()
        val message = "Мне нужна помощь!" + (link?.let { " Я здесь: $it" } ?: "")
        val failed = phones.count { runCatching { actions.sendSms(it, message) }.isFailure }
        val spoken = if (failed == phones.size) "Не удалось отправить сообщение. Звоню" else "Отправляю сообщение родным и звоню"
        speakThen(spoken) { actions.dial(phones.first()) }
    }

    // ---------- речь и диалог ----------

    private fun openCamera(mode: String) {
        val app = getApplication<Application>()
        app.startActivity(
            android.content.Intent(app, OcrActivity::class.java)
                .putExtra(OcrActivity.EXTRA_MODE, mode)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Говорит вслух, показывает текст на экране и по окончании освобождает кнопку. */
    private fun say(text: String, shown: String = text) {
        lastReply = text
        _state.value = UiState(status = shown, busy = true)
        speaker.speak(text) { _state.value = UiState() }
    }

    /** Сначала говорит, потом (уже в главном потоке) делает действие. */
    private fun speakThen(text: String, action: () -> Unit) {
        lastReply = text
        _state.value = UiState(status = text, busy = true)
        speaker.speak(text) {
            main.post {
                _state.value = UiState()
                guard(action)
            }
        }
    }

    /** Задаёт вопрос и ждёт «да» или «нет». */
    private fun ask(prompt: String, onYes: () -> Unit) {
        lastReply = prompt
        _state.value = UiState(status = prompt, busy = true)
        speaker.speak(prompt) {
            main.post {
                voice.listen { answer ->
                    guard {
                        when (CommandParser.yesNo(answer)) {
                            true -> onYes()
                            false -> say("Хорошо, не буду")
                            null -> say("Не понял, отменил")
                        }
                    }
                }
            }
        }
    }

    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun hm(millis: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return "${c.get(Calendar.HOUR_OF_DAY)}:${"%02d".format(c.get(Calendar.MINUTE))}"
    }

    override fun onCleared() {
        voice.cancel()
        speaker.stop()
    }

    private companion object {
        const val HELP = "Я умею звонить, читать и писать сообщения, говорить время и дату, " +
            "ставить будильник и таймер, включать фонарик, менять громкость и яркость, " +
            "вести заметки и журнал давления, напоминать о таблетках, считать, " +
            "читать текст с камеры, называть цвет, рассказывать анекдоты и загадки. Нажмите кнопку и скажите, что нужно."
    }
}
