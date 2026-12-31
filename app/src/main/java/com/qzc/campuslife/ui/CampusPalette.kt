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
    NewYear("new_year", "新年红", Color(0xFFAD2E39), Color(0xFFFFB3B0)),
    Blue("blue", "雾蓝", Color(0xFF345A83), Color(0xFFACCDEB)),
    Jade("jade", "青瓷", Color(0xFF28594D), Color(0xFFA8D8C7)),
    Amber("amber", "琥珀", Color(0xFF754821), Color(0xFFFFC493)),
    Violet("violet", "暮紫", Color(0xFF62467F), Color(0xFFDCC3FF)),
    PineBamboo("pine_bamboo", "松竹青", Color(0xFF274D35), Color(0xFFB8D8A7)),
    StarNewYear("star_new_year", "星河迎新", Color(0xFF263D68), Color(0xFFF2D293)),
    SakuraMist("sakura_mist", "樱雾粉", Color(0xFF914660), Color(0xFFF0B6CE)),
    SeaSalt("sea_salt", "海盐青", Color(0xFF176B79), Color(0xFF9EDCE4)),
    MorningApricot("morning_apricot", "晨曦橙", Color(0xFF984522), Color(0xFFFFBA97)),
    InkStone("ink_stone", "墨岩灰", Color(0xFF45484E), Color(0xFFD3D5DB));

    fun applyTo(base: ColorScheme, darkMode: Boolean): ColorScheme {
        if (this == Blue) return base
        if (this == NewYear) return newYearScheme(base, darkMode)
        if (this == PineBamboo) return pineBambooScheme(base, darkMode)
        if (this == StarNewYear) return starNewYearScheme(base, darkMode)
        val mood = when (this) {
            SakuraMist -> MoodColors(0xFFFBF3F5, 0xFFFFFBFC, 0xFF32242C, 0xFF70545F,
                0xFF20191F, 0xFF2C222B, 0xFFF6E7EF, 0xFFD5BEC9, 0xFF875A71, 0xFFE7C1D5)
            SeaSalt -> MoodColors(0xFFEDF5F5, 0xFFF9FDFD, 0xFF172E35, 0xFF49666D,
                0xFF122126, 0xFF1B2D32, 0xFFE2F1F3, 0xFFAAC8CD, 0xFF416779, 0xFFB2D6E7)
            MorningApricot -> MoodColors(0xFFFDF4E9, 0xFFFFFBF6, 0xFF33251E, 0xFF765849,
                0xFF241A16, 0xFF33251E, 0xFFF9E7DB, 0xFFDBC2B1, 0xFF815C37, 0xFFFFD0A2)
            InkStone -> MoodColors(0xFFF1F2F3, 0xFFFCFCFD, 0xFF23262B, 0xFF555960,
                0xFF18191C, 0xFF23252A, 0xFFEFEFF1, 0xFFC2C5CC, 0xFF58616C, 0xFFC6D1DC)
            else -> null
        }
        if (mood != null) return moodScheme(base, darkMode, if (darkMode) dark else light, mood)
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

/** Full tonal surfaces, not just recolored buttons. Each mood keeps the same layout and glass behavior. */
private data class MoodColors(
    val lightBackground: Long, val lightSurface: Long, val lightInk: Long, val lightMuted: Long,
    val darkBackground: Long, val darkSurface: Long, val darkInk: Long, val darkMuted: Long,
    val lightSecondary: Long, val darkSecondary: Long
)

private fun moodScheme(base: ColorScheme, dark: Boolean, accent: Color, mood: MoodColors): ColorScheme {
    val bg = Color(if (dark) mood.darkBackground else mood.lightBackground)
    val surface = Color(if (dark) mood.darkSurface else mood.lightSurface)
    val ink = Color(if (dark) mood.darkInk else mood.lightInk)
    val muted = Color(if (dark) mood.darkMuted else mood.lightMuted)
    val secondary = Color(if (dark) mood.darkSecondary else mood.lightSecondary)
    val onAccent = if (dark) Color(mood.darkBackground) else Color.White
    fun tone(color: Color, amount: Float) = lerp(bg, color, amount)
    return base.copy(
        primary = accent, onPrimary = onAccent,
        primaryContainer = tone(accent, if (dark) .24f else .12f), onPrimaryContainer = ink,
        secondary = secondary, onSecondary = onAccent,
        secondaryContainer = tone(secondary, if (dark) .20f else .10f), onSecondaryContainer = ink,
        tertiary = secondary, onTertiary = onAccent,
        tertiaryContainer = tone(secondary, if (dark) .16f else .09f), onTertiaryContainer = ink,
        background = bg, onBackground = ink,
        surface = surface, onSurface = ink,
        surfaceVariant = tone(accent, if (dark) .11f else .07f), onSurfaceVariant = muted,
        surfaceContainerLowest = if (dark) bg else surface,
        surfaceContainerLow = lerp(bg, surface, .65f),
        surfaceContainer = tone(accent, if (dark) .09f else .05f),
        surfaceContainerHigh = tone(accent, if (dark) .14f else .09f),
        surfaceContainerHighest = tone(accent, if (dark) .18f else .12f),
        outline = muted, outlineVariant = tone(muted, .28f), surfaceTint = accent
    )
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

/** Pine-ink green, unbleached paper and muted bamboo-gold; distinct from cool glazed Jade. */
private fun pineBambooScheme(base: ColorScheme, dark: Boolean): ColorScheme {
    val accent = if (dark) Color(0xFFB8D8A7) else Color(0xFF274D35)
    val onAccent = if (dark) Color(0xFF20391D) else Color.White
    return base.copy(
        primary = accent, onPrimary = onAccent,
        primaryContainer = if (dark) Color(0xFF374E30) else Color(0xFFDDEAD1),
        onPrimaryContainer = if (dark) Color(0xFFD9EDC7) else Color(0xFF24442D),
        secondary = if (dark) Color(0xFFC1CBA7) else Color(0xFF526745),
        onSecondary = if (dark) Color(0xFF30391F) else Color.White,
        secondaryContainer = if (dark) Color(0xFF3C472D) else Color(0xFFE4E8D5),
        onSecondaryContainer = if (dark) Color(0xFFE3EBCB) else Color(0xFF3A4D2F),
        tertiary = if (dark) Color(0xFFE5CE93) else Color(0xFF796021),
        onTertiary = if (dark) Color(0xFF40300A) else Color.White,
        tertiaryContainer = if (dark) Color(0xFF4A3D1C) else Color(0xFFF4E9C7),
        onTertiaryContainer = if (dark) Color(0xFFF7E5B5) else Color(0xFF584611),
        background = if (dark) Color(0xFF161E19) else Color(0xFFF5F1E5),
        onBackground = if (dark) Color(0xFFE7EDDC) else Color(0xFF252E22),
        surface = if (dark) Color(0xFF222B23) else Color(0xFFFFFCF2),
        onSurface = if (dark) Color(0xFFE7EDDC) else Color(0xFF252E22),
        surfaceVariant = if (dark) Color(0xFF303C2E) else Color(0xFFE6E7D7),
        onSurfaceVariant = if (dark) Color(0xFFC3CEB8) else Color(0xFF535E4C),
        surfaceContainerLowest = if (dark) Color(0xFF111912) else Color(0xFFFFFDF7),
        surfaceContainerLow = if (dark) Color(0xFF1D261E) else Color(0xFFF4F1E6),
        surfaceContainer = if (dark) Color(0xFF283328) else Color(0xFFEFEEE2),
        surfaceContainerHigh = if (dark) Color(0xFF303D2E) else Color(0xFFE9E9DB),
        surfaceContainerHighest = if (dark) Color(0xFF394735) else Color(0xFFE0E4D2),
        outline = if (dark) Color(0xFF9BA88F) else Color(0xFF7D8972),
        outlineVariant = if (dark) Color(0xFF46583F) else Color(0xFFD1D6C1),
        surfaceTint = accent
    )
}

/** Midnight navy and champagne gold, with a cool paper light mode and a true midnight dark mode. */
private fun starNewYearScheme(base: ColorScheme, dark: Boolean): ColorScheme {
    val accent = if (dark) Color(0xFFF2D293) else Color(0xFF263D68)
    return base.copy(
        primary = accent, onPrimary = if (dark) Color(0xFF3E2B0A) else Color.White,
        primaryContainer = if (dark) Color(0xFF49391D) else Color(0xFFDCE5F8),
        onPrimaryContainer = if (dark) Color(0xFFFFE4A9) else Color(0xFF23375C),
        secondary = if (dark) Color(0xFFB9C9ED) else Color(0xFF48628F),
        onSecondary = if (dark) Color(0xFF263A60) else Color.White,
        secondaryContainer = if (dark) Color(0xFF2B3F64) else Color(0xFFE1E8F5),
        onSecondaryContainer = if (dark) Color(0xFFDDE7FF) else Color(0xFF344C76),
        tertiary = if (dark) Color(0xFFFFD89A) else Color(0xFF805B19),
        onTertiary = if (dark) Color(0xFF482F0C) else Color.White,
        tertiaryContainer = if (dark) Color(0xFF594322) else Color(0xFFF9E9C5),
        onTertiaryContainer = if (dark) Color(0xFFFFE4B4) else Color(0xFF634614),
        background = if (dark) Color(0xFF111A2E) else Color(0xFFF0F2F8),
        onBackground = if (dark) Color(0xFFF0F2FA) else Color(0xFF1C2940),
        surface = if (dark) Color(0xFF1C2841) else Color(0xFFFAFBFF),
        onSurface = if (dark) Color(0xFFF0F2FA) else Color(0xFF1C2940),
        surfaceVariant = if (dark) Color(0xFF303E59) else Color(0xFFE3E8F2),
        onSurfaceVariant = if (dark) Color(0xFFC4CEE2) else Color(0xFF505E79),
        surfaceContainerLowest = if (dark) Color(0xFF0E1627) else Color(0xFFFFFFFF),
        surfaceContainerLow = if (dark) Color(0xFF19243B) else Color(0xFFF2F5FB),
        surfaceContainer = if (dark) Color(0xFF24314C) else Color(0xFFE9EEF8),
        surfaceContainerHigh = if (dark) Color(0xFF2D3B57) else Color(0xFFE2E8F4),
        surfaceContainerHighest = if (dark) Color(0xFF374665) else Color(0xFFD9E2F3),
        outline = if (dark) Color(0xFF9DAAC4) else Color(0xFF75829A),
        outlineVariant = if (dark) Color(0xFF43516C) else Color(0xFFC9D2E2),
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
                        Column(Modifier.weight(1f)) {
                            Text(palette.title)
                            val note = when (palette) {
                                CampusPalette.NewYear -> "新春 · 朱砂与米白"
                                CampusPalette.SakuraMist -> "柔和 · 玫瑰粉与雾白"
                                CampusPalette.SeaSalt -> "清爽 · 海盐青与冷白"
                                CampusPalette.MorningApricot -> "温暖 · 杏橙与奶油白"
                                CampusPalette.InkStone -> "极简 · 石墨灰与柔白"
                                else -> null
                            }
                            if (note != null) Text(note, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        RadioButton(selected = current == palette, onClick = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("完成") } }
    )
}
