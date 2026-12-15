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
 * read from the project's own pages now and then, so a fork under a new name is recognised without a new
 * version of the app. How an emulator keeps its saves is never in the list: that is in [SaveSources], and
 * is only ever added after it has been checked with a real save.
 */
object Emulators {
    private const val LIST = "https://raw.githubusercontent.com/anakin06-labs/PixelRelay/main/android/app/src/main/resources/emulators.json"
    private const val KEPT = "emulators.json"
    private val ID = Regex("[a-z0-9-]{1,24}")
    private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+){1,9}")

    private val builtIn: List<KnownEmulator> = parse(Emulators::class.java.getResourceAsStream("/emulators.json")!!.readBytes().decodeToString())!!.second

    @Volatile var known: List<KnownEmulator> = builtIn
        private set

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
     * emulators to recognise. It cannot take away or rename what the app came with.
     */
    private fun merged(newer: List<KnownEmulator>): List<KnownEmulator> {
        val extra = newer.associateBy { it.id }
        return builtIn.map { mine -> KnownEmulator(mine.id, mine.name, (mine.packages + extra[mine.id]?.packages.orEmpty()).distinct(), mine.systems, mine.plays) } +
            newer.filter { entry -> builtIn.none { it.id == entry.id } }
    }

    /** Uses the list kept from the last look, when there is one. */
    fun load(context: Context) {
        runCatching { File(context.filesDir, KEPT).takeIf { it.isFile }?.readText()?.let(::parse) }.getOrNull()?.let { known = merged(it.second) }
    }

    /** Looks for a newer list, at most once a day. Nothing about this device is sent: it is one plain download. */
    fun refresh(context: Context, store: Store) {
        if (store.flag("listOff") || System.currentTimeMillis() - (store.text("listAt")?.toLongOrNull() ?: 0) < 24 * 3_600_000L) return
        store.setText("listAt", System.currentTimeMillis().toString())
        runCatching {
            val link = java.net.URL(LIST).openConnection() as java.net.HttpURLConnection
            link.connectTimeout = 10_000; link.readTimeout = 10_000; link.instanceFollowRedirects = false
            try {
                if (link.responseCode != 200) return
                val text = link.inputStream.use { it.readNBytes(200_001) }.decodeToString()
                val read = parse(text) ?: return
                File(context.filesDir, KEPT).writeText(text)
                known = merged(read.second)
            } finally { link.disconnect() }
        }
    }

    /** True for an emulator whose saves this version of the app syncs. Every other one it recognises waits. */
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

    private val looking = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun look(context: Context): List<InstalledEmulator> {
        val packages = context.packageManager
        return known.mapNotNull { emulator ->
            emulator.packages.firstNotNullOfOrNull { name ->
                runCatching {
                    val info = packages.getApplicationInfo(name, 0)
                    InstalledEmulator(
                        emulator, name, packages.getApplicationLabel(info).toString().trim().ifEmpty { emulator.name }.also { labels[emulator.id] = it },
                        runCatching { packages.getApplicationIcon(info).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                    )
                }.getOrNull()
            }
        }.sortedBy { !synced(it.emulator.id) }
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

/** An emulator's tile: its own icon, its name, a state tag, and whatever the caller puts underneath. */
@Composable
fun EmulatorTile(
    installed: InstalledEmulator?,
    name: String,
    systems: String,
    tag: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    PixelCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon = installed?.icon
            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(40.dp))
            else Box(Modifier.size(40.dp).pixelPanel(Px.PanelHi, shadow = false), contentAlignment = Alignment.Center) {
                PixelIcon(PxIcon.Question, 20.dp, Px.Dim)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                Text(systems, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            tag()
        }
        content()
    }
}
