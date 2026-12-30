package com.qzc.campuslife

import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshRatePolicyTest {
    private val current = RefreshRateMode(1280, 2772, 60f)
    private val supported = listOf(
        current,
        RefreshRateMode(1280, 2772, 90f),
        RefreshRateMode(1280, 2772, 120.00001f),
        RefreshRateMode(1280, 2772, 144.00002f),
        RefreshRateMode(1920, 3840, 165f)
    )
    private val alternatives = floatArrayOf(90f, 120.00001f, 144.00002f)

    @Test fun respectsNominalUserPeakDespiteModeRounding() {
        assertEquals(120.00001f, choosePreferredRefreshRate(current, supported, alternatives, 120f, false), 0.001f)
        assertEquals(90f, choosePreferredRefreshRate(current, supported, alternatives, 90f, false), 0.001f)
        assertEquals(0f, choosePreferredRefreshRate(current, supported, alternatives, 60f, false), 0.001f)
    }

    @Test fun powerSaverAlwaysDefersToSystem() {
        assertEquals(0f, choosePreferredRefreshRate(current, supported, alternatives, 144f, true), 0.001f)
    }

    @Test fun onlySameResolutionAndSeamlessModesEligible() {
        assertEquals(90f, choosePreferredRefreshRate(current, supported, floatArrayOf(90f, 165f), null, false), 0.001f)
        assertEquals(0f, choosePreferredRefreshRate(current, supported, floatArrayOf(), null, false), 0.001f)
    }

    @Test fun olderAndroidWithoutSeamlessReportAndAbsentCapCanRequestBestSupportedSameResolution() {
        assertEquals(144.00002f, choosePreferredRefreshRate(current, supported, null, null, false), 0.001f)
        assertEquals(0f, choosePreferredRefreshRate(current, listOf(current), null, null, false), 0.001f)
    }

    @Test fun capChangeWhileDisplayIsAlreadyHighDoesNotKeepHighRequest() {
        val high = RefreshRateMode(1280, 2772, 120f)
        assertEquals(0f, choosePreferredRefreshRate(high, supported, floatArrayOf(60f, 90f), 60f, false), 0.001f)
        assertEquals(90f, choosePreferredRefreshRate(high, supported, floatArrayOf(60f, 90f), 90f, false), 0.001f)
    }
}
