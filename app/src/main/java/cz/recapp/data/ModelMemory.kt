package cz.recapp.data

import android.app.ActivityManager
import android.content.Context

/*
 * Whether a model fits in memory. A phone has no separate VRAM, the GPU takes its buffers from the same RAM.
 * Running out while loading is not an exception that could be caught: the phone freezes and Android kills the app,
 * so this has to be checked before.
 */

/** Set in the settings by users who want to try anyway, at the risk of the phone freezing. */
const val PREF_IGNORE_MEMORY_LIMITS = "ignore_memory_limits"

fun memoryLimitsIgnored(context: Context): Boolean =
    context.getSharedPreferences("recapp", 0).getBoolean(PREF_IGNORE_MEMORY_LIMITS, false)

/** Thrown instead of loading a model that would likely take the app down. */
open class ModelLoadException(message: String) : Exception(message)

/** Too little memory is free; a later run may have more. */
class LowMemoryException : ModelLoadException("Not enough free memory, close other apps or wait for tonight")

/** Every way of loading the model has crashed the app before, so trying again is pointless. */
class CrashedBeforeException :
    ModelLoadException("Loading the model crashed the app. To retry, turn on Ignore memory limits in Settings")

private fun memoryInfo(context: Context) = ActivityManager.MemoryInfo().also {
    context.getSystemService(ActivityManager::class.java).getMemoryInfo(it)
}

/** Whether to offer the model: the phone has enough RAM for it, or the user ignores the limits. */
fun LocalModel.fitsDevice(context: Context): Boolean =
    memoryLimitsIgnored(context) || memoryInfo(context).totalMem >= minTotalRam

/** The backends there is enough free memory for right now. The CPU needs the least, it can leave more of the model in storage. */
fun LocalModel.backendsThatFit(context: Context, wanted: List<BackendChoice>): List<BackendChoice> {
    val free = memoryInfo(context).availMem
    val fitting = wanted.filter { free >= if (it == BackendChoice.CPU) freeRamForCpu else freeRamForGpu }
    if (fitting.isNotEmpty() || !memoryLimitsIgnored(context)) return fitting
    // Loading anyway: the CPU has the best chance
    return wanted.filter { it == BackendChoice.CPU }.ifEmpty { wanted }
}

/** The model picked in the settings, or the small one if the pick is too big for this phone. */
fun selectedModel(context: Context): LocalModel =
    LocalModel.fromId(context.getSharedPreferences("recapp", 0).getString("model_id", null))
        .takeIf { it.fitsDevice(context) } ?: LocalModel.E2B
