package com.zardov.grandfather

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import java.util.concurrent.atomic.AtomicBoolean

/** Состояние входящего звонка: пока звонит, кнопка отвечает на звонок. */
object CallState {
    @Volatile var ringing = false
    @Volatile var lastAnnounced: String? = null
}

/** Объявляет вслух, кто звонит. Нужны разрешения READ_PHONE_STATE и READ_CALL_LOG. */
class CallReceiver : BroadcastReceiver() {

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                CallState.ringing = true
                val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                if (number != null && number != CallState.lastAnnounced) {
                    CallState.lastAnnounced = number
                    val who = ContactResolver.nameByNumber(context, number)

                    val pr = goAsync()
                    val done = AtomicBoolean(false)
                    fun finish() {
                        if (done.compareAndSet(false, true)) pr.finish()
                    }
                    Handler(Looper.getMainLooper()).postDelayed({ finish() }, 9000)
                    Speaker.get(context).speak("Звонит $who. Нажмите кнопку, чтобы ответить.") { finish() }
                }
            }

            else -> {
                CallState.ringing = false
                CallState.lastAnnounced = null
            }
        }
    }
}
