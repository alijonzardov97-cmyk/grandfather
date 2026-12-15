package com.zardov.grandfather

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/**
 * Голос приложения. Главный вариант: нейросетевой офлайн-голос ([NeuralVoice]).
 * Если его нет в сборке или он не запустился, работает системный TTS.
 * Системный: сначала пробуем движок Google (голос обычно приятнее, чем встроенный Samsung),
 * если его нет, берём движок по умолчанию. Из русских голосов выбираем лучший по качеству.
 */
class Speaker private constructor(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayDeque<Pair<String, (() -> Unit)?>>()
    private val callbacks = HashMap<String, () -> Unit>()
    private val lock = Any()

    @Volatile private var neural: NeuralVoice? = null

    init {
        CrashLog.install(appContext)
        // Нейросетевой голос грузится в фоне; пока грузится, фразы ждут в очереди.
        Thread({
            val n = NeuralVoice.create(appContext)
            if (n != null) {
                n.onFailure = { text, done ->
                    neural = null
                    n.stop()
                    if (tts == null) create(GOOGLE_TTS)
                    speak(text, done)
                }
                neural = n
                flushPending()
            } else {
                create(GOOGLE_TTS)
            }
        }, "speaker-init").start()
    }

    private fun flushPending() {
        val items = synchronized(lock) {
            val copy = pending.toList()
            pending.clear()
            copy
        }
        for ((text, done) in items) speak(text, done)
    }

    private fun create(engine: String?) {
        var created: TextToSpeech? = null
        created = TextToSpeech(appContext, { status ->
            val t = created
            if (status == TextToSpeech.SUCCESS && t != null) {
                setup(t)
            } else if (engine != null) {
                t?.shutdown()
                create(null) // Google TTS не установлен — берём движок по умолчанию
            }
        }, engine)
    }

    private fun setup(t: TextToSpeech) {
        t.language = Locale("ru", "RU")
        pickBestRussianVoice(t)
        t.setSpeechRate(SPEECH_RATE)
        t.setPitch(PITCH)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
        })
        tts = t
        ready = true
        flushPending()
    }

    private fun pickBestRussianVoice(t: TextToSpeech) {
        val best = t.voices.orEmpty()
            .filter {
                it.locale.language == "ru" &&
                    !it.isNetworkConnectionRequired &&
                    it.features?.contains("notInstalled") != true
            }
            .sortedWith(compareByDescending<android.speech.tts.Voice> { it.quality }.thenBy { it.latency })
            .firstOrNull()
        if (best != null) t.voice = best
    }

    private fun finish(id: String?) {
        val cb = synchronized(callbacks) { callbacks.remove(id) }
        cb?.invoke()
    }

    /** Произносит [text]; [onDone] вызывается после окончания речи (не в главном потоке). */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        neural?.let {
            it.speak(text, onDone)
            return
        }
        val t = tts
        if (!ready || t == null) {
            synchronized(lock) { pending.addLast(text to onDone) }
            return
        }
        val id = UUID.randomUUID().toString()
        if (onDone != null) synchronized(callbacks) { callbacks[id] = onDone }
        t.speak(text, TextToSpeech.QUEUE_ADD, null, id)
    }

    fun stop() {
        neural?.stop()
        tts?.stop()
    }

    companion object {
        private const val GOOGLE_TTS = "com.google.android.tts"

        // Медленнее обычного: для пожилого слушателя (1.0 = норма).
        private const val SPEECH_RATE = 0.7f
        private const val PITCH = 0.95f

        @Volatile private var instance: Speaker? = null

        fun get(context: Context): Speaker =
            instance ?: synchronized(this) {
                instance ?: Speaker(context.applicationContext).also { instance = it }
            }
    }
}
