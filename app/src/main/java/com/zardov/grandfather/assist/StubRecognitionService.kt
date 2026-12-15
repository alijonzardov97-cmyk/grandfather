package com.zardov.grandfather.assist

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Заглушка: часть версий Android требует указать recognitionService в описании
 * голосовой службы. Реально распознавание делает системный движок (см. VoiceListener).
 * Намеренно без intent-filter, поэтому в списках движков распознавания не появляется.
 */
class StubRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback) {
        listener.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onCancel(listener: Callback) = Unit
    override fun onStopListening(listener: Callback) = Unit
}
