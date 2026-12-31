package com.qzc.campuslife.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewportPlanTest {
    @Test fun largePhoneLimitsHeroWithoutOversizing() {
        val plan = homeViewportPlan(730, 110, 32, 174, 8, 330, 100, 6)
        assertEquals(330, plan.heroHeight)
        assertFalse(plan.servicesFirst)
        assertTrue(110 + 32 + 174 + 24 + plan.heroHeight + 6 <= 730)
    }
    @Test fun compactPhoneReservesBothMeasuredServiceRows() {
        val plan = homeViewportPlan(490, 50, 28, 132, 4, 245, 100, 6)
        assertEquals(245, plan.heroHeight)
        assertFalse(plan.servicesFirst)
        val tiny = homeViewportPlan(360, 50, 28, 132, 4, 245, 100, 6)
        assertEquals(132, tiny.heroHeight)
        assertTrue(50 + 28 + 132 + 12 + tiny.heroHeight + 6 <= 360)
    }
    @Test fun shortWindowPutsAllFourServicesBeforeTheHero() {
        val plan = homeViewportPlan(250, 50, 28, 132, 4, 245, 100, 6)
        assertTrue(plan.servicesFirst)
        assertEquals(245, plan.heroHeight)
    }
    @Test fun newMeasuredTextHeightReducesHeroInsteadOfHidingServiceCards() {
        val plan = homeViewportPlan(590, 92, 36, 186, 4, 330, 100, 6)
        assertEquals(258, plan.heroHeight)
        assertFalse(plan.servicesFirst)
    }
}
