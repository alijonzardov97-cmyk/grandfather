package com.zardov.grandfather

import android.content.Context
import android.provider.Telephony

data class Sms(val from: String, val body: String, val time: Long)

/**
 * Чтение непрочитанных SMS прямо из входящих телефона.
 * Приложение не может пометить SMS прочитанными (это право SMS-приложения по умолчанию),
 * поэтому запоминаем время последнего озвученного сообщения и не читаем его повторно.
 */
object SmsInbox {
    private const val PREFS = "sms_inbox"
    private const val KEY_LAST_SPOKEN = "last_spoken"
    private const val MAX_MESSAGES = 10

    /** Самое последнее SMS во входящих (прочитанное или нет). */
    fun last(context: Context): Sms? {
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null, null,
            "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            if (c.moveToFirst()) {
                return Sms(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getLong(2))
            }
        }
        return null
    }

    /**
     * Непрочитанные и ещё не озвученные SMS, от старых к новым. Отмечает их озвученными.
     * Бросает [SecurityException], если нет разрешения READ_SMS.
     */
    @Synchronized
    fun takeUnread(context: Context): List<Sms> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_SPOKEN, 0L)

        val result = ArrayList<Sms>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.READ} = 0 AND ${Telephony.Sms.DATE} > ?",
            arrayOf(last.toString()),
            "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                result += Sms(
                    from = c.getString(0).orEmpty(),
                    body = c.getString(1).orEmpty(),
                    time = c.getLong(2),
                )
            }
        }

        val recent = result.takeLast(MAX_MESSAGES)
        recent.maxOfOrNull { it.time }?.let {
            prefs.edit().putLong(KEY_LAST_SPOKEN, it).apply()
        }
        return recent
    }
}
