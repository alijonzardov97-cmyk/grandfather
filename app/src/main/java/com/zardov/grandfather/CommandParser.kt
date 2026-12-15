package com.zardov.grandfather

/** Что дед попросил сделать. */
sealed interface Command {
    // Звонки
    data class Call(val name: String) : Command
    data object CallBack : Command
    data object MissedCalls : Command
    data object HangUp : Command

    // Сообщения
    data class SendSms(val name: String, val text: String) : Command
    data object ReadSms : Command
    data object ReadLastSms : Command

    // Здоровье и заметки
    data object PillTaken : Command
    data object PillToday : Command
    data class BpRecord(val values: List<Int>) : Command
    data object BpRead : Command
    data class NoteAdd(val text: String) : Command
    data object NoteRead : Command
    data object NoteClear : Command

    // Время
    data class SetAlarm(val hour: Int, val minute: Int) : Command
    data class AlarmIn(val seconds: Int) : Command
    data class SetTimer(val seconds: Int) : Command

    // Сведения
    data object Time : Command
    data object Date : Command
    data object Battery : Command
    data class Calc(val tokens: List<String>) : Command
    data object CalendarToday : Command
    data object Birthdays : Command

    // Телефон
    data class Torch(val on: Boolean) : Command
    data object VolUp : Command
    data object VolDown : Command
    data object VolMax : Command
    data object Mute : Command
    data object Unmute : Command
    data object BrightUp : Command
    data object BrightDown : Command
    data class Dnd(val on: Boolean) : Command
    data class OpenApp(val target: String) : Command
    data object Music : Command
    data object Balance : Command

    // Развлечения
    data object ReadText : Command
    data object WhatColor : Command
    data object ReadScreen : Command
    data object Joke : Command
    data object Riddle : Command
    data object Compliment : Command

    // Безопасность
    data object Sos : Command
    data object Ambulance : Command

    // Служебные
    data object Repeat : Command
    data object Stop : Command
    data object Help : Command
    data class Hint(val text: String) : Command
    data object Unknown : Command
}

object CommandParser {

    private val callWords = setOf("позвони", "звони", "позвонить", "набери", "вызови")
    private val fillers = setOf("пожалуйста", "а", "ну", "это", "-", "мне")
    private val yes = setOf("да", "давай", "конечно", "угу", "ага", "отправляй", "отправь", "верно", "подтверждаю", "ладно", "хорошо")
    private val no = setOf("нет", "не", "отмена", "стоп", "неа", "отставить")

    /** true = да, false = нет, null = не понял. */
    fun yesNo(raw: String?): Boolean? {
        val tk = Text.tokens(Text.normalize(raw))
        if (tk.any { it in no }) return false
        if (tk.any { it in yes }) return true
        return null
    }

    fun parse(raw: String?): Command {
        val text = Text.normalize(raw)
        if (text.isEmpty()) return Command.Unknown
        val tk = Text.tokens(text)
        if (tk.isEmpty()) return Command.Unknown

        fun w(vararg stems: String) = tk.any { t -> stems.any { t.startsWith(it) } }
        fun e(vararg words: String) = tk.any { it in words }
        fun has(vararg parts: String) = parts.any { text.contains(it) }

        // --- служебные ---
        if (tk.size <= 3 && e("стоп", "отмена", "хватит", "замолчи", "тихо")) return Command.Stop
        if (e("повтори", "повторите")) return Command.Repeat
        if (has("что ты умеешь", "что умеешь", "что можешь", "что ты можешь") || e("помощь")) return Command.Help

        // --- безопасность ---
        if (e("скорую", "скорая", "скорой")) return Command.Ambulance
        if (e("помогите") || has("мне плохо", "нужна помощь", "я упал")) return Command.Sos

        // --- звонки ---
        if (has("положи трубку", "заверши звонок", "завершить звонок", "сбрось звонок")) return Command.HangUp
        if (w("пропущенн") || has("кто звонил", "кто мне звонил")) return Command.MissedCalls
        if (w("перезвон")) return Command.CallBack
        if (tk[0] in callWords) {
            val name = tk.drop(1).filter { it !in fillers }.joinToString(" ")
            if (name.isNotEmpty()) return Command.Call(name)
            return Command.Hint("Скажите так: позвони Ивану")
        }

        // --- сообщения ---
        if (w("прочита", "читай", "огласи", "зачитай") && w("послед") && !w("заметк", "давлен")) {
            return Command.ReadLastSms
        }
        if (tk[0] in setOf("напиши", "написать", "отправь", "отправить", "пошли")) {
            var rest = tk.drop(1)
            if (rest.firstOrNull()?.let { it.startsWith("смс") || it.startsWith("сообщени") || it == "sms" } == true) {
                rest = rest.drop(1)
            }
            if (rest.isNotEmpty() && !rest[0].startsWith("заметк")) {
                val k = rest.indexOf("что")
                val name = if (k > 0) rest.take(k).joinToString(" ") else rest[0]
                val body = (if (k > 0) rest.drop(k + 1) else rest.drop(1)).joinToString(" ")
                return if (body.isNotBlank()) {
                    Command.SendSms(name, body.replaceFirstChar { it.uppercase() })
                } else {
                    Command.Hint("Скажите так: напиши Ивану, что я приду вечером")
                }
            }
        }
        if (w("прочита", "читай", "огласи", "зачитай") && w("сообщени", "смс", "sms")) return Command.ReadSms

        // --- лекарства, давление, заметки ---
        if (w("выпил", "принял", "принята") && w("таблет", "лекарств", "пилюл")) return Command.PillTaken
        if (has("что я пил", "какие таблетки") || (w("принимал") && w("таблет", "лекарств"))) return Command.PillToday
        if (w("давлен")) {
            if (w("запиши", "запомни", "записать")) {
                val nums = RuNumbers.extract(tk)
                return if (nums.size >= 2) Command.BpRecord(nums)
                else Command.Hint("Скажите так: запиши давление сто двадцать на восемьдесят")
            }
            return Command.BpRead
        }
        if (w("заметк") || w("записывал")) {
            if (w("удал", "очист", "сотри")) return Command.NoteClear
            if (w("запиши", "добавь", "создай", "запомни")) return noteAdd(tk)
            return Command.NoteRead
        }
        if (tk[0] == "запиши" || tk[0] == "запомни") return noteAdd(tk)

        // --- будильник и таймер ---
        if (w("таймер")) {
            val s = TimeParser.parseDurationSec(tk)
            return if (s != null) Command.SetTimer(s) else Command.Hint("Скажите так: таймер на десять минут")
        }
        if (w("будильник", "разбуди")) {
            if (e("через")) {
                val s = TimeParser.parseDurationSec(tk)
                return if (s != null) Command.AlarmIn(s) else Command.Hint("Скажите так: разбуди меня через час")
            }
            val hm = TimeParser.parseClock(text, tk)
            return if (hm != null) Command.SetAlarm(hm.hour, hm.minute)
            else Command.Hint("Скажите так: разбуди меня в семь утра")
        }

        // --- сведения ---
        if (has("который час", "сколько времени", "скажи время", "сколько сейчас времени") || text == "время") return Command.Time
        if (has("какое число", "какая дата", "какой сегодня день", "день недели", "какой день", "какое сегодня число")) return Command.Date
        if (has("день рожден")) return Command.Birthdays
        if (w("заряд", "батаре")) return Command.Battery
        if (has("что у меня сегодня", "какие планы", "какие дела") || w("календар", "событи")) return Command.CalendarToday
        if (text.startsWith("сколько будет") || w("посчитай", "реши", "вычисли") || e("плюс", "минус") || w("умнож", "раздели", "подели")) {
            return Command.Calc(tk)
        }

        // --- глаза: камера и экран ---
        if (has("что на экране", "что написано на экране", "прочитай экран", "прочти экран", "прочитай что на экране")) return Command.ReadScreen
        if (w("цвет") && w("какой", "какого", "какое", "назови")) return Command.WhatColor
        if (has("что здесь написано", "что тут написано", "что написано", "прочитай текст", "прочти текст",
                "прочитай ценник", "прочитай лекарство", "прочитай надпись", "прочитай что написано", "прочитай это")) return Command.ReadText

        // --- телефон ---
        if (w("фонар")) return Command.Torch(on = !w("выключ", "погас", "отключ", "убери"))
        if (has("включи звук", "со звуком")) return Command.Unmute
        if (has("без звука", "выключи звук", "отключи звук")) return Command.Mute
        if (has("на максимум", "максимальн") && w("громк", "звук", "максим")) return Command.VolMax
        if (w("громче", "погромче", "прибавь") || has("увеличь громкость", "увеличь звук", "добавь звук", "добавь громкость")) return Command.VolUp
        if (w("тише", "потише", "убавь") || has("уменьши громкость", "уменьши звук")) return Command.VolDown
        if (w("ярче", "светлее") || has("увеличь яркость", "добавь яркость")) return Command.BrightUp
        if (w("темнее", "тусклее") || has("уменьши яркость")) return Command.BrightDown
        if (has("не беспокоить")) return Command.Dnd(on = !w("выключ", "отключ"))
        if (has("баланс", "денег на счет", "остаток на счет")) return Command.Balance
        if (w("музык") && w("включи", "поставь", "запусти")) return Command.Music
        if (w("открой", "открыть", "запусти", "включи")) {
            appTarget(tk)?.let { return Command.OpenApp(it) }
        }

        // --- развлечения ---
        if (w("анекдот", "шутк")) return Command.Joke
        if (w("загадк")) return Command.Riddle
        if (w("комплимент", "подбодри") || has("что-нибудь хорошее", "что нибудь хорошее")) return Command.Compliment

        return Command.Unknown
    }

    private fun noteAdd(tk: List<String>): Command {
        val idxNote = tk.indexOfFirst { it.startsWith("заметк") }
        val rest = (if (idxNote >= 0) tk.drop(idxNote + 1) else tk.drop(1)).filter { it != "что" }
        val text = rest.joinToString(" ").trim()
        return if (text.isNotEmpty()) Command.NoteAdd(text.replaceFirstChar { it.uppercase() })
        else Command.Hint("Скажите так: запиши заметку купить хлеб")
    }

    private fun appTarget(tk: List<String>): String? {
        for (t in tk) {
            when {
                t.startsWith("камер") -> return "camera"
                t.startsWith("ватсап") || t.startsWith("вотсап") || t.startsWith("вацап") || t.startsWith("whatsapp") -> return "whatsapp"
                t.startsWith("телеграм") -> return "telegram"
                t.startsWith("галере") || t.startsWith("фото") -> return "gallery"
                t.startsWith("ютуб") || t.startsWith("youtube") -> return "youtube"
                t.startsWith("настройк") -> return "settings"
            }
        }
        return null
    }

    /**
     * Нечёткое сравнение произнесённого имени с именем контакта.
     * Русские падежи ("Ивану", "Ивана") отличаются только окончанием, поэтому
     * сравниваем по общему началу слова. Возвращает оценку 0..1, 0 — не совпало.
     */
    fun nameScore(spoken: String, contactName: String): Double {
        val s = Text.tokens(Text.normalize(spoken))
        val c = Text.tokens(Text.normalize(contactName))
        if (s.isEmpty() || c.isEmpty()) return 0.0

        var matched = 0
        for (sw in s) {
            if (c.any { wordsMatch(sw, it) }) matched++
        }
        return matched.toDouble() / s.size
    }

    private fun wordsMatch(a: String, b: String): Boolean {
        if (a == b) return true
        val common = a.commonPrefixWith(b).length
        val shorter = minOf(a.length, b.length)
        // Допускаем отличие в последних 2 буквах, но общая часть не короче 3 символов.
        return common >= 3 && common >= shorter - 2 && common >= a.length - 3
    }
}
