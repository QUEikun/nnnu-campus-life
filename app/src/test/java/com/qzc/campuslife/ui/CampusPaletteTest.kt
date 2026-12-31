package com.qzc.campuslife.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusPaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val values = listOf(a.luminance(), b.luminance()).sorted()
        return (values[1] + .05f) / (values[0] + .05f)
    }

    @Test fun fullSurfaceThemesHaveReadableTextInBothModes() {
        listOf(CampusPalette.NewYear, CampusPalette.PineBamboo, CampusPalette.StarNewYear,
            CampusPalette.SakuraMist, CampusPalette.SeaSalt, CampusPalette.MorningApricot, CampusPalette.InkStone).forEach { palette ->
            listOf(false, true).forEach { dark ->
                val colors = palette.applyTo(
                    if (dark) darkColorScheme() else lightColorScheme(), dark
                )
                val pairs = listOf(
                    colors.primary to colors.onPrimary,
                    colors.primaryContainer to colors.onPrimaryContainer,
                    colors.background to colors.onBackground,
                    colors.surface to colors.onSurface,
                    colors.surfaceVariant to colors.onSurfaceVariant,
                    colors.secondary to colors.onSecondary,
                    colors.secondaryContainer to colors.onSecondaryContainer,
                    colors.tertiaryContainer to colors.onTertiaryContainer,
                    colors.tertiary to colors.onTertiary
                )
                pairs.forEach { (a, b) ->
                    assertTrue("contrast < 4.5 for dark=$dark: $a / $b", contrast(a, b) >= 4.5f)
                }
            }
        }
    }

    @Test fun paletteIdsAreUniqueAndLegacyIdsRemainStable() {
        val ids = CampusPalette.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals("new_year", ids.first())
        assertTrue(ids.containsAll(listOf("sakura_mist", "sea_salt", "morning_apricot", "ink_stone")))
        assertTrue(ids.containsAll(listOf("blue", "jade", "amber", "violet", "new_year", "pine_bamboo", "star_new_year")))
    }
}
