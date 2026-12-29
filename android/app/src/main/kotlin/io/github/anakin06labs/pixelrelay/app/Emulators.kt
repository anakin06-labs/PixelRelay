package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import java.io.File
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

class KnownEmulator(
    val id: String, val name: String, val packages: List<String>, val systems: String,
    /** The systems whose games this emulator plays, by [io.github.anakin06labs.pixelrelay.core.Systems] id. Empty for one that plays many. */
    val plays: Set<String> = emptySet(),
)

class InstalledEmulator(val emulator: KnownEmulator, val packageName: String, val label: String, val icon: ImageBitmap?)

/**
 * The emulators this app looks for. They are a list, not code: an app's name, the names it may be installed
 * under (itself and its forks), and the systems it plays. The list comes with the app, and a newer one is
 * read from the project's own pages now and then, so a fork under a new name is recognized without a new
 * version of the app. How an emulator keeps its saves is never in the list: that is in [SaveSources], and
 * is only ever added after it has been checked with a real save.
 */
object Emulators {
    private const val LIST = "https://raw.githubusercontent.com/anakin06-labs/PixelRelay/main/android/app/src/main/resources/emulators.json"
    private const val KEPT = "emulators.json"
    private val ID = Regex("[a-z0-9-]{1,24}")
    private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+){1,9}")

    private val own = parse(Emulators::class.java.getResourceAsStream("/emulators.json")!!.readBytes().decodeToString())!!
    private val builtIn: List<KnownEmulator> = own.second

    /** Each emulator with every app it may be installed as: the list as it is written. */
    @Volatile private var families: List<KnownEmulator> = builtIn

    /**
     * A version of an emulator installed beside another version of it. Each version keeps its saves in a
     * folder of its own, so each is its own row, pointed at its own folder. They share the emulator's saves.
     */
    class Member(val family: String, val packageName: String) { val id: String get() = "$family~$packageName" }

    /** The versions that have a row of their own, as last seen. A new list is made when it changes, never changed in place. */
    @Volatile var members: List<Member> = emptyList()
        private set

    /** For each emulator with versions, the app that goes by the emulator's own name here: the first one seen. */
    @Volatile private var holders: Map<String, String> = emptyMap()

    /**
     * Every emulator as the app looks after it: one entry for each, and one more for each version that has
     * a row of its own. An emulator's own entry no longer names the apps that have theirs.
     */
    @Volatile var known: List<KnownEmulator> = builtIn
        private set

    /** The emulator a row is a version of: itself, for most. */
    fun familyOf(id: String): String = id.substringBefore('~')

    /** RetroArch and the memory card emulators are looked after one to a device still. */
    private fun shares(family: String) = family != Engine.RETROARCH && family !in Engine.CARD_EMULATORS

    private fun rebuild() {
        val apart = members.groupBy { it.family }
        known = families.map { family -> apart[family.id]?.let { own -> KnownEmulator(family.id, family.name, family.packages - own.map { it.packageName }.toSet(), family.systems, family.plays) } ?: family } +
            members.mapNotNull { member -> families.firstOrNull { it.id == member.family }?.let { KnownEmulator(member.id, it.name, listOf(member.packageName), it.systems, it.plays) } }
    }

    private const val VERSIONS = "versions.txt"

    private fun readVersions(context: Context) {
        val lines = runCatching { File(context.filesDir, VERSIONS).readLines() }.getOrDefault(emptyList()).map { it.split('\t') }.filter { it.size == 3 && PACKAGE.matches(it[2]) }
        holders = lines.filter { it[0] == "first" }.associate { it[1] to it[2] }
        members = lines.filter { it[0] == "beside" }.map { Member(it[1], it[2]) }
        rebuild()
    }

    private fun writeVersions(context: Context) {
        runCatching {
            File(context.filesDir, VERSIONS).writeText((holders.map { "first\t${it.key}\t${it.value}" } + members.map { "beside\t${it.family}\t${it.packageName}" }).joinToString("\n"))
        }
    }

    /** Tests only: what was seen of the installed apps is forgotten, and the versions too unless told otherwise. */
    fun forgetForTest(context: Context, members: Boolean = true) {
        lastLook = null; labels.clear()
        if (members) { this.members = emptyList(); holders = emptyMap(); families = builtIn; File(context.filesDir, VERSIONS).delete(); rebuild() }
    }

    /** Reads a list. Null for anything that is not one: every name in it is checked, since it may have come from outside. */
    fun parse(text: String): Pair<Int, List<KnownEmulator>>? = runCatching {
        if (text.length > 200_000) return null
        val root = org.json.JSONObject(text)
        val entries = root.getJSONArray("emulators")
        if (entries.length() > 300) return null
        fun words(array: org.json.JSONArray) = (0 until array.length()).map { array.getString(it) }
        val found = (0 until entries.length()).map { index ->
            val entry = entries.getJSONObject(index)
            val id = entry.getString("id"); val name = entry.getString("name"); val systems = entry.getString("systems")
            val packages = words(entry.getJSONArray("packages")); val plays = words(entry.getJSONArray("plays"))
            require(ID.matches(id) && name.length in 1..40 && systems.length in 1..40 && packages.size in 1..40 && plays.size <= 40)
            require(packages.all { PACKAGE.matches(it) && it.length <= 120 } && plays.all { ID.matches(it) })
            KnownEmulator(id, name, packages, systems, plays.toSet())
        }
        require(found.map { it.id }.toSet().size == found.size)
        root.getInt("version") to found
    }.getOrNull()

    /**
     * A newer list only ever adds: more names an emulator this app knows may be installed under, and more
     * emulators to recognize. It cannot take away or rename what the app came with. One that is not newer than the
     * app's own adds nothing: what it has more was taken out since (PR-FIND-4).
     */
    private fun merged(list: Pair<Int, List<KnownEmulator>>): List<KnownEmulator> {
        val newer = if (list.first > own.first) list.second else return builtIn
        val extra = newer.associateBy { it.id }
        return builtIn.map { mine -> KnownEmulator(mine.id, mine.name, (mine.packages + extra[mine.id]?.packages.orEmpty()).distinct(), mine.systems, mine.plays) } +
            newer.filter { entry -> builtIn.none { it.id == entry.id } }
    }

    /** Uses the list kept from the last look, when there is one. */
    fun load(context: Context) {
        runCatching { File(context.filesDir, KEPT).takeIf { it.isFile }?.readText()?.let(::parse) }.getOrNull()?.let { families = merged(it) }
        readVersions(context)
    }

    /** Looks for a newer list, at most once a day. Nothing about this device is sent: it is one plain download. */
    fun refresh(context: Context, store: Store) {
        if (System.currentTimeMillis() - (store.text("listAt")?.toLongOrNull() ?: 0) < 24 * 3_600_000L) return
        store.setText("listAt", System.currentTimeMillis().toString())
        runCatching {
            val text = (listForTest ?: ::newestList)() ?: return
            val read = parse(text) ?: return
            File(context.filesDir, KEPT).writeText(text)
            families = merged(read)
            rebuild()
        }
    }

    /** For tests: the newest list, in place of asking for it. */
    @Volatile var listForTest: (() -> String?)? = null

    private fun newestList(): String? {
        val link = java.net.URL(LIST).openConnection() as java.net.HttpURLConnection
        link.connectTimeout = 10_000; link.readTimeout = 10_000; link.instanceFollowRedirects = false
        // Android's own word for the caller names the device.
        link.setRequestProperty("User-Agent", "PixelRelay")
        try {
            return if (link.responseCode == 200) link.inputStream.use { it.readNBytes(200_001) }.decodeToString() else null
        } finally { link.disconnect() }
    }

    /** True for an emulator whose saves this version of the app syncs. Every other one it recognizes waits. */
    fun synced(id: String): Boolean = id == Engine.RETROARCH || id in Engine.CARD_EMULATORS || SaveSources.under(id).isNotEmpty()

    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * What an emulator is called on this device: the installed app's own name. A fork is shown as itself,
     * never under the name of the emulator it comes from. One that is not installed goes by its usual name.
     */
    fun nameOf(id: String): String = labels[id] ?: known.firstOrNull { it.id == id }?.name ?: id

    /** The known emulators that are installed, synced ones first. */
    /** The last look at what is installed, and when. Asking Android and drawing each icon is slow, and screens ask often. */
    @Volatile private var lastLook: Pair<Long, List<InstalledEmulator>>? = null

    fun installed(context: Context): List<InstalledEmulator> {
        // What was seen last is answered at once. When that is more than a few seconds old it is looked at again
        // behind the scenes, so an emulator installed just now still shows up on the next look.
        val last = lastLook ?: return look(context).also { lastLook = android.os.SystemClock.elapsedRealtime() to it }
        if (android.os.SystemClock.elapsedRealtime() - last.first > 4_000 && looking.compareAndSet(false, true)) {
            val app = context.applicationContext
            kotlin.concurrent.thread { try { lastLook = android.os.SystemClock.elapsedRealtime() to look(app) } finally { looking.set(false) } }
        }
        return last.second
    }

    /** An app's icon, drawn once for each version of it that is installed: where an app lies changes with every install. */
    private val icons = java.util.concurrent.ConcurrentHashMap<String, Pair<String, androidx.compose.ui.graphics.ImageBitmap>>()
    private fun iconOf(context: Context, info: android.content.pm.ApplicationInfo, read: () -> android.graphics.drawable.Drawable): androidx.compose.ui.graphics.ImageBitmap? {
        val at = info.sourceDir.orEmpty()
        icons[info.packageName]?.takeIf { it.first == at }?.let { return it.second }
        return runCatching { squareIcon(read()) }.getOrNull()?.let { drawn ->
            // Kept, for the day the app is not installed any more: its card on Home goes on showing it, in gray.
            runCatching { kept(context, info.packageName).let { file -> file.parentFile?.mkdirs(); file.outputStream().use { drawn.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
            drawn.asImageBitmap().also { icons[info.packageName] = at to it }
        }
    }

    private val looking = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun kept(context: Context, packageName: String) = File(context.filesDir, "icons/$packageName.png")
    /** The icon an app had when it was last seen installed. Reads a file. Null when none was kept. */
    fun lastIcon(context: Context, packageName: String): androidx.compose.ui.graphics.ImageBitmap? = runCatching { android.graphics.BitmapFactory.decodeFile(kept(context, packageName).path)?.asImageBitmap() }.getOrNull()

    /** An app came or went: what is installed is looked at anew. */
    fun changed() { lastLook = null }

    /** Whether an app is installed. Null when Android does not say: it answers nothing at all, or the card the app is on is out. */
    fun present(context: Context, packageName: String): Boolean? {
        val packages = context.packageManager
        fun ask(name: String, how: Int): android.content.pm.ApplicationInfo? = try { packages.getApplicationInfo(name, how) } catch (_: android.content.pm.PackageManager.NameNotFoundException) { null }
        return try {
            if (ask(packageName, 0) != null) return true
            // This app is there: an Android that does not know that says nothing of any other.
            if (ask(context.packageName, 0) == null) return null
            val left = ask(packageName, android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES)
            if (left != null && left.flags and android.content.pm.ApplicationInfo.FLAG_EXTERNAL_STORAGE != 0) null else false
        } catch (_: Exception) { null }
    }

    /**
     * Gives every installed version of an emulator a row: the first one seen goes by the emulator's own
     * name, as it always did, and keeps it; each other one gets a name of its own. What was given to a
     * version is never moved to another.
     */
    private fun sortVersions(context: Context) {
        val packages = context.packageManager
        var first = holders; var beside = members
        for (family in families) {
            if (!shares(family.id)) continue
            val here = family.packages.filter { name -> runCatching { packages.getApplicationInfo(name, 0) }.isSuccess }
            if (here.isEmpty()) continue
            val holder = first[family.id] ?: here.first().also { first = first + (family.id to it) }
            for (name in here) if (name != holder && beside.none { it.family == family.id && it.packageName == name }) beside = beside + Member(family.id, name)
        }
        if (first != holders || beside !== members) { holders = first; members = beside; rebuild(); writeVersions(context) }
    }

    @Synchronized
    private fun look(context: Context): List<InstalledEmulator> {
        val packages = context.packageManager
        sortVersions(context)
        return known.mapNotNull { emulator ->
            emulator.packages.firstNotNullOfOrNull { name ->
                runCatching {
                    val info = packages.getApplicationInfo(name, 0)
                    InstalledEmulator(
                        emulator, name, packages.getApplicationLabel(info).toString().replace(Regex("\\s*\\((AArch64|ARM64|64-bit|32-bit)\\)", RegexOption.IGNORE_CASE), "").trim().ifEmpty { emulator.name }.also { labels[emulator.id] = it },
                        iconOf(context, info) { packages.getApplicationIcon(info) },
                    )
                }.getOrNull()
            }
        }.sortedBy { !synced(it.emulator.id) }
    }

    /**
     * An app's icon as a full square (PR-SCREEN-6), every one the same size. Android cuts an icon into the launcher's
     * circle, but gives its two layers whole, larger than what is shown: the middle two thirds is what it means to
     * be seen. An older icon has no layers and is set on a plain square of its own.
     */
    private fun squareIcon(icon: android.graphics.drawable.Drawable, side: Int = 192): android.graphics.Bitmap {
        val made = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(made)
        val layers = (icon as? android.graphics.drawable.AdaptiveIconDrawable)?.let { listOfNotNull(it.background, it.foreground) }.orEmpty()
        if (layers.isEmpty()) {
            canvas.drawColor(0xFF262626.toInt())
            val inset = side / 10
            canvas.drawBitmap(icon.toBitmap(side - inset * 2, side - inset * 2), inset.toFloat(), inset.toFloat(), null)
        }
        for (layer in layers) { layer.setBounds(-side / 4, -side / 4, side + side / 4, side + side / 4); layer.draw(canvas) }
        return made
    }

    /** Brings an emulator to the front, for the user to finish its own first-run setup. */
    fun open(context: Context, packageName: String) {
        runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /**
     * Turns the folder a user picked in Android's folder picker into a plain path, for folders on
     * shared storage or an SD card. Returns null for anything else, such as another app's own files.
     */
    fun pathOf(tree: Uri): String? {
        if (tree.authority != "com.android.externalstorage.documents") return null
        val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
        val volume = id.substringBefore(':')
        val rest = id.substringAfter(':', "")
        val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
        return if (rest.isEmpty()) root else "$root/$rest"
    }
}
