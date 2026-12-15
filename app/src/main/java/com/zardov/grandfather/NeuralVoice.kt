package com.zardov.grandfather

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.concurrent.LinkedBlockingQueue

/**
 * Нейросетевой офлайн-голос (Piper через sherpa-onnx).
 * Модель лежит в assets/tts (её скачивает scripts/fetch_tts.sh) и при первом запуске
 * копируется во внутреннюю папку: espeak-ng читает данные только из файлов.
 * Если модели или библиотеки нет, [create] возвращает null, и Speaker берёт системный голос.
 */
class NeuralVoice private constructor(private val tts: OfflineTts, private val context: Context) {

    private class Item(val text: String, val done: (() -> Unit)?)

    private val queue = LinkedBlockingQueue<Item>()

    /** Вызывается, если синтез сломался: Speaker переключается на системный голос. */
    @Volatile var onFailure: ((text: String, done: (() -> Unit)?) -> Unit)? = null

    @Volatile private var cancelGeneration = 0
    @Volatile private var track: AudioTrack? = null

    private val worker = Thread({ loop() }, "neural-voice").apply {
        isDaemon = true
        start()
    }

    fun speak(text: String, onDone: (() -> Unit)?) {
        queue.put(Item(text, onDone))
    }

    /** Обрывает текущую речь и очищает очередь (колбэки оборванных фраз не вызываются). */
    fun stop() {
        cancelGeneration++
        queue.clear()
        try {
            track?.pause()
            track?.flush()
        } catch (_: IllegalStateException) {
        }
    }

    private fun loop() {
        while (true) {
            val item = queue.take()
            val gen = cancelGeneration
            val finished = try {
                synthesizeAndPlay(item.text, gen)
            } catch (e: Throwable) {
                Log.e(TAG, "speech failed", e)
                CrashLog.note(context, "Ошибка нейросетевого голоса:\n${Log.getStackTraceString(e)}")
                onFailure?.invoke(item.text, item.done)
                continue
            }
            if (finished && gen == cancelGeneration) {
                confirm(context)
                item.done?.invoke()
            }
        }
    }

    /** Возвращает true, если фраза доиграна до конца (не оборвана stop()). */
    private fun synthesizeAndPlay(text: String, gen: Int): Boolean {
        stage(context, "подготовка звука")
        val rate = tts.sampleRate()
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val at = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBuf, rate * 4)) // около секунды запаса
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = at
        var written = 0L
        try {
            at.play()
            // Режем текст на предложения: звук начинает играть, пока считается следующее.
            for (sentence in splitSentences(text)) {
                if (gen != cancelGeneration) return false
                stage(context, "расчёт речи")
                val audio = tts.generate(text = sentence, sid = 0, speed = SPEED)
                stage(context, "запись звука")
                val samples = audio.samples
                var off = 0
                while (off < samples.size && gen == cancelGeneration) {
                    val n = at.write(samples, off, samples.size - off, AudioTrack.WRITE_BLOCKING)
                    if (n <= 0) break
                    off += n
                }
                written += samples.size
            }
            if (gen != cancelGeneration) return false
            // Дожидаемся, пока проиграется всё, что записано.
            val deadline = System.currentTimeMillis() + written * 1000L / rate + 1500L
            while (gen == cancelGeneration &&
                at.playbackHeadPosition < written &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(40)
            }
            Thread.sleep(150)
            return gen == cancelGeneration
        } finally {
            track = null
            try {
                at.stop()
            } catch (_: IllegalStateException) {
            }
            at.release()
        }
    }

    private fun splitSentences(text: String): List<String> =
        text.split(Regex("""(?<=[.!?…])\s+|\n+"""))
            .map { it.trim() }
            .filter { it.any(Char::isLetterOrDigit) }
            .ifEmpty { listOf(text) }

    companion object {
        private const val TAG = "NeuralVoice"

        // Меньше 1.0 — медленнее. Для пожилого слушателя чуть замедляем.
        private const val SPEED = 0.85f

        private fun marker(context: Context) = File(context.filesDir, "tts_unfinished")

        private fun buildTag(context: Context): String = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        } catch (_: Exception) {
            "0"
        }

        private fun stage(context: Context, name: String) {
            runCatching { marker(context).writeText(buildTag(context) + "|" + name) }
        }

        /** Почему система завершила процесс в прошлый раз (Android 11+). */
        private fun exitInfo(context: Context): String = try {
            if (android.os.Build.VERSION.SDK_INT < 30) {
                "Причина завершения процесса недоступна на этой версии Android."
            } else {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                am.getHistoricalProcessExitReasons(context.packageName, 0, 3).joinToString("\n") {
                    "Завершение: код причины ${it.reason}, статус ${it.status}, ${it.description ?: "без описания"}"
                }
            }
        } catch (e: Throwable) {
            "Причина завершения неизвестна: ${e.javaClass.simpleName}"
        }

        /** Вызывается после первой успешно проигранной фразы: голос признан рабочим. */
        @Volatile private var confirmed = false

        fun confirm(context: Context) {
            if (confirmed) return
            confirmed = true
            marker(context).delete()
        }

        fun create(context: Context): NeuralVoice? = try {
            val m = marker(context)
            val build = buildTag(context)
            val prev = if (m.exists()) m.readText().trim() else ""
            if (prev.isNotEmpty() && prev.substringBefore('|') == build) {
                // В этой версии голос уже падал: не повторяем.
                CrashLog.note(
                    context,
                    "Нейросетевой голос отключён: прошлый запуск оборвался на этапе «${prev.substringAfter('|')}».\n" +
                        exitInfo(context),
                )
                null
            } else {
            if (prev.isNotEmpty()) CrashLog.note(context, "Прошлая версия оборвалась на этапе «${prev.substringAfter('|')}». Пробую снова.\n" + exitInfo(context))
            stage(context, "копирование модели")
            val dir = prepare(context)
            stage(context, "создание синтезатора")
            val config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = File(dir, "model.onnx").absolutePath,
                        tokens = File(dir, "tokens.txt").absolutePath,
                        dataDir = File(dir, "espeak-ng-data").absolutePath,
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu",
                ),
                maxNumSentences = 1,
            )
            val voice = NeuralVoice(OfflineTts(assetManager = null, config = config), context.applicationContext)
            stage(context, "первая фраза")
            voice
            }
        } catch (e: Throwable) {
            Log.w(TAG, "neural voice unavailable, using system TTS", e)
            CrashLog.note(context, "Нейросетевой голос не запустился:\n${Log.getStackTraceString(e)}")
            marker(context).delete()
            null
        }

        /** Копирует модель из assets во внутреннюю папку (один раз на версию модели). */
        private fun prepare(context: Context): File {
            val assets = context.assets
            val version = assets.open("tts/version.txt").bufferedReader().use { it.readText().trim() }
            val dir = File(context.filesDir, "tts")
            val marker = File(dir, "installed.txt")
            if (marker.exists() && marker.readText() == version) return dir

            dir.deleteRecursively()
            dir.mkdirs()
            copyAssets(context, "tts", dir)
            marker.writeText(version)
            return dir
        }

        private fun copyAssets(context: Context, path: String, target: File) {
            val children = context.assets.list(path).orEmpty()
            if (children.isEmpty()) {
                target.parentFile?.mkdirs()
                context.assets.open(path).use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                }
            } else {
                target.mkdirs()
                for (name in children) copyAssets(context, "$path/$name", File(target, name))
            }
        }
    }
}
