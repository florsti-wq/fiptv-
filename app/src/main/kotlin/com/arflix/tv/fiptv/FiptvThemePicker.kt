package com.arflix.tv.fiptv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/**
 * fIPTV: Auswahl von Theme bzw. Symbolstil mit kleiner Vorschau. Die App wechselt sofort;
 * gespeichert wird im aktiven Profil (und per Cloud auf allen Geräten).
 */
@Composable
fun FiptvThemePickerDialog() {
    val open = FiptvTheme.pickerOpen ?: return
    Dialog(onDismissRequest = { FiptvTheme.pickerOpen = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(860.dp).background(FiptvTheme.current.panel, RoundedCornerShape(18.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(when (open) { "theme" -> "Theme"; "banner" -> "Banner „Für dich“"; else -> "Symbolstil" }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                when (open) {
                    "theme" -> "Farben der App für dieses Profil. Wirkt sofort und auf allen Geräten."
                    "banner" -> "Was das Banner oben auf der Karten-Startseite zeigt. Mit ◀ ▶ blätterst du durch die Seiten. OK schaltet eine Art an oder aus."
                    else -> "Aussehen der Symbole in der App. Frei mit jedem Theme kombinierbar."
                },
                color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp,
            )
            val first = remember { FocusRequester() }
            LaunchedEffect(open) { runCatching { first.requestFocus() } }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (open == "banner") {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    items(FiptvBanner.Kind.entries.toList(), key = { it.id }) { kind ->
                        val on = FiptvBanner.isOn(kind)
                        Tile(on, if (kind.ordinal == 0) Modifier.focusRequester(first) else Modifier, onClick = {
                            FiptvBanner.toggle(context, kind)
                        }) {
                            Column(
                                Modifier.fillMaxSize().padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(kind.label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (on) "✓ An" else "Aus", color = if (on) Color.White else Color.White.copy(alpha = 0.45f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (open == "theme") {
                    items(FiptvTheme.ALL, key = { it.id }) { p ->
                        val selected = FiptvTheme.current.id == p.id
                        Tile(selected, if (selected) Modifier.focusRequester(first) else Modifier, onClick = {
                            FiptvTheme.current = p
                            FiptvTheme.save?.invoke(p.id, null)
                        }) { ThemePreview(p, p.label, selected) }
                    }
                } else {
                    items(FiptvIconStyle.entries.toList(), key = { it.id }) { style ->
                        val selected = FiptvTheme.iconStyle == style
                        Tile(selected, if (selected) Modifier.focusRequester(first) else Modifier, onClick = {
                            FiptvTheme.iconStyle = style
                            FiptvTheme.save?.invoke(null, style.id)
                        }) { IconPreview(style, selected) }
                    }
                }
            }
            Text("Zurück-Taste schließt das Fenster.", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Tile(selected: Boolean, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.width(150.dp).height(170.dp).fiptvTap(onClick),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(if (selected) 2.dp else 1.dp, Color.White.copy(alpha = if (selected) 0.9f else 0.2f)), shape = shape),
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = shape),
        ),
    ) { content() }
}

@Composable
private fun ThemePreview(p: FiptvPalette, label: String, selected: Boolean) {
    Column(Modifier.background(p.bg).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Mini-Leiste mit Akzent-Pille
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 26.dp, height = 8.dp).background(p.accent, RoundedCornerShape(4.dp)))
            repeat(3) { Box(Modifier.size(width = 16.dp, height = 6.dp).background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(3.dp))) }
        }
        // Karten
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { i ->
                Box(
                    Modifier.size(width = 36.dp, height = 50.dp).background(if (i == 0) p.panelHi else p.panel, RoundedCornerShape(5.dp))
                        .then(if (i == 0) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(5.dp)) else Modifier)
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(Brush.horizontalGradient(listOf(p.accent, p.accent2)), RoundedCornerShape(3.dp)))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (selected) Box(Modifier.size(8.dp).background(p.accent, CircleShape))
        }
    }
}

@Composable
private fun IconPreview(style: FiptvIconStyle, selected: Boolean) {
    Column(
        Modifier.background(FiptvTheme.current.bg).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val icons = FiptvIcons.preview(style)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            icons.take(3).forEach { (v, c) -> Icon(v, contentDescription = null, tint = if (style == FiptvIconStyle.COLORFUL) c else Color.White, modifier = Modifier.size(30.dp)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            icons.drop(3).take(3).forEach { (v, c) -> Icon(v, contentDescription = null, tint = if (style == FiptvIconStyle.COLORFUL) c else Color.White, modifier = Modifier.size(30.dp)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(style.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (selected) Box(Modifier.size(8.dp).background(FiptvTheme.current.accent, CircleShape))
        }
    }
}
