package com.qzc.campuslife.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.os.SystemClock
import android.media.AudioAttributes
import com.qzc.campuslife.data.IcsStore

internal const val TOUCH_ENABLED = "vibrate_enabled"
internal const val TOUCH_LEVEL = "vibrate_level"
internal enum class Touch(val ms: Long) { Tap(19), Select(26), Hold(32), Success(38), Error(23), Preview(65) }
private var lastPulse = -100L

internal fun Context.feedback(kind: Touch) {
    val prefs = IcsStore.prefs(this)
    if (!prefs.getBoolean(TOUCH_ENABLED,true)) return
    runCatching {
        if (Settings.System.getInt(contentResolver,Settings.System.HAPTIC_FEEDBACK_ENABLED,1) == 0) return
        val now = SystemClock.uptimeMillis()
        if (kind != Touch.Preview && now-lastPulse < 35) return
        val motor = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        if (!motor.hasVibrator()) return
        val level = prefs.getInt(TOUCH_LEVEL,1).coerceIn(0,2)
        val duration = kind.ms * (level+2) / 3
        val amp = if (motor.hasAmplitudeControl()) 85 + level*57 else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = if (kind == Touch.Error)
            VibrationEffect.createWaveform(longArrayOf(0,duration,42,duration),intArrayOf(0,amp,0,amp),-1)
        else VibrationEffect.createOneShot(duration,amp)
        if (Build.VERSION.SDK_INT >= 33) {
            motor.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            motor.vibrate(effect, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        }
        lastPulse = now
    }
}


