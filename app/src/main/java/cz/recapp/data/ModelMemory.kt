package cz.recapp.data

import android.app.ActivityManager
import android.content.Context

/*
 * Whether a model fits in memory. A phone has no separate VRAM, the GPU takes its buffers from the same RAM.
 * Running out while loading is not an exception that could be caught: the phone freezes and Android kills the app,
 * so this has to be checked before.
 */

/** Thrown instead of loading a model when too little memory is free; a later run may have more. */
class LowMemoryException : Exception("Not enough free memory, close other apps or wait for tonight")

private fun memoryInfo(context: Context) = ActivityManager.MemoryInfo().also {
    context.getSystemService(ActivityManager::class.java).getMemoryInfo(it)
}

/** Whether this phone has enough RAM for the model at all. */
fun LocalModel.fitsDevice(context: Context): Boolean = memoryInfo(context).totalMem >= minTotalRam

/** The backends there is enough free memory for right now. The CPU needs the least, it can leave more of the model in storage. */
fun LocalModel.backendsThatFit(context: Context, wanted: List<BackendChoice>): List<BackendChoice> {
    val free = memoryInfo(context).availMem
    return wanted.filter { free >= if (it == BackendChoice.CPU) freeRamForCpu else freeRamForGpu }
}

/** The model picked in the settings, or the small one if the pick is too big for this phone. */
fun selectedModel(context: Context): LocalModel =
    LocalModel.fromId(context.getSharedPreferences("recapp", 0).getString("model_id", null))
        .takeIf { it.fitsDevice(context) } ?: LocalModel.E2B
