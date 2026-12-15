package com.zardov.grandfather.assist

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import com.zardov.grandfather.MainActivity

/** Вызывается системой по долгому нажатию боковой кнопки: открывает приложение и начинает слушать. */
class AssistSession(context: Context) : VoiceInteractionSession(context) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_FROM_ASSIST, true),
        )
        hide()
    }

    /**
     * Система передаёт текст экрана, который был открыт в момент нажатия
     * (если включено «Использовать текст с экрана»). Нужен для команды «что на экране».
     */
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onHandleAssist(data: Bundle?, structure: AssistStructure?, content: AssistContent?) {
        super.onHandleAssist(data, structure, content)
        ScreenText.store(structure)
    }
}
