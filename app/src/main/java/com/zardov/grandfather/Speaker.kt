package com.zardov.grandfather

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/** Обёртка над системным TTS (работает офлайн, если установлен русский голос). */
class Speaker private constructor(context: Context) {

    private var ready = false
    private val pending = ArrayDeque<Pair<String, (() -> Unit)?>>()
    private val callbacks = HashMap<String, () -> Unit>()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("ru", "RU")
            tts.setSpeechRate(0.85f) // чуть медленнее для пожилого слушателя
            ready = true
            while (pending.isNotEmpty()) {
                val (text, done) = pending.removeFirst()
                speak(text, done)
            }
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
        })
    }

    private fun finish(id: String?) {
        val cb = synchronized(callbacks) { callbacks.remove(id) }
        cb?.invoke()
    }

    /** Произносит [text]; [onDone] вызывается после окончания речи (не в главном потоке). */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!ready) {
            pending.addLast(text to onDone)
            return
        }
        val id = UUID.randomUUID().toString()
        if (onDone != null) synchronized(callbacks) { callbacks[id] = onDone }
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, id)
    }

    fun stop() {
        tts.stop()
    }

    companion object {
        @Volatile private var instance: Speaker? = null

        fun get(context: Context): Speaker =
            instance ?: synchronized(this) {
                instance ?: Speaker(context.applicationContext).also { instance = it }
            }
    }
}
