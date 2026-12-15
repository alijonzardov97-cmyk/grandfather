package com.zardov.grandfather

/** Общая нормализация распознанной фразы. */
object Text {
    private val keep = Regex("""[^\p{L}\p{N}\s:.,+\-*/×]""")
    private val spaces = Regex("""\s+""")

    fun normalize(raw: String?): String =
        raw.orEmpty()
            .lowercase()
            .replace('ё', 'е')
            .replace(keep, " ")
            .replace(spaces, " ")
            .trim()

    fun tokens(text: String): List<String> =
        text.split(' ')
            .map { it.trim('.', ',', ':', '!', '?', ';') }
            .filter { it.isNotEmpty() }
}
