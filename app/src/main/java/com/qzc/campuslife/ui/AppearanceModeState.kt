package com.qzc.campuslife.ui

/** A deliberate preset and its two independent material preferences. */
internal data class AppearanceModeState(
    val globalGlass: Boolean,
    val dockGlass: Boolean,
    val smoothMode: Boolean
) {
    fun setSmooth(enabled: Boolean): AppearanceModeState =
        if (enabled) copy(globalGlass = false, dockGlass = false, smoothMode = true)
        else copy(smoothMode = false)

    fun setGlobal(enabled: Boolean): AppearanceModeState =
        copy(globalGlass = enabled, smoothMode = smoothMode && !enabled)

    fun setDock(enabled: Boolean): AppearanceModeState =
        copy(dockGlass = enabled, smoothMode = smoothMode && !enabled)

    companion object {
        fun fromPreferences(globalGlass: Boolean, dockGlass: Boolean, smoothMode: Boolean?): AppearanceModeState =
            AppearanceModeState(globalGlass, dockGlass,
                (smoothMode ?: (!globalGlass && !dockGlass)) && !globalGlass && !dockGlass)
    }
}
