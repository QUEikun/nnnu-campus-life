package com.qzc.campuslife

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.View
import android.view.ViewGroup
import kotlin.math.abs

/** Pure display-mode representation for policy tests (not a device's current active mode). */
internal data class RefreshRateMode(val width: Int, val height: Int, val hz: Float)

private const val RATE_TOLERANCE = 0.25f
private const val NORMAL_RATE_HZ = 60f

/**
 * Returns an app-window preference only if there is an eligible high-refresh mode.
 * Keep the active resolution; when Android exposes seamless alternatives, respect them.
 * 0 means defer entirely to the OS (including power saver and 60 Hz devices).
 * The tolerance handles modes reported as e.g. 120.00001 Hz for a nominal 120 Hz user limit.
 */
internal fun choosePreferredRefreshRate(
    current: RefreshRateMode,
    supported: List<RefreshRateMode>,
    seamlessAlternatives: FloatArray?,
    userPeakHz: Float?,
    batterySaver: Boolean
): Float {
    if (batterySaver || !current.hz.isFinite() || current.hz <= 0f) return 0f
    val cap = userPeakHz?.takeIf { it.isFinite() && it > 0f } ?: Float.POSITIVE_INFINITY
    val candidates = (supported + current).asSequence().filter {
        it.width == current.width && it.height == current.height &&
            it.hz.isFinite() && it.hz > 0f && it.hz <= cap + RATE_TOLERANCE &&
            (seamlessAlternatives == null ||
                abs(it.hz - current.hz) <= RATE_TOLERANCE ||
                seamlessAlternatives.any { rate -> abs(rate - it.hz) <= RATE_TOLERANCE })
    }
    val best = candidates.maxOfOrNull { it.hz } ?: return 0f
    return best.takeIf { it > NORMAL_RATE_HZ + RATE_TOLERANCE } ?: 0f
}

/**
 * Foreground-only high-refresh *hint*, never a global setting change.
 * Android's display scheduler retains final authority (power/thermal policy, competing windows,
 * per-app/OEM policies and actual render workload can all lower the resulting rate).
 * See WindowManager.LayoutParams.preferredRefreshRate and Display.Mode.alternativeRefreshRates.
 */
internal class RefreshRatePolicy(private val activity: Activity) {
    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var observerRegistered = false
    private var listenerRegistered = false
    private var receiverRegistered = false
    private var lastRequested: Float? = null
    private var hintedViews: List<View> = emptyList()

    private val displayManager: DisplayManager?
        get() = activity.getSystemService(DisplayManager::class.java)

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            update()
        }
    }

    private val displays = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = update()
        override fun onDisplayRemoved(displayId: Int) = update()
        override fun onDisplayChanged(displayId: Int) {
            if (currentDisplay()?.displayId == displayId) update()
        }
    }

    private val powerChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) update()
        }
    }

    fun start() {
        if (active) {
            update()
            return
        }
        active = true
        runCatching {
            activity.contentResolver.registerContentObserver(
                Settings.System.getUriFor(PEAK_REFRESH_RATE), false, settingsObserver
            )
            observerRegistered = true
        }
        runCatching {
            displayManager?.let {
                it.registerDisplayListener(displays, handler)
                listenerRegistered = true
            }
        }
        runCatching {
            val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            if (Build.VERSION.SDK_INT >= 33) {
                activity.registerReceiver(powerChanges, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag", "DEPRECATION")
                activity.registerReceiver(powerChanges, filter)
            }
            receiverRegistered = true
        }
        update()
        // Ensure the Compose root is present even when resume occurs before attachment.
        activity.window.decorView.post { update() }
    }

    fun stop() {
        if (!active) return
        active = false
        if (observerRegistered) {
            runCatching { activity.contentResolver.unregisterContentObserver(settingsObserver) }
            observerRegistered = false
        }
        if (listenerRegistered) {
            runCatching { displayManager?.unregisterDisplayListener(displays) }
            listenerRegistered = false
        }
        if (receiverRegistered) {
            runCatching { activity.unregisterReceiver(powerChanges) }
            receiverRegistered = false
        }
        applyHint(0f)
        lastRequested = null
    }

    @Suppress("DEPRECATION")
    private fun currentDisplay(): Display? = runCatching {
        activity.window.decorView.display ?: if (Build.VERSION.SDK_INT >= 30) {
            activity.display
        } else {
            activity.windowManager.defaultDisplay
        }
    }.getOrNull()

    private fun update() {
        if (!active) return
        val display = currentDisplay()?.takeIf { it.isValid }
        val saver = runCatching {
            activity.getSystemService(PowerManager::class.java)?.isPowerSaveMode ?: false
        }.getOrDefault(false)
        // OEMs can omit or protect this setting. Android still enforces its own user limit.
        // Only READ through the public Settings API; never request WRITE_SETTINGS.
        val peak = runCatching {
            Settings.System.getFloat(activity.contentResolver, PEAK_REFRESH_RATE, Float.NaN)
        }.getOrNull()?.takeIf { it.isFinite() && it > 0f }
        val preference = runCatching {
            display?.let {
                val mode = it.mode
                val alternatives = if (Build.VERSION.SDK_INT >= 31) mode.alternativeRefreshRates else null
                choosePreferredRefreshRate(
                    current = RefreshRateMode(mode.physicalWidth, mode.physicalHeight, mode.refreshRate),
                    supported = it.supportedModes.map { m ->
                        RefreshRateMode(m.physicalWidth, m.physicalHeight, m.refreshRate)
                    },
                    seamlessAlternatives = alternatives,
                    userPeakHz = peak,
                    batterySaver = saver
                )
            } ?: 0f
        }.getOrDefault(0f)
        applyHint(preference)
        if (lastRequested != preference) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "requestedHz=$preference activeHz=${display?.refreshRate} peakHz=$peak powerSave=$saver")
            }
            lastRequested = preference
        }
    }

    private fun applyHint(hz: Float) {
        // LayoutParams is a seamless-only frame-rate preference on API 34+; do not set
        // preferredDisplayModeId, which also requests other display properties.
        runCatching {
            val attrs = activity.window.attributes
            if (abs(attrs.preferredRefreshRate - hz) > 0.01f) {
                attrs.preferredRefreshRate = hz
                activity.window.attributes = attrs
            }
        }
        if (Build.VERSION.SDK_INT >= 35) {
            // API 35's View-level hint supplements the window preference while views render.
            // The hint does not propagate to children. Include the content/Compose root and its
            // immediate rendering child; do not force invalidation or continuously draw frames.
            val roots = if (hz > 0f) contentRenderingRoots() else emptyList()
            (hintedViews - roots.toSet()).forEach {
                runCatching { it.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT) }
            }
            if (roots != hintedViews || lastRequested != hz) {
                roots.forEach { runCatching { it.setRequestedFrameRate(hz) } }
            }
            hintedViews = roots
        }
    }

    private fun contentRenderingRoots(): List<View> {
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return emptyList()
        val host = content.getChildAt(0)
        val renderer = (host as? ViewGroup)?.getChildAt(0)
        return listOfNotNull(content, host, renderer).distinct()
    }

    private companion object {
        const val PEAK_REFRESH_RATE = "peak_refresh_rate"
        const val TAG = "CampusRefreshRate"
    }
}
