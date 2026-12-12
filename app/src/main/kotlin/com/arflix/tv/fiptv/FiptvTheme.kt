package com.arflix.tv.fiptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * fIPTV: Themes und Symbolstile, frei kombinierbar, je Profil (über die Cloud auf allen Geräten).
 *
 * „Neon“ ist der bisherige Look: Mit Neon bleiben alle Seiten genau wie vorher (die Helfer
 * [accentOr], [panelOr], [bgOr] geben dann die ursprüngliche Farbe zurück). Die anderen Themes
 * färben Hintergrund, Flächen, Akzente und den Galaxie-Hintergrund um. Der Player bleibt neutral.
 */
data class FiptvPalette(
    val id: String,
    val label: String,
    val bg: Color,
    val panel: Color,
    val panelHi: Color,
    val accent: Color,
    val accent2: Color,
    /** Index in FiptvSpace.palettes (Galaxie-Farben); null = Farbstimmung des Nutzers */
    val galaxy: Int?,
)

enum class FiptvIconStyle(val id: String, val label: String) {
    LINES("lines", "Linien"),
    FILLED("filled", "Gefüllt"),
    ROUND("round", "Rund"),
    COLORFUL("colorful", "Bunt");

    companion object {
        fun byId(id: String?): FiptvIconStyle? = entries.firstOrNull { it.id == id }
    }
}

object FiptvTheme {
    const val PREF_THEME = "fiptv_theme"
    const val PREF_ICONS = "fiptv_icon_style"

    val NEON = FiptvPalette("neon", "Neon", Color(0xFF08090A), Color(0xFF14161C), Color(0xFF1B1F2A), Color(0xFF5CE1E6), Color(0xFF8B5CF6), null)
    val ABENDROT = FiptvPalette("abendrot", "Abendrot", Color(0xFF150A1E), Color(0xFF24132F), Color(0xFF321B40), Color(0xFFEC4899), Color(0xFF8B5CF6), 4)
    val OLED = FiptvPalette("oled", "OLED-Schwarz", Color(0xFF000000), Color(0xFF0E0E0E), Color(0xFF1C1C1C), Color(0xFFF2F2F2), Color(0xFF9CA3AF), 5)
    val KLASSISCH = FiptvPalette("klassisch", "Klassisch", Color(0xFF111111), Color(0xFF1B1B1B), Color(0xFF282828), Color(0xFFE50914), Color(0xFFB20710), 6)
    val OZEAN = FiptvPalette("ozean", "Ozean", Color(0xFF061120), Color(0xFF0C1B2D), Color(0xFF13273D), Color(0xFF38BDF8), Color(0xFF2563EB), 7)
    val ALL = listOf(NEON, ABENDROT, OLED, KLASSISCH, OZEAN)

    fun byId(id: String?): FiptvPalette = ALL.firstOrNull { it.id == id } ?: NEON

    var current by mutableStateOf(NEON)
    var iconStyle by mutableStateOf(FiptvIconStyle.LINES)

    /** Picker-Dialog: "theme", "icons" oder null */
    var pickerOpen by mutableStateOf<String?>(null)

    /** Schreibt die Wahl ins aktive Profil (wird vom Host gesetzt) */
    var save: ((theme: String?, icons: String?) -> Unit)? = null

    val isDefault: Boolean get() = current.id == NEON.id

    fun accentOr(original: Color): Color = if (isDefault) original else current.accent
    fun accent2Or(original: Color): Color = if (isDefault) original else current.accent2
    fun panelOr(original: Color): Color = if (isDefault) original else current.panel
    fun panelHiOr(original: Color): Color = if (isDefault) original else current.panelHi
    fun bgOr(original: Color): Color = if (isDefault) original else current.bg

    fun themeLabel(): String = current.label
    fun iconLabel(): String = iconStyle.label
}
