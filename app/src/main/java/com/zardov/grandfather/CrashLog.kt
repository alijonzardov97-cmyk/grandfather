package com.zardov.grandfather

import android.content.Context
import android.util.Log
import java.io.File

/** Записывает причину падения в файл, чтобы показать её при следующем открытии приложения. */
object CrashLog {
    private fun file(context: Context) = File(context.applicationContext.filesDir, "crash.txt")

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    fun note(context: Context, text: String) {
        runCatching { file(context).appendText(text.take(3000) + "\n\n") }
    }

    /** Возвращает сохранённый текст и удаляет файл. */
    fun take(context: Context): String {
        val f = file(context)
        if (!f.exists()) return ""
        val t = runCatching { f.readText() }.getOrDefault("")
        f.delete()
        return t.take(4000)
    }

    private class Handler(
        private val app: Context,
        private val previous: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching { note(app, "Падение в потоке ${t.name}:\n${Log.getStackTraceString(e)}") }
            previous?.uncaughtException(t, e)
        }
    }
}
