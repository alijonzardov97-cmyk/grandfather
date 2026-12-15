package com.zardov.grandfather

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/** Принимает входящие SMS: сохраняет и сообщает вслух, что пришло сообщение. */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        // Длинное SMS приходит кусками от одного отправителя — склеиваем.
        val bySender = LinkedHashMap<String, StringBuilder>()
        for (p in parts) {
            val from = p.originatingAddress ?: continue
            bySender.getOrPut(from) { StringBuilder() }.append(p.messageBody.orEmpty())
        }

        val speaker = Speaker.get(context)
        for ((from, body) in bySender) {
            SmsStore.add(context, StoredSms(from, body.toString(), System.currentTimeMillis()))
            val who = ContactResolver.nameByNumber(context, from)
            speaker.speak("Новое сообщение от $who. Нажмите кнопку и скажите: прочитай сообщения.")
        }
    }
}
