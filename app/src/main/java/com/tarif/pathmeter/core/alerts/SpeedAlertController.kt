package com.tarif.pathmeter.core.alerts

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import com.tarif.pathmeter.core.model.AppSettings
import com.tarif.pathmeter.core.model.MovementMode
import com.tarif.pathmeter.core.model.SpeedUnit
import java.util.Locale

/**
 * Throttled haptic, audio tone, and optional TTS voice alert controller for speed limit
 * and GPS signal-lost warnings. Works completely offline.
 */
class SpeedAlertController(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var toneGenerator: ToneGenerator? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private var lastSpeedAlertElapsedMs = 0L
    private var lastSignalLostAlertElapsedMs = 0L

    fun onSpeedLimitExceeded(
        settings: AppSettings,
        mode: MovementMode,
        currentSpeedMs: Float,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSpeedAlertElapsedMs < SPEED_ALERT_COOLDOWN_MS) return
        lastSpeedAlertElapsedMs = now

        if (settings.vibrationAlertEnabled) {
            vibratePattern(longArrayOf(0, 140, 80, 140))
        }
        if (settings.soundAlertEnabled) {
            playTone(ToneGenerator.TONE_PROP_BEEP2, 240)
        }
        if (settings.voiceAnnouncementEnabled) {
            val unitLabel = when (settings.speedUnit) {
                SpeedUnit.KMH -> "kilometers per hour"
                SpeedUnit.MPH -> "miles per hour"
                SpeedUnit.MS -> "meters per second"
            }
            val limitText = settings.speedUnit.formatLimitFromKmh(settings.speedLimitKmhFor(mode))
            val speedText = settings.speedUnit.formatSpeed(currentSpeedMs)
            speak("Speed alert. $speedText $unitLabel. Limit is $limitText.")
        }
    }

    fun onGpsSignalLost(settings: AppSettings) {
        if (!settings.signalLostAlertEnabled) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSignalLostAlertElapsedMs < SIGNAL_LOST_COOLDOWN_MS) return
        lastSignalLostAlertElapsedMs = now

        if (settings.vibrationAlertEnabled) {
            vibratePattern(longArrayOf(0, 220))
        }
        if (settings.soundAlertEnabled) {
            playTone(ToneGenerator.TONE_PROP_NACK, 260)
        }
        if (settings.voiceAnnouncementEnabled) {
            speak("GPS signal lost.")
        }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching { textToSpeech?.shutdown() }
        textToSpeech = null
        ttsReady = false
    }

    private fun vibratePattern(timings: LongArray) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            vib.vibrate(VibrationEffect.createWaveform(timings, -1))
        }
    }

    private fun playTone(tone: Int, durationMs: Int) {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            }
            toneGenerator?.startTone(tone, durationMs)
        }
    }

    private fun speak(message: String) {
        if (textToSpeech == null) {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    textToSpeech?.language = Locale.US
                    ttsReady = true
                    textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "path_meter_alert")
                }
            }
            return
        }
        if (ttsReady) {
            runCatching {
                textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "path_meter_alert")
            }
        }
    }

    companion object {
        private const val SPEED_ALERT_COOLDOWN_MS = 5_000L
        private const val SIGNAL_LOST_COOLDOWN_MS = 15_000L
    }
}
