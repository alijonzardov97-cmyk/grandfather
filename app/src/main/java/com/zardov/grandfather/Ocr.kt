package com.zardov.grandfather

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * Офлайн-распознавание текста (Tesseract, русский + английский).
 * Языковые данные лежат в assets/tessdata и копируются во внутреннюю папку при первом запуске.
 */
object Ocr {
    private var api: TessBaseAPI? = null

    @Synchronized
    fun recognize(context: Context, bitmap: Bitmap): String {
        val tess = api ?: create(context).also { api = it }
        tess.setImage(bitmap)
        val raw = tess.getUTF8Text().orEmpty()
        tess.clear()
        return clean(raw)
    }

    private fun create(context: Context): TessBaseAPI {
        val root = File(context.filesDir, "tesseract")
        val tessdata = File(root, "tessdata").apply { mkdirs() }
        for (lang in listOf("rus", "eng")) {
            val f = File(tessdata, "$lang.traineddata")
            if (!f.exists() || f.length() == 0L) {
                context.assets.open("tessdata/$lang.traineddata").use { input ->
                    f.outputStream().use { out -> input.copyTo(out) }
                }
            }
        }
        val tess = TessBaseAPI()
        check(tess.init(root.absolutePath, "rus+eng")) { "Tesseract init failed" }
        return tess
    }

    /** Склеивает строки в связный текст, убирает мусорные символы. */
    fun clean(raw: String): String =
        raw.replace(Regex("""\n{2,}"""), ". ")
            .replace('\n', ' ')
            .replace(Regex("""[^\p{L}\p{N}\s.,:;!?()%/+\-–—«»"'№]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
