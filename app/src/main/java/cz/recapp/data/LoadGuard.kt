package cz.recapp.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process

/*
 * Remembers which way of loading a model took the app down, so it isn't tried again. A crash in native code or running
 * out of memory can't be caught, so a note is written before each attempt and removed once it returns, whether it
 * worked or threw. A note still there later means the process died in between.
 * An app update forgets everything, as it may have fixed the cause.
 */

private const val KEY_PENDING = "pending"
private const val KEY_CRASHED = "crashed"
private const val KEY_UPDATED_AT = "updated_at"

private fun guardPrefs(context: Context) = context.getSharedPreferences("model_load", 0)

private fun key(model: LocalModel, backend: BackendChoice) = "${model.id}/${backend.name}"

/** The backends of [wanted] that have not crashed the app with this model. Only call while nothing is being loaded. */
fun backendsThatDidNotCrash(context: Context, model: LocalModel, wanted: List<BackendChoice>): List<BackendChoice> {
    val prefs = guardPrefs(context)
    val updatedAt = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    if (prefs.getLong(KEY_UPDATED_AT, 0) != updatedAt) prefs.edit().clear().putLong(KEY_UPDATED_AT, updatedAt).commit()

    var crashed = prefs.getStringSet(KEY_CRASHED, emptySet()).orEmpty()
    prefs.getString(KEY_PENDING, null)?.let { pending ->
        val (attempt, pid) = pending.split('|')
        if (!stoppedByUser(context, pid.toInt())) crashed = crashed + attempt
        prefs.edit().remove(KEY_PENDING).putStringSet(KEY_CRASHED, crashed).commit()
    }
    return wanted.filter { key(model, it) !in crashed }
}

/** Runs [load], noting it down first in case the app does not survive it. */
fun <T> guardedLoad(context: Context, model: LocalModel, backend: BackendChoice, load: () -> T): T {
    // commit() and not apply(): it has to be on disk before the crash
    guardPrefs(context).edit().putString(KEY_PENDING, "${key(model, backend)}|${Process.myPid()}").commit()
    try {
        return load()
    } finally {
        guardPrefs(context).edit().remove(KEY_PENDING).commit()
    }
}

/** Gives every way of loading another chance. */
fun forgetLoadCrashes(context: Context) {
    guardPrefs(context).edit().remove(KEY_PENDING).remove(KEY_CRASHED).commit()
}

/** Swiping the app away or force stopping it during a load is not a crash. Android only tells from version 11 on. */
private fun stoppedByUser(context: Context, pid: Int): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
    val exit = context.getSystemService(ActivityManager::class.java)
        .getHistoricalProcessExitReasons(context.packageName, pid, 1).firstOrNull() ?: return false
    return exit.reason == ApplicationExitInfo.REASON_USER_REQUESTED || exit.reason == ApplicationExitInfo.REASON_USER_STOPPED
}
