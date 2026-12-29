package com.qzc.campuslife.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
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
    Violet("violet", "暮紫", Color(0xFF62467F), Color(0xFFDCC3FF));

    fun applyTo(base: ColorScheme, darkMode: Boolean): ColorScheme {
        if (this == Blue) return base
        val accent = if (darkMode) dark else light
        val container = lerp(base.background, accent, if (darkMode) .23f else .14f)
        return base.copy(
            primary = accent,
            onPrimary = if (darkMode) Color(0xFF17191E) else Color.White,
            primaryContainer = container,
            onPrimaryContainer = if (darkMode) accent else light,
            secondary = accent,
            onSecondary = if (darkMode) Color(0xFF17191E) else Color.White,
            surfaceVariant = lerp(base.surface, accent, .10f),
            surfaceContainer = lerp(base.surface, accent, .08f),
            surfaceContainerHigh = lerp(base.surface, accent, .12f),
            surfaceContainerHighest = lerp(base.surface, accent, .16f)
        )
    }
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
            Column(Modifier.selectableGroup()) {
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
