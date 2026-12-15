package com.zardov.grandfather

import android.content.Context

data class StoredSms(val from: String, val body: String, val time: Long)

/** Простое хранилище непрочитанных SMS (в SharedPreferences, до 20 штук). */
object SmsStore {
    private const val PREFS = "sms_store"
    private const val KEY = "unread"
    private const val SEP = "\u0001"
    private const val FIELD = "\u0002"
    private const val MAX = 20

    @Synchronized
    fun add(context: Context, sms: StoredSms) {
        val list = load(context).toMutableList()
        list.add(sms)
        save(context, list.takeLast(MAX))
    }

    /** Возвращает все непрочитанные и очищает хранилище. */
    @Synchronized
    fun takeAll(context: Context): List<StoredSms> {
        val list = load(context)
        save(context, emptyList())
        return list
    }

    @Synchronized
    fun count(context: Context): Int = load(context).size

    private fun load(context: Context): List<StoredSms> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split(SEP).mapNotNull {
            val p = it.split(FIELD)
            if (p.size == 3) StoredSms(p[0], p[1], p[2].toLongOrNull() ?: 0L) else null
        }
    }

    private fun save(context: Context, list: List<StoredSms>) {
        val raw = list.joinToString(SEP) { "${it.from}$FIELD${it.body}$FIELD${it.time}" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, raw).apply()
    }
}
