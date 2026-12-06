package cz.recapp.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.compositionLocalOf

/**
 * Haptic vocabulary of the app. Every call is a no-op when [allowed] says no (setting off, or a recording is running,
 * because the motor would be picked up by the microphone). Uses the phone's vibration primitives when it has them
 * and the predefined effects otherwise (a short one-shot buzz before Android 10, which has neither).
 */
class Haptics(private val vibrator: Vibrator?, private val enabled: () -> Boolean, private val recording: () -> Boolean = { false }) {

    private class Step(val primitive: Int, val scale: Float, val delayMs: Int = 0)

    private val lowTick = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else VibrationEffect.Composition.PRIMITIVE_TICK
    private val thud = if (Build.VERSION.SDK_INT >= 31) VibrationEffect.Composition.PRIMITIVE_THUD else VibrationEffect.Composition.PRIMITIVE_CLICK
    private val tickP = VibrationEffect.Composition.PRIMITIVE_TICK
    private val clickP = VibrationEffect.Composition.PRIMITIVE_CLICK

    // areAllPrimitivesSupported is a binder call, too slow to repeat on every touch
    private val supportCache = HashMap<Int, Boolean>()
    private fun supported(v: Vibrator, primitive: Int) =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportCache.getOrPut(primitive) { v.areAllPrimitivesSupported(primitive) }

    private fun play(fallback: Int, vararg steps: Step, duringRecording: Boolean = false) {
        val v = vibrator ?: return
        if (!enabled() || (recording() && !duringRecording)) return
        val effect = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && steps.all { supported(v, it.primitive) } ->
                VibrationEffect.startComposition().apply {
                    steps.forEach { addPrimitive(it.primitive, it.scale.coerceIn(0.05f, 1f), it.delayMs) }
                }.compose()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> VibrationEffect.createPredefined(fallback)
            else -> legacyEffect(v, fallback)
        }
        v.vibrate(effect)
    }

    /** Android 8/9 have no predefined effects: a one-shot buzz whose length (and strength, when the motor can) follows the effect. */
    private fun legacyEffect(v: Vibrator, fallback: Int): VibrationEffect {
        val (ms, amplitude) = when (fallback) {
            VibrationEffect.EFFECT_TICK -> 8L to 80
            VibrationEffect.EFFECT_HEAVY_CLICK -> 30L to 255
            else -> 15L to 180 // EFFECT_CLICK
        }
        return VibrationEffect.createOneShot(ms, if (v.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE)
    }

    /** Lightest feedback: finger touches a control. */
    fun press(intensity: Float = 0.5f) = play(VibrationEffect.EFFECT_TICK, Step(lowTick, intensity))

    /** A detent, e.g. choosing a radio option. */
    fun tick(intensity: Float = 1f) = play(VibrationEffect.EFFECT_TICK, Step(tickP, intensity))

    /** Something springs back into place: [intensity] 0..1 follows how fast it moved. */
    fun impact(intensity: Float = 1f) {
        if (intensity > 0.75f) play(VibrationEffect.EFFECT_CLICK, Step(clickP, intensity), Step(lowTick, intensity * 0.4f, 45))
        else play(VibrationEffect.EFFECT_CLICK, Step(clickP, intensity))
    }

    /** Long press: a heavy thump. */
    fun heavy() = play(VibrationEffect.EFFECT_HEAVY_CLICK, Step(thud, 1f))

    /** A switch flips: a firm click when it turns on, a softer one when it turns off. */
    fun toggle(on: Boolean) =
        if (on) play(VibrationEffect.EFFECT_CLICK, Step(tickP, 0.6f), Step(clickP, 0.9f, 30))
        else play(VibrationEffect.EFFECT_TICK, Step(lowTick, 0.7f))

    /** Recording starts: a quick rise into a firm click. The one feedback that is allowed right as a recording begins. */
    fun start() = play(VibrationEffect.EFFECT_HEAVY_CLICK, Step(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.6f), Step(clickP, 1f, 40), duringRecording = true)

    /** A dropped weight bouncing to rest: thud, then two decaying ticks. Used when a recording has been saved. */
    fun settle() = play(VibrationEffect.EFFECT_HEAVY_CLICK, Step(thud, 0.9f), Step(lowTick, 0.5f, 80), Step(lowTick, 0.25f, 70))

    companion object {
        val None = Haptics(null, { false })

        fun create(context: Context, enabled: () -> Boolean, recording: () -> Boolean): Haptics {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                context.getSystemService(Vibrator::class.java)
            }
            // Also follows the system "Touch feedback" switch (Settings > Sound & vibration); the lookup is cached by the system
            val systemOn = { Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0 }
            return Haptics(vibrator?.takeIf { it.hasVibrator() }, { enabled() && systemOn() }, recording)
        }
    }
}

val LocalHaptics = compositionLocalOf { Haptics.None }
