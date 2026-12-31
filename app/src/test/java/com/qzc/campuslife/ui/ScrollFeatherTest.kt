package com.qzc.campuslife.ui

import androidx.compose.material3.lightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollFeatherTest {
    @Test fun featherStrengthRampsAndClamps() {
        assertEquals(0f, featherProgress(0, 0, 30f), 0.001f)
        assertEquals(.5f, featherProgress(0, 15, 30f), 0.001f)
        assertEquals(1f, featherProgress(0, 90, 30f), 0.001f)
        assertEquals(1f, featherProgress(1, 0, 30f), 0.001f)
    }

    @Test fun plainModeHasNoOffColorSeam() {
        val colors = lightColorScheme()
        listOf(0f, .3f, .54f, .8f, 1f).forEach {
            assertEquals(colors.background, colors.campusBackgroundAt(it, false))
        }
    }
}
