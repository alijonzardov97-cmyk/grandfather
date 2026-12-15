package com.zardov.grandfather

import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** Голосовой калькулятор: «двенадцать умножить на семь», «сто плюс двадцать пять». */
object Calc {

    private fun opOf(w: String): Char? = when {
        w == "плюс" || w == "+" -> '+'
        w == "минус" || w == "-" -> '-'
        w.startsWith("умнож") || w == "x" || w == "х" || w == "*" || w == "×" -> '*'
        w.startsWith("раздел") || w.startsWith("подел") || w == "/" -> '/'
        else -> null
    }

    /** Возвращает результат или null, если выражение не получилось разобрать. */
    fun evaluate(tokens: List<String>): Double? {
        val nums = ArrayList<Double>()
        val ops = ArrayList<Char>()
        var neg = false

        for (t in RuNumbers.scan(tokens)) {
            when (t) {
                is Tok.Num -> {
                    if (nums.size > ops.size) return null // два числа подряд
                    nums += if (neg) -t.value else t.value
                    neg = false
                }
                is Tok.Word -> {
                    val op = opOf(t.text) ?: continue // «сколько», «будет», «на» и т.п.
                    if (nums.size == ops.size) {
                        if (op == '-') neg = true else return null
                    } else {
                        ops += op
                    }
                }
            }
        }
        if (nums.isEmpty() || nums.size != ops.size + 1) return null

        var i = 0
        while (i < ops.size) {
            if (ops[i] == '*' || ops[i] == '/') {
                val r = if (ops[i] == '*') {
                    nums[i] * nums[i + 1]
                } else {
                    if (nums[i + 1] == 0.0) return null
                    nums[i] / nums[i + 1]
                }
                nums[i] = r
                nums.removeAt(i + 1)
                ops.removeAt(i)
            } else {
                i++
            }
        }
        var res = nums[0]
        for (j in ops.indices) {
            res = if (ops[j] == '+') res + nums[j + 1] else res - nums[j + 1]
        }
        return res
    }

    fun format(d: Double): String =
        if (abs(d - round(d)) < 1e-9 && abs(d) < 1e12) {
            round(d).toLong().toString()
        } else {
            String.format(Locale("ru"), "%.2f", d).trimEnd('0').trimEnd(',')
        }
}
