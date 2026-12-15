package com.zardov.grandfather.assist

import android.service.voice.VoiceInteractionService

/**
 * Делает приложение «цифровым ассистентом» системы. Если выбрать его в
 * Настройки → Приложения → Приложения по умолчанию → Цифровой помощник,
 * долгое нажатие боковой кнопки (питание) запускает [AssistSession].
 * Сама служба ничего не делает: вся работа в сессии.
 */
class AssistService : VoiceInteractionService()
