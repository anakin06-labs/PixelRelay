package io.github.anakin06labs.pixelrelay.app

import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import io.github.anakin06labs.pixelrelay.core.RowKind
import io.github.anakin06labs.pixelrelay.core.SaveRows
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.FileTree
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** One line of an emulator's page for something kept inside it: what, how many, the folder, and Change. */
@Composable
private fun KeptRow(name: String, count: Int?, path: String, note: String? = null, noteColour: Color = Px.Dim, action: String? = null, primary: Boolean = false, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                if (count != null) Text(count.toString(), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
            }
            if (path.isNotEmpty()) Text(path, style = TechText, color = Px.Ink)
            if (note != null) Text(note, color = noteColour, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        }
        if (action != null) PixelButton(action, onClick, primary = primary)
    }
}

// ------------------------------------------------------------------------- the one row for a folder

/** One emulator's saves folder, as a row shows it. */
class SaveLine(
    val found: InstalledEmulator, val kind: RowKind,
    /** The folder the user pointed at. Null until they have. */
    val place: String?,
    val count: Int,
)

fun Engine.saveLine(context: android.content.Context, snapshot: Snapshot, found: InstalledEmulator): SaveLine {
    val facts = factsOf(context, found)
    val kind = SaveRows.row(facts)
    return SaveLine(found, kind, given(found.emulator.id), if (kind == RowKind.READY) savesFound(this, snapshot, found) else 0)
}

/**
 * A folder as it is said on a line of a list: short enough to read at a glance, from the top of the
 * storage it is on. One inside an emulator's own app storage is said from that storage down.
 */
fun shortPlace(path: String): String = when {
    "/Android/data/" in path -> (if (path.startsWith("/storage/emulated/0/")) "App storage" else "SD card app storage") +
        path.substringAfter("/Android/data/").substringAfter('/', "").let { if (it.isEmpty()) "" else "/$it" }.removePrefix("/files")
    path.startsWith("/storage/emulated/0/") -> path.removePrefix("/storage/emulated/0/")
    path.startsWith("/storage/") -> "SD card/" + path.removePrefix("/storage/").substringAfter('/', "")
    else -> path
}

/**
 * One row for one folder the app needs: what it is, where it is, and its button. The same row wherever
 * a folder is shown. Three things only can be true of a folder, and each looks one way: not given (plain
 * words, a quiet button); given (the folder and what is in it); given and in the way (the yellow mark,
 * what is wrong, and the one button that settles it in the accent).
 */
@Composable
fun PlaceRow(name: String, icon: ImageBitmap?, line: String, need: Boolean, button: String?, lit: Boolean = need, onClick: () -> Unit) {
    StageRow(
        name, line,
        lead = if (need || icon != null) ({ if (need) NeedMark(); icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(34.dp)) } }) else null,
        lineColour = if (lit) Px.Need else Px.Dim,
    ) { if (button != null) PixelButton(button, onClick, Modifier.place("row:$name"), primary = need, compact = true) }
}

/**
 * An emulator's saves folder. It is pointed at in this app's own browser, the one place for every
 * emulator. Pointing at it is what adds the emulator.
 */
@Composable
fun SavesFolderRow(engine: Engine, line: SaveLine, name: String, icon: Boolean, open: (String) -> Unit, changed: () -> Unit) {
    val id = line.found.emulator.id
    val context = LocalContext.current
    // RetroArch's folder is the one in its own settings (FIND-2): when that cannot be used it is said here, and there is nothing to choose.
    val held = id == Engine.RETROARCH && line.place != null && engine.retroArchHeld != null
    val followed = id == Engine.RETROARCH && engine.followed(states = false)
    if (held) return PlaceRow(name, if (icon) line.found.icon else null, engine.retroArchWants?.let { shortPlace(it) + " · cannot be reached" } ?: "RetroArch's settings cannot be read", true, null) {}
    // Opened without a new save: the two facts, beside the folder they are about and the button that changes it. Lit once it is flagged (FIND-7).
    val use = engine.useOf(id)
    val unseen = line.kind == RowKind.READY && use.noNewSave
    // Its saves were found in more than one folder (FIND-1): the app does not choose. The folders are shown, the ones with saves first.
    val several = if (line.kind == RowKind.READY) engine.severalPlaces(id) else emptyList()
    if (several.isNotEmpty()) return PlaceRow(name, if (icon) line.found.icon else null, "Saves are in ${several.size} folders", true, "Choose") { open("browse:$id") }
    val looking = line.kind == RowKind.READY && line.count == 0 && engine.looking(id)
    PlaceRow(
        name, if (icon) line.found.icon else null,
        when (line.kind) {
            RowKind.PICK -> "Not added"
            RowKind.NEEDS_PICK -> (line.place?.let(::shortPlace)?.plus(" · ") ?: "") + "cannot be reached"
            RowKind.NEEDS_UNLOCK -> "Locked by Android"
            RowKind.NEEDS_SERVER -> "No server connected"
            RowKind.LOCKED -> "Locked by Android"
            RowKind.SOON -> "Soon"
            RowKind.READY -> listOfNotNull(line.place?.let(::shortPlace), if (line.count == 1) "1 save" else if (line.count > 1) "${line.count} saves" else if (looking) "no saves found" else null).joinToString(" · ") + if (unseen) "\nOpened ${ago(use.openedAt)}. " + lastSave(use) else ""
        },
        line.kind.needsUser, line.kind.button.takeUnless { followed && (line.kind == RowKind.READY || line.kind == RowKind.NEEDS_PICK) },
        lit = line.kind.needsUser || (unseen && use.flagged),
    ) {
        when (line.kind) {
            RowKind.NEEDS_UNLOCK, RowKind.LOCKED -> open("unlock:$id")
            RowKind.NEEDS_SERVER -> open("server:")
            // One that keeps its saves in its own app storage is added without asking where (FIND-1): the app looks through it.
            RowKind.PICK -> if (engine.keepsInAppStorage(id) && ProtectedAccess.paired(context)) kotlin.concurrent.thread { engine.addByLooking(line.found); runCatching { engine.sync() }; changed() } else open("browse:$id")
            else -> open("browse:$id")
        }
    }
}

/** When the last save was, as a fact and no more. */
fun lastSave(use: Use): String = if (use.savedAt <= 0) "No save yet." else "Last save: ${savedLong(use.savedAt)}."

/** What Disko says on an emulator's page when nothing there needs the user: how its saves stand, from the same facts as its card (SCREEN-2). */
internal fun standing(tile: Engine.Tile?, use: Use): Pair<Mood, String> = when (tile?.mark) {
    Engine.Mark.NEEDS -> Mood.ALERT to "Some of its games need you."
    Engine.Mark.GOING -> Mood.HAPPY to "Its saves are on their way."
    Engine.Mark.OFF -> Mood.HAPPY to "Some of its games are not on your server."
    Engine.Mark.SYNCED -> Mood.HAPPY to tile.words + "."
    null -> if (tile?.words == Engine.OUT_OF_REACH) Mood.ALERT to "I can't get to where it saves." else if (tile?.words == Engine.NOT_SYNCED) Mood.ALERT to "Its saves gave me trouble. I'll try again." else Mood.HAPPY to lastSave(use)
}

/** An emulator's save states folder: the same row, for the second folder an emulator has (STATE-1, STATE-2). */
@Composable
fun StatesFolderRow(engine: Engine, name: String, icon: ImageBitmap?, open: (String) -> Unit, id: String = Engine.RETROARCH) {
    val states = engine.statesFolderOf(id)
    // Pointed at in the same browser as the saves folder.
    PlaceRow(name, icon, states?.let(::shortPlace) ?: "Not added", false, if (states == null) "Add" else if (id == Engine.RETROARCH && engine.followed(states = true)) null else "Change") { open("browse:$id/states") }
}

/** True for an emulator whose save states the app syncs. */
fun hasStates(id: String): Boolean = id == Engine.RETROARCH || StateLines.of(id) != null

/**
 * What the app looks after for one emulator, and where. The same rows for every emulator, in the
 * same order: its saves; its save states, where the app syncs them; and, in a card of their own,
 * any system that keeps its own folders inside this emulator. Reached from setup's Link step and,
 * afterwards, from the emulator's own page.
 */
@Composable
fun EmulatorLinkPage(engine: Engine, id: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val found = remember(id) { Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    val name = found?.label ?: Emulators.nameOf(id)
    val snapshot by engine.snapshot.collectAsState()
    val stateStatuses by engine.states.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_500); tick++ } }
    val unlocked = remember(tick) { ProtectedAccess.paired(context) }
    val link = remember(tick, snapshot) { found?.let { engine.linkOf(context, it) } ?: Link.NOT_YET }
    val want = found?.let { wantOf(link, it) }

    val held = remember(tick, snapshot) { id == Engine.RETROARCH && engine.chosen(id) && engine.retroArchHeld != null }
    val use = remember(tick, snapshot) { engine.useOf(id) }
    val follows = remember(tick, snapshot) { id == Engine.RETROARCH && engine.followed(states = false) }
    LaunchedEffect(use.flagged) { if (use.flagged) engine.useSeen(id) }
    // Waiting for its first save (FIND-1): nothing is wrong and nothing is asked. Pointing at a place is only the way out (FIND-1).
    val waiting = remember(tick, snapshot) { engine.waiting(id) }
    val locked = remember(tick, snapshot) { engine.needsUnlock(id) }
    // The same facts as its card, so the two never disagree (SCREEN-2).
    val tile by produceState<Engine.Tile?>(null, tick, snapshot) { value = withContext(Dispatchers.IO) { runCatching { engine.tiles(listOfNotNull(found)).firstOrNull { it.id == id } }.getOrNull() } }
    val (mood, say) = when {
        held -> Mood.ALERT to if (engine.retroArchWants != null) "I can't get to where it saves." else "I can't read its settings. Open it once for me."
        engine.skipped(id) -> Mood.ASLEEP to "It's off. I'm not looking after it."
        locked -> Mood.ALERT to "Android locks its saves. Unlock once, and I can get to them."
        waiting -> Mood.HAPPY to "Save once in it, and I'll find its saves."
        want != null -> Mood.ALERT to "This one needs you."
        use.flagged -> Mood.ALERT to "I saw no new save. If you did save, check your save folder."
        // Once is not a flag, and not "all good" either: what was last seen.
        use.noNewSave -> Mood.HAPPY to lastSave(use)
        // Not allowed to see what is opened, it cannot say that all is well: only what it saw last.
        !use.known && !follows && engine.chosen(id) -> Mood.HAPPY to lastSave(use)
        else -> standing(tile, use)
    }
    StagePage(
        mood, say, if (want != null || held) Prop.DRAWER else Prop.DRAWER_OPEN, "$name settings",
        if (held) "Not syncing" else if (engine.skipped(id)) "" else if (locked) "Waiting for Unlock" else if (waiting) "Waiting for a first save" else if (want != null) "Not syncing" else "",
        icon = found?.icon, back = back,
        footer = {},
    ) {
        // An emulator is turned off, and on again, here on its own page (FIND-6). Its folder and its saves are left as they are.
        var on by remember(id, tick) { mutableStateOf(!engine.skipped(id)) }
        if (found != null && Emulators.synced(id)) SettingGroup("") {
            SettingLine(PxIcon.Sync, "Sync", if (id == Engine.RETROARCH || StateLines.of(id) != null) "Saves and save states" else "Saves", null, if (on) "On" else "Off") { on = !on; if (on) engine.turnOn(id, name) else engine.remove(id, name); tick++ }
        }
        if (!on) return@StagePage
        StageCard(Modifier.fillMaxWidth()) {
            // Worked out off the screen's own thread: it means looking at folders.
            val line by produceState<SaveLine?>(null, tick, snapshot) { value = withContext(Dispatchers.IO) { found?.let { engine.saveLine(context, snapshot, it) } } }
            val shown = line
            if (found == null) StageRow("Saves folder", "This emulator is not supported.")
            else if (shown == null) StageRow("Saves folder", "")
            else {
                SavesFolderRow(engine, shown, "Saves folder", false, open) { tick++ }
                if (hasStates(id) && shown.place != null) { StageRule(); StatesFolderRow(engine, "Save states folder", null, open, id) }
            }
        }
        // Systems that keep their own folders inside this emulator: each is its own thing, counted on its own.
        val inside = remember(tick / 4, id) {
            if (id != Engine.RETROARCH) emptyList()
            else SaveSources.under(Engine.RETROARCH).mapNotNull { core -> (engine.treeOf(core) as? FileTree)?.path?.takeIf { File(it).isDirectory }?.let { core to it } }
        }
        if (inside.isNotEmpty()) {
            StageLabel("Other folders")
            PixelCard(Modifier.fillMaxWidth()) {
                inside.forEachIndexed { index, (core, path) ->
                    if (index > 0) StageRule()
                    // Inside RetroArch's saves folder, where the core itself put it: there is nothing to point at.
                    KeptRow((core.label ?: core.id) + " saves", snapshot.statuses.count { it.source == core.id && it.path != null }, shortPlace(path))
                }
            }
        }
        if (engine.appStorage(id) && unlocked) PixelCard(Modifier.fillMaxWidth()) {
            StageRow("Unlock", "Unlocked on this handheld.") { PixelButton("Manage", { open("unlock:$id") }, primary = false) }
        }
        // Saves whose game is nowhere, on this device or on the server. They are not games, so they are listed
        // here, with the folders, and nowhere else. They are left exactly as they are.
        val entries = rememberEntries(engine)
        val orphans by produceState(emptyList<Game>(), entries) { value = withContext(Dispatchers.IO) { engine.games(entries, id, playedOnly = true).filter { it.orphan }.sortedBy { it.title.lowercase() } } }
        if (orphans.isNotEmpty()) {
            var listed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            SettingGroup("") { SettingLine(PxIcon.Save, "Saves without a game", orphans.size.toString(), null, if (listed) "Hide" else "Open") { listed = !listed } }
            if (listed) PixelCard(Modifier.fillMaxWidth()) {
                // In handfuls a controller can step through, so the end of a long list can be reached.
                for (some in orphans.flatMap { orphan -> orphan.saves.map { (save, _) -> save.status?.path ?: orphan.title } }.chunked(6)) Column(Modifier.fillMaxWidth().reachable()) {
                    for (path in some) Text(path, style = TechText, color = Px.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- the app's own browser

/**
 * One folder as the browser read it: the folders in it, and every file below it, as paths from it.
 * [whole] is false for a folder too large to read through in a moment: nothing is counted in it then,
 * because a count of part of a folder would be a wrong number.
 */
private class Listing(
    val folders: List<String>, val files: List<String>, val whole: Boolean = true,
    /** For a folder too large to read whole: the files below each folder in it, read one folder at a time. Null for one that is itself too large. */
    val parts: Map<String, List<String>?>? = null,
) {
    /** Every file below one of the folders in this one, or null when that cannot be told. */
    fun below(folder: String): List<String>? =
        if (whole) files.filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") } else parts?.get(folder)
}

/** The most files the browser reads through below one folder. */
private const val LIMIT = 30_000

/** A place the browser starts from: an emulator's own app storage, or a whole storage of the device's. */
private class Top(val title: String, val root: String, val whole: Boolean)

/**
 * Where the user points at an emulator's saves folder: the one place, for every emulator. It opens the
 * device's ordinary storage always and, once the device is unlocked, the emulator's own app storage,
 * which Android's folder picker cannot open for any app. The folder the user stands in is the one taken, exactly as it is.
 * Beside each folder is how many saves the app finds in it by the emulator's layout, so the right one is
 * plain to see. The same page for every emulator.
 */
@Composable
fun BrowsePage(engine: Engine, which: String, back: () -> Unit) {
    // "retroarch" for an emulator's saves folder; "retroarch/states" for the second folder an emulator has.
    val id = which.substringBefore('/')
    val states = which.substringAfter('/', "") == "states"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val found = remember(id) { Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    val name = found?.label ?: Emulators.nameOf(id)
    // The emulator's own line of saves. One with plain save files, each named after its game, has none described.
    val source = remember(id) { SaveSources.of(id) }
    val card = id in Engine.CARD_EMULATORS

    // Everything in a folder, wherever it is: through the unlock inside app storage, as plain files anywhere else.
    fun read(folder: String): Listing? =
        if (engine.locked(folder)) ProtectedAccess.withDevice(context) { adb ->
            val at = ProtectedAccess.quoted(folder)
            Listing(
                adb.shell("find $at -mindepth 1 -maxdepth 1 -type d 2>/dev/null").output.lines().filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }.sortedBy { it.lowercase() },
                adb.shell("find $at -type f 2>/dev/null | head -n ${LIMIT + 1}").output.lines().filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") },
            ).let { all -> if (all.files.size <= LIMIT) all else Listing(all.folders, all.files.take(LIMIT), whole = false, parts = emptyMap()) }
        } else File(folder).takeIf { it.isDirectory }?.let { top ->
            // Far enough down for any emulator's layout, and no further than can be read in a moment.
            // Other apps' own storage cannot be opened as files; everything else in the storage can.
            fun shut(it: File) = it.parentFile?.name == "Android" && it.name in setOf("data", "obb") && Storage.roots().any { root -> root == it.parentFile?.parentFile }
            fun under(from: File, depth: Int) = from.walkTopDown().maxDepth(depth).onEnter { !shut(it) }
                .filter { it.isFile }.take(LIMIT + 1).map { it.relativeTo(from).invariantSeparatorsPath }.toList()
            val folders = top.listFiles().orEmpty().filter { it.isDirectory && !shut(it) }.map { it.name }.sortedBy { it.lowercase() }
            val files = under(top, io.github.anakin06labs.pixelrelay.core.SavePlaces.DEEPEST)
            if (files.size <= LIMIT) Listing(folders, files)
            // Too much to read as one: each folder in it is read by itself, so the small ones are still counted.
            else Listing(folders, files.take(LIMIT), whole = false, parts = folders.associateWith { name -> under(File(top, name), io.github.anakin06labs.pixelrelay.core.SavePlaces.DEEPEST - 1).takeIf { it.size <= LIMIT } })
        }

    var tops by remember { mutableStateOf<List<Top>?>(null) }
    // The folder the user is standing in. Null at the top, where each place is listed.
    var at by remember { mutableStateOf<String?>(null) }
    var here by remember { mutableStateOf<Listing?>(null) }
    var failed by remember { mutableStateOf(false) }
    // The device is unlocked, yet the emulator's app storage could not be opened just now: said, not left out in silence.
    var appShut by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        tops = withContext(Dispatchers.IO) {
            val pkg = found?.packageName.orEmpty()
            // The emulator's own storage on this device and on each card that has anything in it, opened at the one
            // folder Android gives an app for its files.
            val asked = if (pkg.isEmpty() || !ProtectedAccess.paired(context)) emptyList<String>() else runCatching {
                ProtectedAccess.withDevice(context) { adb ->
                    adb.shell("for r in /storage/emulated/0 /storage/*; do d=\"\$r\"/Android/data/${ProtectedAccess.quoted(pkg)}; [ -d \"\$d\"/files ] && d=\"\$d\"/files; [ -d \"\$d\" ] && [ -n \"\$(ls -A \"\$d\" 2>/dev/null)\" ] && echo \"\$d\"; done 2>/dev/null").output.lines().filter { it.startsWith("/storage/") }.distinct()
                }
            }.getOrNull().also { appShut = it == null }.orEmpty()
            val app = asked.map { Top(if (it.startsWith("/storage/emulated/0/")) "App storage on this device" else "App storage on the SD card", it, whole = false) }
            val home = android.os.Environment.getExternalStorageDirectory().path
            val plain = Storage.roots().filter { it.isDirectory }.map { Top(if (it.path == home) "This device" else "SD card", it.path, whole = true) }
            // The place an emulator keeps its saves when left as it comes is listed first.
            if (engine.keepsInAppStorage(id)) app + plain else plain + app
        }
        // RetroArch says itself where it saves: the page opens there, and Use is all there is to press.
        if (id == Engine.RETROARCH) withContext(Dispatchers.IO) { runCatching { engine.retroArchFolder(states) }.getOrNull() }
            ?.takeIf { said -> at == null && tops.orEmpty().any { said.startsWith(it.root + "/") } }?.let { at = it }
    }
    LaunchedEffect(at) {
        here = null; failed = false
        val now = at ?: return@LaunchedEffect
        val listing = withContext(Dispatchers.IO) { runCatching { read(now) }.getOrNull() }
        if (at == now) { if (listing == null) failed = true else here = listing }
    }

    // How many saves a folder holds, by the emulator's own layout, given every file below it.
    fun savesIn(below: Collection<String>): Int = when {
        states -> StateLines.of(id)?.kind.let { kind -> below.count { path -> (if (kind == null) io.github.anakin06labs.pixelrelay.core.StateScanner.parse(path.substringAfterLast('/')) else kind.parse(kind.sentAs(path))) != null } }
        card -> below.count { '/' !in it && it.endsWith(".ps2", ignoreCase = true) }
        source != null -> source.count(below)
        // A game's save is counted once, however many cores have a copy of it in a folder of their own.
        else -> below.filter { path -> SaveScanner.SAVE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) } }.map { it.substringAfterLast('/').substringBeforeLast('.').lowercase() }.distinct().size
    }
    fun saves(below: List<String>): Int = savesIn(below)
    // A rule that takes any name at all for a game's cannot lead anywhere: for it a folder says only what is in itself.
    val leads = card || (!states && source != null && source.keyOf("any folder/any file") == null)
    fun savesWithin(below: List<String>): Int = if (leads) io.github.anakin06labs.pixelrelay.core.SavePlaces.within(below) { savesIn(it) } else savesIn(below)
    val unit = if (states) "save state" else if (card) "memory card" else "save"
    fun said(count: Int, files: Int, whole: Boolean = true): String = when {
        !whole -> ""
        count == 1 -> "1 $unit"
        count > 1 -> "$count ${unit}s"
        files == 0 -> "empty"
        files == 1 -> "1 file"
        else -> "$files files"
    }
    val hereCount = remember(here) { here?.takeIf { it.whole }?.let { saves(it.files) } ?: 0 }
    // A whole storage is where to start looking, not a saves folder.
    val atTop = tops.orEmpty().any { it.root == at && it.whole }
    // The folder just come out of, so going back up stands on it again.
    var left by remember { mutableStateOf<String?>(null) }
    val up = {
        val now = at
        left = now
        if (now == null) back()
        // Up one folder; from a place's own top, back to the list of places.
        else at = now.takeIf { stood -> tops.orEmpty().none { it.root == stood } }?.substringBeforeLast('/')
            ?.takeIf { parent -> tops.orEmpty().any { parent == it.root || parent.startsWith(it.root + "/") } }
    }
    androidx.activity.compose.BackHandler(enabled = at != null) { up() }
    val (mood, say) = when {
        failed -> Mood.ASLEEP to "I can't get in right now."
        tops == null || (at != null && here == null) -> Mood.WORKING to "Opening it."
        at == null || atTop -> Mood.ALERT to "Show me where."
        hereCount > 0 -> Mood.HAPPY to said(hereCount, 0).replaceFirstChar { it.uppercase() } + " here."
        else -> Mood.ALERT to "Nothing here yet."
    }
    StagePage(
        mood, say, if (hereCount > 0) Prop.DRAWER_OPEN else Prop.DRAWER, name, if (states) "Select the save states folder" else "Select the saves folder", icon = found?.icon,
        // Where the user is: the way walked, one step for each folder, the last step marked. It stays put while the folders scroll.
        pinned = {
            val stood = at
            val top = stood?.let { now -> tops.orEmpty().filter { now == it.root || now.startsWith(it.root + "/") }.maxByOrNull { it.root.length } }
            if (stood != null && top != null) {
                val walked = stood.removePrefix(top.root).split('/').filter { it.isNotEmpty() }
                Crumbs(listOf(top.title) + walked) { step -> at = (listOf(top.root) + walked.take(step)).joinToString("/") }
            }
        },
        back = up,
        footer = {
            // An emulator's states folder is its to have or not (STATE-2): one that was added can be taken away again, here.
            if (states && id != Engine.RETROARCH && engine.statesFolderOf(id) != null) PixelButton("Remove", { engine.giveStatesOf(id, null); back() }, primary = false)
            PixelButton("Select", {
                val folder = at ?: return@PixelButton
                if (states) engine.giveStatesOf(id, folder)
                else { engine.give(id, folder, name); scope.launch(Dispatchers.IO) { runCatching { engine.sync() } } }
                back()
            }, enabled = at != null && here != null && !atTop, icon = PxIcon.Check, iconAfter = true)
        },
    ) {
        // The folders in a folder: those that hold saves first, so the one to pick is the first one seen.
        val rows: @Composable (String, Listing) -> Unit = { root, listing ->
            StageCard(Modifier.fillMaxWidth()) {
                val folderMark: @Composable () -> Unit = { PixelIcon(PxIcon.Folder, 20.dp, Px.Dim) }
                val counted = listing.folders.map { it to listing.below(it) }.map { (folder, files) -> Triple(folder, files?.let(::savesWithin) ?: 0, files?.size) }.sortedByDescending { it.second }
                if (counted.isEmpty()) StageRow("No folders", "")
                val first = counted.firstOrNull { "$root/${it.first}" == left }?.first ?: counted.firstOrNull()?.first
                counted.forEachIndexed { index, (folder, count, files) ->
                    if (index > 0) StageRule()
                    StageRow(folder, said(count, files ?: 0, files != null), lead = folderMark, lineColour = if (count > 0) Px.Ink else Px.Dim) { PixelButton("Open", { at = "$root/$folder" }, primary = false, compact = true, autoFocus = root.takeIf { folder == first }) }
                }
            }
        }
        val stood = at
        val listing = here
        val places = tops
        when {
            failed -> StageCard(Modifier.fillMaxWidth()) { StageRow("Cannot be reached", if (stood != null && engine.locked(stood)) "Connect to Wi-Fi once, then try again" else "The folder no longer exists.") }
            places == null || (stood != null && listing == null) -> StageCard(Modifier.fillMaxWidth()) { StageRow("Loading", "") }
            stood == null -> StageCard(Modifier.fillMaxWidth()) {
                places.forEachIndexed { index, top ->
                    if (index > 0) StageRule()
                    StageRow(top.title, "") { PixelButton("Open", { at = top.root }, primary = false, compact = true, autoFocus = top.root.takeIf { it == (places.firstOrNull { place -> place.root == left } ?: places.first()).root }) }
                }
                if (appShut) { StageRule(); StageRow("App storage", "Connect to Wi-Fi once, then try again") }
            }
            else -> {
                // The folder stood in, set apart from the folders in it, which sit below it and a step to the right.
                if (!atTop) Column(
                    Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.PanelHi, border = Px.Ink).padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    StageRow(stood.substringAfterLast('/'), said(hereCount, listing!!.files.size, listing.whole), lead = { PixelIcon(PxIcon.Folder, 24.dp, Px.Ink) }, lineColour = if (hereCount > 0) Px.Ink else Px.Dim)
                }
                if (listing!!.folders.isNotEmpty() || atTop) {
                    if (atTop) rows(stood, listing)
                    else {
                        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            androidx.compose.foundation.layout.Box(Modifier.padding(start = 10.dp, bottom = 8.dp).width(3.dp).fillMaxHeight().drawBehind { drawRect(Px.Dim.copy(alpha = 0.6f)) })
                            Column(Modifier.weight(1f)) { rows(stood, listing) }
                        }
                    }
                }
            }
        }
    }
}

/** The way walked into a place, as steps: each can be gone back to, and the last, where the user stands, is filled in. */
@Composable
private fun Crumbs(steps: List<String>, go: (Int) -> Unit) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    LaunchedEffect(steps.size) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        steps.forEachIndexed { index, step ->
            val last = index == steps.lastIndex
            if (index > 0) PixelIcon(PxIcon.Right, 10.dp, Px.Dim)
            Text(
                step, color = if (last) Px.Edge else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1,
                modifier = (if (last) Modifier.pixelPanel(Px.Ink, shadow = false, borderWidth = 2.dp) else Modifier.clickable { go(index) }).padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

/** The folders games are read from. More than one can be linked: another card, or one emulator's own folder. */
@Composable
fun FoldersScreen(engine: Engine, back: () -> Unit, step: Int? = null, of: Int = SETUP_STEPS, backButton: (@Composable () -> Unit)? = null, next: (() -> Unit)? = null) {
    val library by engine.library.flow.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    // A place Android offers that is not a folder on this device or its card (a cloud drive) cannot be read as files: said, not dropped.
    var refused by remember { mutableStateOf(false) }
    var uncreated by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { val path = Emulators.pathOf(uri); refused = path == null; path?.let { engine.library.addFolder(it); tick++ } }
    }
    val roots = remember(tick, library.games) { engine.library.romsRoots }
    val games = library.games.count { it.here }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Looking for games folders again is always one button away: a folder removed by mistake, a card put in since.
    var scanning by remember { mutableStateOf(false) }
    // Whether the last look found anything different. Null until the user has looked.
    var changed by remember { mutableStateOf<Boolean?>(null) }
    val scan: () -> Unit = {
        scope.launch {
            scanning = true
            changed = withContext(Dispatchers.IO) { engine.library.scanFolders() }
            scanning = false
            tick++
        }
    }
    val (mood, say) = when {
        refused -> Mood.ALERT to "I can't read that one. Try another folder."
        scanning -> Mood.WORKING to "Looking for your games."
        library.loading && roots.isNotEmpty() -> Mood.WORKING to "Reading your games."
        roots.isEmpty() && uncreated -> Mood.ALERT to "I can't make a folder there. Try another place."
        roots.isEmpty() -> Mood.ALERT to "I found no games. Show me the folder, or make a new one."
        changed == false -> Mood.HAPPY to "Nothing new. " + (if (games == 1) "1 game." else "$games games.")
        changed == true -> Mood.HAPPY to "Updated. " + (if (games == 1) "1 game." else "$games games.")
        else -> Mood.HAPPY to (if (games == 1) "1 game." else "$games games.")
    }
    StagePage(
        mood, say, if (roots.isEmpty()) Prop.DRAWER else Prop.DRAWER_OPEN, "Games folders", "",
        step = step, of = of, back = back.takeIf { backButton == null },
        footer = {
            backButton?.invoke()
            if (next != null) PixelButton("Next", next, enabled = roots.isNotEmpty(), icon = PxIcon.Right, iconAfter = true, autoFocus = roots.isNotEmpty())
        },
    ) {
        if (roots.isNotEmpty()) PixelCard(Modifier.fillMaxWidth()) {
            roots.forEachIndexed { index, root ->
                if (index > 0) StageRule()
                val count = library.games.count { it.local?.path?.startsWith(root.path + "/") == true }
                KeptRow(shortPlace(root.path), null, "", if (count > 0) (if (count == 1) "1 game" else "%,d games".format(count)) else if (count == 0 && !scanning && library.read && !library.loading) "No games found" else null, if (count > 0) Px.Dim else Px.Need, "Remove") { engine.library.removeFolder(root.path); tick++ }
            }
        }
        // A device with no games yet: a new folder, on the storage of their choice (GAME-1).
        else {
            val places = remember(tick) { engine.library.newFolders().map { it to (it.parentFile?.usableSpace ?: 0L) }.filter { it.second > 0 } }
            StageLabel("New folder")
            StageCard(Modifier.fillMaxWidth()) {
                places.forEachIndexed { index, (folder, free) ->
                    if (index > 0) StageRule()
                    StageRow(if (folder.parentFile == android.os.Environment.getExternalStorageDirectory()) "Internal storage" else "SD card", "ROMs · " + size(free) + " free") {
                        PixelButton("Create", { uncreated = !engine.library.createFolder(folder); tick++ }, primary = false, enabled = !scanning)
                    }
                }
            }
        }
        // The bar keeps its room whether or not it shows, so the buttons under it never move.
        Row(Modifier.fillMaxWidth().height(26.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (scanning || (library.loading && roots.isNotEmpty())) {
                MascotBar(null, 96.dp)
                Text(if (scanning) "Searching this device's storage" else "Reading games folders", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
            } else changed?.takeIf { roots.isNotEmpty() }?.let { different ->
                // What Scan found is on the page itself, where the button was pressed (DISKO-3, GAME-1).
                Text(if (different) "Updated" else "Nothing new", color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PixelButton("Scan", scan, primary = roots.isEmpty(), enabled = !scanning, icon = PxIcon.Search, autoFocus = if (next != null && roots.isEmpty()) Unit else null)
            PixelButton("Add", { picker.launch(null) }, primary = false, icon = PxIcon.Folder)
        }
    }
}
