package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import io.github.anakin06labs.pixelrelay.core.Played
import io.github.anakin06labs.pixelrelay.core.RetroArchFiles
import io.github.anakin06labs.pixelrelay.core.SaveFolders
import io.github.anakin06labs.pixelrelay.core.SaveSorting
import java.io.File

/**
 * RetroArch's own record of what was played with which core, where it saves, and how it sorts saves. It is
 * only ever read. When one cannot be read nothing is known, and a save stays or goes where it came from.
 */
object RetroArchRecord {
    /** Where the list is, for a test. Null on a device: RetroArch's usual places are looked in. */
    @Volatile var listForTest: File? = null

    /** The settings file, for a test. Null on a device. */
    @Volatile var settingsForTest: File? = null

    private const val LIST = "content_history.lpl"
    private const val SETTINGS = "retroarch.cfg"
    private const val LARGEST = 8L * 1024 * 1024
    private const val ASK_AGAIN = 10 * 60_000L

    // What the unlock was last asked for. Reaching through it takes a while, so it is not done on every pass.
    private class Asked(val at: Long, val text: String?)
    private val asked = mutableMapOf<String, Asked>()

    private fun appFolders(): List<String> = Storage.roots().flatMap { root -> Engine.RETROARCH_PACKAGES.map { "${root.path}/Android/data/$it/files" } }

    private fun open(path: String): String? = runCatching { File(path).takeIf { it.isFile && it.length() in 1..LARGEST }?.readText() }.getOrNull()

    /** The first of [paths] that can be read through the unlock, when the device has one. */
    @Synchronized
    private fun throughUnlock(context: Context, name: String, paths: List<String>, leftAt: Long = 0): String? {
        if (!ProtectedAccess.paired(context)) return null
        val now = System.currentTimeMillis()
        // Asked again sooner once RetroArch has been left: that is when it writes its settings.
        asked[name]?.takeIf { it.text != null && it.at > leftAt && now - it.at in 0 until ASK_AGAIN }?.let { return it.text }
        val text = runCatching {
            ProtectedAccess.withDevice(context) { adb ->
                paths.firstNotNullOfOrNull { path -> adb.shell("head -c $LARGEST ${ProtectedAccess.quoted(path)} 2>/dev/null").output.takeIf { it.isNotBlank() } }
            }
        }.getOrNull()
        asked[name] = Asked(now, text)
        return text
    }

    /** When RetroArch last wrote its list, and the file of the game at its top: it writes it as a game starts. Null for a list in app storage, or none. */
    fun lastStarted(): Pair<Long, String>? {
        val lists = listForTest?.let(::listOf) ?: Storage.roots().flatMap { root -> listOf("playlists/builtin", "playlists", "").map { File("${root.path}/RetroArch/$it".trimEnd('/') + "/$LIST") } }
        val list = lists.filter { it.isFile }.maxByOrNull { it.lastModified() } ?: return null
        return open(list.path)?.let(RetroArchFiles::lastPath)?.let { list.lastModified() to it }
    }

    /**
     * When RetroArch last closed a game. It writes how long one was played, a small file for each beside its lists, at that moment and
     * at no other: as "Close Content" is chosen, as another game takes its place, and as RetroArch itself is closed. Null where it keeps none.
     */
    fun lastClosed(): Long? {
        val logs = listForTest?.let { listOf(File(it.parentFile, "logs")) } ?: Storage.roots().map { File("${it.path}/RetroArch/playlists/logs") }
        return logs.flatMap { it.listFiles().orEmpty().asList() }.flatMap { one -> if (one.isDirectory) one.listFiles().orEmpty().asList() else listOf(one) }.filter { it.name.endsWith(".lrtl") }.maxOfOrNull { it.lastModified() }
    }

    /** The cores RetroArch has a play log of for a game's name, each in a folder of its own, and when each was last closed with it. */
    fun logged(stem: String): Map<String, Long> {
        val logs = listForTest?.let { listOf(File(it.parentFile, "logs")) } ?: Storage.roots().map { File("${it.path}/RetroArch/playlists/logs") }
        return logs.flatMap { it.listFiles().orEmpty().asList() }.mapNotNull { core -> File(core, "$stem.lrtl").takeIf { it.isFile }?.let { core.name to it.lastModified() } }.toMap()
    }

    /** How many games that list holds before the oldest are dropped. RetroArch's own number where its settings cannot be read. */
    fun listHolds(context: Context): Int =
        runCatching { settings(context, 0) }.getOrNull()?.let { Regex("(?m)^\\s*content_history_size\\s*=\\s*\"?(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 200

    /** Whether RetroArch keeps that list at all: with it switched off, what stands at its top is of long ago. */
    fun keepsList(context: Context): Boolean = runCatching { settings(context, 0) }.getOrNull()?.let { Regex("(?m)^\\s*history_list_enable\\s*=\\s*\"?false").containsMatchIn(it) } != true

    /** What was played, newest first. */
    fun played(context: Context): List<Played> {
        listForTest?.let { return open(it.path)?.let(RetroArchFiles::played).orEmpty() }
        val places = Storage.roots().flatMap { root -> listOf("playlists/builtin", "playlists", "").map { "${root.path}/RetroArch/$it".trimEnd('/') + "/$LIST" } }
        val found = places.map(::File).filter { it.isFile }.sortedByDescending { it.lastModified() }.mapNotNull { open(it.path) }
        if (found.isNotEmpty()) return found.flatMap(RetroArchFiles::played)
        val inApp = appFolders().flatMap { listOf("$it/playlists/builtin/$LIST", "$it/$LIST") }
        return (inApp.firstNotNullOfOrNull(::open) ?: throughUnlock(context, LIST, inApp))?.let(RetroArchFiles::played).orEmpty()
    }

    /** RetroArch's settings as it last wrote them. Null when they cannot be read. With two RetroArchs, those written last. */
    private fun settings(context: Context, leftAt: Long): String? {
        settingsForTest?.let { return open(it.path) }
        if (listForTest != null) return null
        val places = appFolders().map { "$it/$SETTINGS" }
        val plain = places.map(::File).filter { it.isFile }.sortedByDescending { it.lastModified() }.firstNotNullOfOrNull { open(it.path) }
        Diag.detail("RetroArch settings: " + if (plain != null) "read as a plain file" else "not readable as a plain file")
        return plain ?: throughUnlock(context, SETTINGS, places, leftAt)
    }

    /** Whether RetroArch's settings can be read as things are. */
    fun readable(context: Context): Boolean = settings(context, 0) != null

    /** How saves are sorted into folders. Null when the settings cannot be read. */
    fun sorting(context: Context, leftAt: Long = 0): SaveSorting? = settings(context, leftAt)?.let(RetroArchFiles::sorting)

    /** How save states are sorted into folders. Null when the settings cannot be read. */
    fun stateSorting(context: Context, leftAt: Long = 0): SaveSorting? = settings(context, leftAt)?.let(RetroArchFiles::stateSorting)

    /** The folders RetroArch saves to. Null when the settings cannot be read. */
    fun folders(context: Context, leftAt: Long = 0): SaveFolders? = settings(context, leftAt)?.let(RetroArchFiles::folders)

    /** When RetroArch was installed on this device. Null when it is not. */
    fun installedAt(context: Context): Long? = Engine.RETROARCH_PACKAGES.mapNotNull { runCatching { context.packageManager.getPackageInfo(it, 0).firstInstallTime }.getOrNull() }.maxOrNull()
        ?: if (settingsForTest != null) 0 else null
}
