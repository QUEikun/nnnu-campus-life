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
    @Test fun orbShrinksToMiniIconThenExpandsIntoCapsule() {
        assertEquals(LiquidOrbDimensions(100f, 58f), liquidOrbDimensions(100f, 58f, 0f))
        assertEquals(LiquidOrbDimensions(24f, 24f), liquidOrbDimensions(100f, 58f, 1f))
        val midway = liquidOrbDimensions(100f, 58f, .60f)
        assertEquals(midway.width, midway.height, .001f)
        org.junit.Assert.assertTrue(midway.width in 24f..58f)
        assertEquals(LiquidOrbDimensions(24f, 24f), liquidOrbDimensions(100f, 58f, 2f))
        assertEquals(LiquidOrbDimensions(18f, 18f), liquidOrbDimensions(18f, 58f, 1f))
    }
    @Test fun seededWobbleIsBoundedAndDoesNotJitterAtRest() {
        assertEquals(LiquidOrbWobble(0f, 0f, 1f, 0f), liquidOrbWobble(1f, .45f, 1f, 0f))
        val a = liquidOrbWobble(1.7f, .2f, 1f, 1f)
        val b = liquidOrbWobble(1.7f, 2.2f, 1f, 1f)
        org.junit.Assert.assertNotEquals(a, b)
        org.junit.Assert.assertTrue(kotlin.math.abs(a.x) <= 1.71f)
        org.junit.Assert.assertTrue(kotlin.math.abs(a.y) <= 1.26f)
        org.junit.Assert.assertTrue(a.scale in .949f..1.051f)
        org.junit.Assert.assertTrue(kotlin.math.abs(a.glint) <= .181f)
    }
}
