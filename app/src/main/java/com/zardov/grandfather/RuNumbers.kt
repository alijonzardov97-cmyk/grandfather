package com.zardov.grandfather

sealed interface Tok {
    data class Num(val value: Double) : Tok
    data class Word(val text: String) : Tok
}

/** Разбор чисел из русской речи: «сто двадцать пять», «восемь тридцать», «12», «3,5». */
object RuNumbers {
    private val units = mapOf(
        "ноль" to 0, "нуль" to 0, "один" to 1, "одна" to 1, "одну" to 1, "одно" to 1,
        "два" to 2, "две" to 2, "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6,
        "семь" to 7, "восемь" to 8, "девять" to 9,
    )
    private val teens = mapOf(
        "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12, "тринадцать" to 13,
        "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16, "семнадцать" to 17,
        "восемнадцать" to 18, "девятнадцать" to 19,
    )
    private val tens = mapOf(
        "двадцать" to 20, "тридцать" to 30, "сорок" to 40, "пятьдесят" to 50,
        "шестьдесят" to 60, "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90,
    )
    private val hundreds = mapOf(
        "сто" to 100, "двести" to 200, "триста" to 300, "четыреста" to 400, "пятьсот" to 500,
        "шестьсот" to 600, "семьсот" to 700, "восемьсот" to 800, "девятьсот" to 900,
    )
    private val digits = Regex("""^\d+(?:[.,]\d+)?$""")

    // Ранги: единицы 1, 10–19 → 2, десятки 3, сотни 4, «тысяча» 5.
    private fun allowed(last: Int, rank: Int): Boolean =
        (last == 5 && rank < 5) || (last == 4 && rank < 4) || (last == 3 && rank == 1)

    fun scan(tokens: List<String>): List<Tok> {
        val out = ArrayList<Tok>()
        var total = 0L
        var cur = 0
        var last = 0
        var active = false

        fun flush() {
            if (active) {
                out += Tok.Num((total + cur).toDouble())
                total = 0; cur = 0; last = 0; active = false
            }
        }

        for (t in tokens) {
            if (digits.matches(t)) {
                flush()
                out += Tok.Num(t.replace(',', '.').toDouble())
                continue
            }
            if (t.startsWith("тысяч")) {
                total += (if (cur == 0) 1 else cur) * 1000L
                cur = 0; last = 5; active = true
                continue
            }
            var rank = 0
            var value = 0
            units[t]?.let { rank = 1; value = it }
            teens[t]?.let { rank = 2; value = it }
            tens[t]?.let { rank = 3; value = it }
            hundreds[t]?.let { rank = 4; value = it }
            if (rank > 0) {
                if (active && !allowed(last, rank)) flush()
                cur += value
                last = rank
                active = true
            } else {
                flush()
                out += Tok.Word(t)
            }
        }
        flush()
        return out
    }

    fun extract(tokens: List<String>): List<Int> =
        scan(tokens).filterIsInstance<Tok.Num>().map { it.value.toInt() }
}
