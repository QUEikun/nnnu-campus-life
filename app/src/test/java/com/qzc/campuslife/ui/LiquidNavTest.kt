package com.qzc.campuslife.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LiquidNavTest {
    @Test fun tracksFingerAndClampsAtEdges() {
        assertEquals(0f, liquidTabPosition(-12f, 100f, 4), .001f)
        assertEquals(0f, liquidTabPosition(50f, 100f, 4), .001f)
        assertEquals(1.25f, liquidTabPosition(175f, 100f, 4), .001f)
        assertEquals(3f, liquidTabPosition(450f, 100f, 4), .001f)
        assertEquals(0f, liquidTabPosition(100f, 0f, 4), .001f)
    }
    @Test fun releaseSnapsToNearestTab() {
        assertEquals(0, liquidTabIndex(.49f, 4))
        assertEquals(1, liquidTabIndex(.50f, 4))
        assertEquals(3, liquidTabIndex(2.95f, 4))
        assertEquals(3, liquidTabIndex(9f, 4))
    }
    @Test fun dropMorphAndEnlargementRemainBounded() {
        assertEquals(LiquidDropFactors(1f, 1f), liquidDropFactors(0f, 0f))
        val shaped = liquidDropFactors(1f, 0f)
        val expanded = liquidDropFactors(1f, 1f)
        assertEquals(shaped, liquidDropFactors(-1f, 0f))
        assertEquals(1.13f, shaped.width, .001f)
        assertEquals(1.38f, expanded.width, .001f)
        assertEquals(1.065f, expanded.height, .001f)
        assertEquals(liquidDropFactors(1f, 1.08f), liquidDropFactors(5f, 10f))
    }}
