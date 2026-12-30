package com.qzc.campuslife.ui

import org.junit.Assert.*
import org.junit.Test

class AppearanceModeStateTest {
    @Test fun smoothModeNeverReenablesGlassWhenTurnedOff() {
        val before = AppearanceModeState(true, true, false)
        val on = before.setSmooth(true)
        assertEquals(AppearanceModeState(false, false, true), on)
        val off = on.setSmooth(false)
        assertEquals(AppearanceModeState(false, false, false), off)
        assertEquals(off, AppearanceModeState.fromPreferences(off.globalGlass, off.dockGlass, off.smoothMode))
    }

    @Test fun individualSwitchesRequireDeliberateReenable() {
        val on = AppearanceModeState(true, true, false).setSmooth(true)
        assertEquals(AppearanceModeState(true, false, false), on.setGlobal(true))
        assertEquals(AppearanceModeState(false, true, false), on.setDock(true))
        assertEquals(on, on.setDock(false))
    }

    @Test fun previousVersionWithBothMaterialsOffKeepsSmoothMode() {
        assertEquals(AppearanceModeState(false, false, true), AppearanceModeState.fromPreferences(false, false, null))
        assertEquals(AppearanceModeState(true, false, false), AppearanceModeState.fromPreferences(true, false, null))
    }
}
