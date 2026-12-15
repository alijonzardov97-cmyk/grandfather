package com.zardov.grandfather

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Единая точка для события «кнопка нажата».
 * Сейчас его даёт экранная кнопка. Позже сюда же будет вызывать press()
 * BLE-служба, которая принимает нажатия от физического брелка.
 */
object ButtonEvents {
    enum class Kind { SHORT, LONG }

    private val _events = MutableSharedFlow<Kind>(extraBufferCapacity = 4)
    val events: SharedFlow<Kind> = _events.asSharedFlow()

    fun press(kind: Kind = Kind.SHORT) {
        _events.tryEmit(kind)
    }
}
