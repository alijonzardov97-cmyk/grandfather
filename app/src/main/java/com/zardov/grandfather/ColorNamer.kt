package com.zardov.grandfather

import kotlin.math.max
import kotlin.math.min

/** Название цвета по RGB на русском (для «какого это цвета»). */
object ColorNamer {

    fun name(r: Int, g: Int, b: Int): String {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val mx = max(rf, max(gf, bf))
        val mn = min(rf, min(gf, bf))
        val v = mx
        val d = mx - mn
        val s = if (mx == 0f) 0f else d / mx

        var h = when {
            d == 0f -> 0f
            mx == rf -> 60f * (((gf - bf) / d) % 6f)
            mx == gf -> 60f * (((bf - rf) / d) + 2f)
            else -> 60f * (((rf - gf) / d) + 4f)
        }
        if (h < 0f) h += 360f

        if (v < 0.15f) return "чёрный"
        if (s < 0.15f) {
            return when {
                v > 0.85f -> "белый"
                v > 0.6f -> "светло-серый"
                v > 0.3f -> "серый"
                else -> "чёрный"
            }
        }
        return when {
            h < 15f || h >= 345f -> if (v < 0.45f) "тёмно-красный" else "красный"
            h < 40f -> if (v < 0.6f) "коричневый" else "оранжевый"
            h < 70f -> if (v < 0.55f) "коричневый" else "жёлтый"
            h < 160f -> "зелёный"
            h < 200f -> "бирюзовый"
            h < 255f -> if (s < 0.5f && v > 0.8f) "голубой" else "синий"
            h < 290f -> "фиолетовый"
            else -> if (v < 0.5f) "бордовый" else "розовый"
        }
    }
}
