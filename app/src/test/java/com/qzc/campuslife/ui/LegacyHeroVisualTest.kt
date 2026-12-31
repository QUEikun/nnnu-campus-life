package com.qzc.campuslife.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class LegacyHeroVisualTest {
    private fun contrast(a: Color, b: Color): Float {
        val values = listOf(a.luminance(), b.luminance()).sorted()
        return (values[1] + .05f) / (values[0] + .05f)
    }
    @Test fun allElevenThemesHaveReadableLegacyHeroInBothModes() {
        assertEquals(11, CampusPalette.entries.size)
        for (palette in CampusPalette.entries) for (dark in listOf(false, true)) {
            val hero = legacyHeroPalette(palette, dark)
            assertEquals(3, hero.gradient.size)
            hero.gradient.forEach { background ->
                assertTrue("${palette.id} dark=$dark primary contrast", contrast(background, hero.ink) >= 4.5f)
                assertTrue("${palette.id} dark=$dark secondary contrast", contrast(background, hero.secondaryInk) >= 4.5f)
            }
            assertTrue("${palette.id} selected date contrast", contrast(hero.selected, hero.selectedInk) >= 4.5f)
        }
    }
    @Test fun jadeMatchesOriginalGreenAndNewYearUsesCinnabar() {
        assertEquals(listOf(Color(0xFF174337), Color(0xFF215548), Color(0xFF345E4F)), legacyHeroPalette(CampusPalette.Jade, false).gradient)
        assertEquals(Color(0xFFA52F35), legacyHeroPalette(CampusPalette.NewYear, false).gradient.last())
        assertEquals(11, CampusPalette.entries.map { legacyHeroPalette(it, false).gradient }.distinct().size)
    }
}
