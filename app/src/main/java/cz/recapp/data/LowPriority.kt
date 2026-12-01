package cz.recapp.data

import android.os.Process
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

/**
 * Where the model runs. Its threads get a slightly lower priority than the default, so that inference,
 * which keeps every core busy, can't starve the UI thread (that is what makes Android show an ANR dialog).
 * Not the full background priority: that would move them to a cgroup with a small share of the CPU and slow
 * the transcription down a lot. Threads started by the model from these inherit the priority.
 */
val inferenceDispatcher = Executors.newFixedThreadPool(2) { task ->
    Thread {
        Process.setThreadPriority(INFERENCE_PRIORITY)
        task.run()
    }.apply { name = "inference"; isDaemon = true }
}.asCoroutineDispatcher()

private const val INFERENCE_PRIORITY = 5
