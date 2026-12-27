package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.content.pm.PackageManager
import com.flyfishxu.kadb.Kadb

/**
 * Closing the app does not stop it (PR-SYNC-7). The launcher on some handhelds force-stops an app that is taken off the
 * recent apps screen, unless the app is on the maker's own list of those it leaves alone: a system setting, package
 * names with commas between them. The app puts itself there through the unlock, and touches nothing else on the list.
 */
object StayRunning {
    private const val LAUNCHER = "com.android.launcher3"
    private const val LIST = "app_whiteList"

    /** The list with [app] on it, or null when it is there already. [now] is the setting as the device's shell says it. */
    fun with(now: String?, app: String): String? = names(now).let { if (app in it) null else (it + app).joinToString(",") }

    /** The list without [app], or null when it is not there. */
    fun without(now: String?, app: String): String? = names(now).let { if (app !in it) null else (it - app).joinToString(",") }

    private fun names(now: String?) = now.orEmpty().trim().takeIf { it != "null" }.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** Whether the launcher here is one that can force-stop an app at all. On most devices it is not, and nothing is done. */
    fun concerns(context: Context): Boolean =
        context.packageManager.checkPermission("android.permission.FORCE_STOP_PACKAGES", LAUNCHER) == PackageManager.PERMISSION_GRANTED

    /**
     * Whether sync stops here when the app is closed: the launcher stops closed apps, and this one is not on its list yet. The
     * user is told so, and that Unlock ends it (PR-SYNC-7).
     */
    fun stopsWhenClosed(context: Context): Boolean = concerns(context) &&
        (seen(context)?.let { with(it, context.packageName) != null } ?: !ProtectedAccess.paired(context))

    private fun seen(context: Context): String? = runCatching { android.provider.Settings.System.getString(context.contentResolver, LIST) }.getOrNull()

    /** Safe to call at every start: the device is only written to when the app is not on the list yet. */
    fun ensure(context: Context) {
        if (!concerns(context) || !ProtectedAccess.paired(context)) return
        // Read directly where Android allows it, so that the unlock is not opened only to find all is well.
        if (seen(context)?.let { with(it, context.packageName) == null } == true) return
        ProtectedAccess.withDevice(context) { adb -> with(read(adb), context.packageName)?.let { write(adb, it) } }
    }

    /** Takes the app off the list again, while the unlock still can. */
    fun giveUp(context: Context) {
        if (!concerns(context)) return
        ProtectedAccess.withDevice(context) { adb ->
            without(read(adb), context.packageName)?.let { if (it.isEmpty()) adb.shell("settings delete system $LIST") else write(adb, it) }
        }
    }

    private fun read(adb: Kadb): String {
        val answer = adb.shell("settings get system $LIST")
        // Not read is not the same as empty: writing then would lose what is on it.
        check(answer.exitCode == 0) { "the launcher's list could not be read" }
        return answer.output
    }
    private fun write(adb: Kadb, list: String) { adb.shell("settings put system $LIST ${ProtectedAccess.quoted(list)}") }
}
