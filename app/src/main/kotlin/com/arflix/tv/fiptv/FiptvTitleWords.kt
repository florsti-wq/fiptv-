package com.arflix.tv.fiptv

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/**
 * fIPTV (wie mtivi): eigene Wörter aus Sender-, Film- und Serientiteln entfernen
 * (z. B. „DE:“, „[MULTI]“, „Netflix“). Groß-/Kleinschreibung egal.
 */
object FiptvTitleWords {
    private const val PREFS = "fiptv_title_words"
    private var app: Context? = null
    var words by mutableStateOf<List<String>>(emptyList())
        private set
    private var pattern: Regex? = null
    /** Dialog zum Bearbeiten öffnen */
    var editRequested by mutableStateOf(false)

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        set(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("words", "").orEmpty(), save = false)
    }

    fun text(): String = words.joinToString(", ")
    fun label(): String = if (words.isEmpty()) "Keine" else words.size.toString() + " " + if (words.size == 1) "Wort" else "Wörter"

    fun set(raw: String, save: Boolean = true) {
        words = raw.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        pattern = if (words.isEmpty()) null else Regex(words.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
        if (save) app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString("words", text())?.apply()
    }

    fun apply(title: String): String {
        val p = pattern ?: return title
        val out = title.replace(p, " ").replace(Regex("\\s{2,}"), " ").trim().trim('-', '|', ':', '•', '–').trim()
        return out.ifBlank { title }
    }
}

@Composable
fun FiptvTitleWordsDialog() {
    if (!FiptvTitleWords.editRequested) return
    var text by remember { mutableStateOf(FiptvTitleWords.text()) }
    Dialog(onDismissRequest = { FiptvTitleWords.editRequested = false }) {
        Column(
            Modifier.width(560.dp).background(com.arflix.tv.fiptv.FiptvTheme.panelOr(Color(0xFF15171E)), RoundedCornerShape(16.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.tv.material3.Text("Wörter aus Titeln entfernen", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            androidx.tv.material3.Text("Mit Komma trennen, z. B. „DE:, [MULTI], Netflix“. Gilt für Sender, Filme und Serien deines Anbieters.",
                color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            OutlinedTextField(
                value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 2,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.4f), cursorColor = Color.White),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                androidx.tv.material3.OutlinedButton(onClick = { FiptvTitleWords.editRequested = false },
                    modifier = Modifier.fiptvTap { FiptvTitleWords.editRequested = false }) { androidx.tv.material3.Text("Abbrechen") }
                androidx.tv.material3.Button(onClick = { FiptvTitleWords.set(text); FiptvTitleWords.editRequested = false },
                    modifier = Modifier.fiptvTap { FiptvTitleWords.set(text); FiptvTitleWords.editRequested = false }) { androidx.tv.material3.Text("Speichern") }
            }
        }
    }
}
