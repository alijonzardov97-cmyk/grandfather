package com.zardov.grandfather

import android.content.Context

/** Настройки, которые задают родные (экран настроек). */
class AppPrefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Строки вида «сын = Алижон». */
    var aliases: String
        get() = p.getString("aliases", "").orEmpty()
        set(v) = p.edit().putString("aliases", v).apply()

    /** Номера для сигнала SOS через запятую. */
    var sosPhones: String
        get() = p.getString("sos", "").orEmpty()
        set(v) = p.edit().putString("sos", v).apply()

    var emergencyNumber: String
        get() = p.getString("emergency", "103").orEmpty().ifBlank { "103" }
        set(v) = p.edit().putString("emergency", v).apply()

    /** Время приёма лекарств через запятую: «08:00, 13:30, 20:00». */
    var pillTimes: String
        get() = p.getString("pill_times", "").orEmpty()
        set(v) = p.edit().putString("pill_times", v).apply()

    var pillText: String
        get() = p.getString("pill_text", "Пора выпить таблетку").orEmpty().ifBlank { "Пора выпить таблетку" }
        set(v) = p.edit().putString("pill_text", v).apply()

    /** USSD-код проверки баланса у оператора. */
    var ussd: String
        get() = p.getString("ussd", "*100#").orEmpty().ifBlank { "*100#" }
        set(v) = p.edit().putString("ussd", v).apply()

    fun aliasMap(): Map<String, String> =
        aliases.lines().mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) return@mapNotNull null
            val k = line.substring(0, i).trim()
            val v = line.substring(i + 1).trim()
            if (k.isEmpty() || v.isEmpty()) null else k to v
        }.toMap()

    fun sosList(): List<String> =
        sosPhones.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** Пары (час, минута) из строки времени приёма. */
    fun pillTimeList(): List<Pair<Int, Int>> =
        pillTimes.split(',', ';', ' ').mapNotNull { s ->
            val m = Regex("""^(\d{1,2})[:.](\d{2})$""").find(s.trim()) ?: return@mapNotNull null
            val h = m.groupValues[1].toInt()
            val mi = m.groupValues[2].toInt()
            if (h in 0..23 && mi in 0..59) h to mi else null
        }.distinct().take(8)
}
