package com.zardov.grandfather

import android.content.Context

/** Простой журнал записей с временем (заметки, давление, приём таблеток). До 100 записей. */
class LogStore(context: Context, name: String) {
    data class Entry(val time: Long, val text: String)

    private val p = context.applicationContext.getSharedPreferences("log_$name", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<Entry> {
        val raw = p.getString("v", "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split('\n').mapNotNull { line ->
            val i = line.indexOf('|')
            if (i <= 0) return@mapNotNull null
            val t = line.substring(0, i).toLongOrNull() ?: return@mapNotNull null
            Entry(t, line.substring(i + 1))
        }
    }

    @Synchronized
    fun add(text: String, time: Long = System.currentTimeMillis()) {
        val list = (all() + Entry(time, text.replace('\n', ' '))).takeLast(100)
        save(list)
    }

    @Synchronized
    fun clear() = save(emptyList())

    fun lastMillis(): Long = all().maxOfOrNull { it.time } ?: 0L

    private fun save(list: List<Entry>) {
        p.edit().putString("v", list.joinToString("\n") { "${it.time}|${it.text}" }).apply()
    }
}
