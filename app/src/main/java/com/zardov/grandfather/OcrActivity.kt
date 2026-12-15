package com.zardov.grandfather

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.concurrent.Executors

/**
 * Камера для слабовидящих: сама наводит, считает «три, два, один», снимает и озвучивает результат.
 * Режимы: [MODE_TEXT] — прочитать текст, [MODE_COLOR] — назвать цвет в центре кадра.
 * Нажатие в любом месте экрана — повторить попытку.
 */
class OcrActivity : ComponentActivity() {

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var imageCapture: ImageCapture? = null
    private var status by mutableStateOf("Наведите камеру")
    private var busy = false
    private lateinit var mode: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_TEXT

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Speaker.get(this).speak("Нет разрешения на камеру. Откройте настройки приложения и разрешите камеру.") {
                main.post { finish() }
            }
            return
        }

        setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { if (!busy) startCountdown() },
            ) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx).also { startCamera(it) } },
                    modifier = Modifier.fillMaxSize(),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xCC000000))
                        .padding(16.dp),
                ) {
                    Text(
                        text = status,
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    private fun startCamera(view: PreviewView) {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()
            imageCapture = capture
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            startCountdown()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun startCountdown() {
        if (busy) return
        busy = true
        val prompt = if (mode == MODE_COLOR) {
            "Наведите камеру на предмет. Снимаю через три, два, один"
        } else {
            "Наведите камеру на текст. Снимаю через три, два, один"
        }
        status = "Наведите камеру…"
        Speaker.get(this).speak(prompt) { main.postDelayed({ capture() }, 700) }
    }

    private fun capture() {
        val ic = imageCapture ?: return fail("Камера не готова")
        status = "Снимаю…"
        val file = File.createTempFile("shot", ".jpg", cacheDir)
        ic.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            worker,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    process(file)
                }

                override fun onError(exception: ImageCaptureException) {
                    main.post { fail("Не получилось сделать снимок") }
                }
            },
        )
    }

    private fun process(file: File) {
        try {
            val bitmap = loadUpright(file, maxSide = 2200)
            if (mode == MODE_COLOR) {
                val avg = averageCenter(bitmap)
                val name = ColorNamer.name((avg shr 16) and 0xFF, (avg shr 8) and 0xFF, avg and 0xFF)
                main.post { finishWith("Это $name") }
            } else {
                main.post {
                    status = "Распознаю, подождите…"
                    Speaker.get(this).speak("Распознаю, подождите")
                }
                val text = Ocr.recognize(this, bitmap)
                main.post {
                    if (text.isBlank()) {
                        retryOrFinish("Текст не найден. Нажмите на экран и попробуйте ещё раз, ближе и при хорошем свете.")
                    } else {
                        finishWith(text.take(MAX_SPEECH_CHARS))
                    }
                }
            }
        } catch (e: Throwable) {
            main.post { fail("Не получилось распознать") }
        } finally {
            file.delete()
        }
    }

    /** Средний цвет квадрата 60×60 в центре кадра. */
    private fun averageCenter(bmp: Bitmap): Int {
        val half = 30
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        val cx = bmp.width / 2
        val cy = bmp.height / 2
        for (x in (cx - half).coerceAtLeast(0) until (cx + half).coerceAtMost(bmp.width)) {
            for (y in (cy - half).coerceAtLeast(0) until (cy + half).coerceAtMost(bmp.height)) {
                val p = bmp.getPixel(x, y)
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
            }
        }
        if (n == 0) return 0
        return ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    private fun loadUpright(file: File, maxSide: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
        val degrees = when (
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
            )
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return raw
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees) }, true)
    }

    /** Озвучивает результат кусками (у синтезатора есть предел длины) и закрывает экран. */
    private fun finishWith(text: String) {
        status = if (mode == MODE_COLOR) text else "Читаю…"
        val chunks = text.chunked(CHUNK).toMutableList()
        fun next() {
            if (chunks.isEmpty()) {
                main.post { finish() }
                return
            }
            Speaker.get(this).speak(chunks.removeAt(0)) { next() }
        }
        next()
    }

    private fun retryOrFinish(message: String) {
        status = message
        busy = false
        Speaker.get(this).speak(message)
    }

    private fun fail(message: String) {
        status = message
        busy = false
        Speaker.get(this).speak(message) { main.post { finish() } }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_TEXT = "text"
        const val MODE_COLOR = "color"
        private const val CHUNK = 1500
        private const val MAX_SPEECH_CHARS = 6000
    }
}
