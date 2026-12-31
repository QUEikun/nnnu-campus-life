package com.qzc.campuslife.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.IcsStore

private const val PALETTE_KEY = "campus_theme"

internal enum class CampusPalette(val id: String, val title: String, val light: Color, val dark: Color) {
    Blue("blue", "雾蓝", Color(0xFF345A83), Color(0xFFACCDEB)),
    Jade("jade", "青瓷", Color(0xFF28594D), Color(0xFFA8D8C7)),
    Amber("amber", "琥珀", Color(0xFF754821), Color(0xFFFFC493)),
    Violet("violet", "暮紫", Color(0xFF62467F), Color(0xFFDCC3FF)),
    NewYear("new_year", "新年红", Color(0xFFAD2E39), Color(0xFFFFB3B0));

    fun applyTo(base: ColorScheme, darkMode: Boolean): ColorScheme {
        if (this == Blue) return base
        if (this == NewYear) return newYearScheme(base, darkMode)
        val accent = if (darkMode) dark else light
        val container = lerp(base.background, accent, if (darkMode) .23f else .14f)
        return base.copy(
            primary = accent,
            onPrimary = if (darkMode) Color(0xFF17191E) else Color.White,
            primaryContainer = container,
            onPrimaryContainer = if (darkMode) accent else light,
            secondary = accent,
            onSecondary = if (darkMode) Color(0xFF17191E) else Color.White
        )
    }
}

/** Cinnabar red, rice-paper white and restrained antique gold. Dark mode keeps warm charcoal. */
private fun newYearScheme(base: ColorScheme, dark: Boolean): ColorScheme {
    val accent = if (dark) Color(0xFFFFB3B0) else Color(0xFFAD2E39)
    val onAccent = if (dark) Color(0xFF571B24) else Color.White
    return base.copy(
        primary = accent, onPrimary = onAccent,
        primaryContainer = if (dark) Color(0xFF602631) else Color(0xFFFBE0DF),
        onPrimaryContainer = if (dark) Color(0xFFFFDAD7) else Color(0xFF822530),
        secondary = if (dark) Color(0xFFF0B7A8) else Color(0xFF965246),
        onSecondary = if (dark) Color(0xFF512A24) else Color.White,
        secondaryContainer = if (dark) Color(0xFF5B342E) else Color(0xFFFCE6DF),
        onSecondaryContainer = if (dark) Color(0xFFFFDAD0) else Color(0xFF703C34),
        tertiary = if (dark) Color(0xFFFFD794) else Color(0xFF886218),
        onTertiary = if (dark) Color(0xFF452D05) else Color.White,
        tertiaryContainer = if (dark) Color(0xFF503C15) else Color(0xFFFFEDC7),
        onTertiaryContainer = if (dark) Color(0xFFFFE5B5) else Color(0xFF62460B),
        background = if (dark) Color(0xFF1E1719) else Color(0xFFFAF4EC),
        onBackground = if (dark) Color(0xFFF8E9E4) else Color(0xFF30221F),
        surface = if (dark) Color(0xFF2C2224) else Color(0xFFFFFCF7),
        onSurface = if (dark) Color(0xFFF8E9E4) else Color(0xFF30221F),
        surfaceVariant = if (dark) Color(0xFF402D31) else Color(0xFFF1E3DB),
        onSurfaceVariant = if (dark) Color(0xFFD9C4BF) else Color(0xFF6B514B),
        surfaceContainerLowest = if (dark) Color(0xFF181214) else Color(0xFFFFFDF9),
        surfaceContainerLow = if (dark) Color(0xFF261D1F) else Color(0xFFF9F0E9),
        surfaceContainer = if (dark) Color(0xFF302326) else Color(0xFFF6E9E2),
        surfaceContainerHigh = if (dark) Color(0xFF3A2B2D) else Color(0xFFF0E0D9),
        surfaceContainerHighest = if (dark) Color(0xFF433133) else Color(0xFFECD8D4),
        outline = if (dark) Color(0xFFB69A94) else Color(0xFF92756D),
        outlineVariant = if (dark) Color(0xFF5A4143) else Color(0xFFDCC8BE),
        surfaceTint = accent
    )
}
internal val LocalCampusPalette = staticCompositionLocalOf { CampusPalette.Blue }

@Composable
internal fun rememberCampusPalette(): CampusPalette {
    val context = LocalContext.current
    val prefs = remember(context) { IcsStore.prefs(context) }
    fun current() = CampusPalette.entries.firstOrNull { it.id == prefs.getString(PALETTE_KEY, null) } ?: CampusPalette.Blue
    var palette by remember(prefs) { mutableStateOf(current()) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PALETTE_KEY) palette = current()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        palette = current()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return palette
}

@Composable
internal fun CampusThemePicker(onClose: () -> Unit) {
    val context = LocalContext.current
    val current = LocalCampusPalette.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("主题") },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                CampusPalette.entries.forEach { palette ->
                    val select = {
                        IcsStore.prefs(context).edit().putString(PALETTE_KEY, palette.id).apply()
                        context.feedback(Touch.Select)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = current == palette, role = Role.RadioButton, onClick = select),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(22.dp).background(palette.light, CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Text(palette.title, Modifier.weight(1f))
                        RadioButton(selected = current == palette, onClick = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("完成") } }
    )
}
