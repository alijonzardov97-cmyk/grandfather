package com.zardov.grandfather

/** Разбор времени для будильников и таймеров. */
object TimeParser {
    data class Hm(val hour: Int, val minute: Int)

    private val clockRegex = Regex("""(\d{1,2})[:.](\d{2})""")

    /** «в семь утра», «в 7:30», «в девять вечера», «в восемь тридцать». */
    fun parseClock(text: String, tokens: List<String>): Hm? {
        var hour: Int
        var minute = 0

        val m = clockRegex.find(text)
        if (m != null) {
            hour = m.groupValues[1].toInt()
            minute = m.groupValues[2].toInt()
        } else {
            val nums = RuNumbers.extract(tokens)
            if (nums.isEmpty()) return null
            hour = nums[0]
            if (nums.size >= 2 && nums[1] in 0..59) minute = nums[1]
        }
        if (hour !in 0..23 || minute !in 0..59) return null

        val morning = tokens.any { it.startsWith("утр") }
        val evening = tokens.any { it.startsWith("вечер") }
        val day = tokens.any { it == "дня" || it.startsWith("днем") }
        val night = tokens.any { it.startsWith("ночи") || it.startsWith("ночью") }

        if (hour <= 12) {
            when {
                morning && hour == 12 -> hour = 0
                (evening || day) && hour < 12 -> hour += 12
                night && hour == 12 -> hour = 0
            }
        }
        return Hm(hour, minute)
    }

    /** «через десять минут», «на два часа», «через час», «полчаса» → секунды. */
    fun parseDurationSec(tokens: List<String>): Int? {
        if (tokens.any { it == "полчаса" }) return 1800
        val half = tokens.indexOfFirst { it == "полтора" || it == "полторы" }
        if (half >= 0) {
            val next = tokens.getOrNull(half + 1).orEmpty()
            return if (next.startsWith("мин")) 90 else 5400
        }

        val toks = RuNumbers.scan(tokens)
        var total = 0
        var found = false
        for (i in toks.indices) {
            val t = toks[i] as? Tok.Word ?: continue
            val unit = when {
                t.text.startsWith("секунд") -> 1
                t.text.startsWith("минут") -> 60
                t.text.startsWith("час") -> 3600
                else -> 0
            }
            if (unit > 0) {
                val prev = toks.getOrNull(i - 1)
                val n = if (prev is Tok.Num) prev.value.toInt() else 1
                total += n * unit
                found = true
            }
        }
        return if (found && total > 0) total else null
    }
}
