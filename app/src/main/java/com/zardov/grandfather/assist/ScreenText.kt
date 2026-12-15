package com.zardov.grandfather.assist

import android.app.assist.AssistStructure
import android.view.View

/** Текст последнего экрана, который система передала помощнику при вызове боковой кнопкой. */
object ScreenText {
    @Volatile private var text: String = ""
    @Volatile private var time: Long = 0L

    fun store(structure: AssistStructure?) {
        if (structure == null) return
        val sb = StringBuilder()
        fun walk(n: AssistStructure.ViewNode) {
            if (n.visibility != View.VISIBLE) return
            val t = n.text?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) sb.append(t).append(". ")
            for (i in 0 until n.childCount) walk(n.getChildAt(i))
        }
        for (i in 0 until structure.windowNodeCount) {
            walk(structure.getWindowNodeAt(i).rootViewNode)
        }
        text = sb.toString().trim().take(MAX)
        time = System.currentTimeMillis()
    }

    /** Текст экрана, если он свежий (не старше 5 минут), иначе пустая строка. */
    fun fresh(): String =
        if (System.currentTimeMillis() - time < 5 * 60 * 1000L) text else ""

    private const val MAX = 2500
}
