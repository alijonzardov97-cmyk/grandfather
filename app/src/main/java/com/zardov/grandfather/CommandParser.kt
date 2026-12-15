package com.zardov.grandfather

/** Что дед попросил сделать. */
sealed interface Command {
    data class Call(val name: String) : Command
    data object ReadSms : Command
    data object Unknown : Command
}

object CommandParser {

    private val callRegex = Regex("""^(?:позвони|звони|позвонить|набери|вызови)\s+(?:мне\s+)?(.+)$""")
    private val smsRegex = Regex("""(?:прочита|читай|чита|огласи|скажи).*(?:сообщени|смс|sms|письм)""")
    private val fillers = setOf("пожалуйста", "а", "ну", "это", "-")

    fun parse(raw: String?): Command {
        val text = normalize(raw)
        if (text.isEmpty()) return Command.Unknown

        callRegex.find(text)?.let { m ->
            val name = m.groupValues[1]
                .split(' ')
                .filter { it.isNotBlank() && it !in fillers }
                .joinToString(" ")
            if (name.isNotEmpty()) return Command.Call(name)
        }
        if (smsRegex.containsMatchIn(text)) return Command.ReadSms
        return Command.Unknown
    }

    private fun normalize(raw: String?): String =
        raw.orEmpty()
            .lowercase()
            .replace('ё', 'е')
            .replace(Regex("""[.,!?;:]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    /**
     * Нечёткое сравнение произнесённого имени с именем контакта.
     * Русские падежи ("Ивану", "Ивана") отличаются только окончанием, поэтому
     * сравниваем по общему началу слова. Возвращает оценку 0..1, 0 — не совпало.
     */
    fun nameScore(spoken: String, contactName: String): Double {
        val s = normalize(spoken).split(' ').filter { it.isNotBlank() }
        val c = normalize(contactName).split(' ').filter { it.isNotBlank() }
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
