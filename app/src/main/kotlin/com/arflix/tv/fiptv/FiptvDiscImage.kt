package com.arflix.tv.fiptv

import com.arflix.tv.data.model.StreamSource

/**
 * fIPTV: Disc-Abbilder und Archive (ISO, RAR, ZIP, 7z) kann der Player nicht abspielen.
 * Sie sind oft die größten Dateien und landeten deshalb ganz oben bzw. wurden automatisch gestartet.
 */
object FiptvDiscImage {
    private val EXT = Regex("""\.(iso|img|rar|zip|7z)(?:$|[?#\s])""", RegexOption.IGNORE_CASE)
    private val WORD = Regex("""\b(iso|rar|zip)\b""", RegexOption.IGNORE_CASE)

    fun isUnplayable(stream: StreamSource): Boolean {
        val file = stream.behaviorHints?.filename.orEmpty()
        if (file.isNotBlank()) return EXT.containsMatchIn(file)
        val url = stream.url.orEmpty()
        if (EXT.containsMatchIn(url)) return true
        // Ohne Dateinamen: Titel endet auf „… iso“ (z. B. „… COMPLETE UHD BLURAY-Gruppe iso“)
        val title = listOfNotNull(stream.source, stream.addonTitle, stream.description).joinToString(" ")
        return title.lines().any { line -> WORD.find(line.trim().takeLast(6)) != null }
    }
}
