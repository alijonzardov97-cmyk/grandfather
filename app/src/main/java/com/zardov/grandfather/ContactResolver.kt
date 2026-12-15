package com.zardov.grandfather

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

data class Contact(val name: String, val number: String)

object ContactResolver {

    /** Лучшее совпадение по произнесённому имени или null. */
    fun findByName(context: Context, spoken: String): Contact? {
        var best: Contact? = null
        var bestScore = 0.0
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val number = c.getString(1) ?: continue
                val score = CommandParser.nameScore(spoken, name)
                if (score > bestScore) {
                    bestScore = score
                    best = Contact(name, number)
                }
            }
        }
        return if (bestScore >= 0.99) best else null
    }

    /** Имя контакта по номеру (для озвучки SMS); если не найден, возвращает сам номер. */
    fun nameByNumber(context: Context, number: String): String {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number),
        )
        return try {
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: number
        } catch (e: SecurityException) {
            number
        }
    }
}
