package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.RomFolders
import io.github.anakin06labs.pixelrelay.core.SavePlaces
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import io.github.anakin06labs.pixelrelay.core.StateScanner
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * The folder browser (PR-FIND-1, PR-STATE-2, PR-GAME-1): where the player points at a folder. It opens on the places to
 * start from; inside a folder it lists the folders there, each with what the app finds in it, and the bottom card is the
 * folder stood in, with "Select". Choosing a folder only tells the app where to look: nothing in a folder is moved or
 * deleted. What the page lists and what its card says is worked out here in plain Kotlin; the Composables only draw that.
 */
object FolderBrowser {
    /** The folder that is being chosen: what the right piece of the bar says, and how what is found in a folder is counted. */
    enum class What(val piece: String, val one: String, val many: String, val none: String) {
        SAVES("Saves folder", "save", "saves", "No saves here"),
        STATES("Save states folder", "save state", "save states", "No save states here"),
        GAMES("Games folder", "game", "games", "No games here"),
    }

    /** What the browser was opened for: an emulator's folder, or a games folder; [change] is the games folder a new one takes the place of. */
    data class Target(val emulator: String?, val what: What, val change: String? = null)

    /** Read from the page's own name: "ppsspp", "ppsspp/states", "@games" to add a games folder, "@games|/path" to change one. */
    fun target(which: String): Target = when {
        which.startsWith(GAMES) -> Target(null, What.GAMES, which.substringAfter('|', "").ifEmpty { null })
        which.substringAfter('/', "") == "states" -> Target(which.substringBefore('/'), What.STATES)
        else -> Target(which.substringBefore('/'), What.SAVES)
    }

    private const val GAMES = "@games"
    /** What the browser is called while a games folder is added. */
    const val ADD = "Add folder"

    /** The page that chooses a games folder: one more, or one in the place of [change]. */
    fun gamesRoute(change: String? = null): String = "browse|$GAMES" + if (change == null) "" else "|$change"

    /** The word a count is said in. It follows the emulator and the row the browser was opened from. */
    data class Word(val one: String, val many: String)

    fun word(what: What, cards: Boolean): Word = if (cards && what == What.SAVES) Word("memory card", "memory cards") else Word(what.one, what.many)

    /** "12 saves", "1 save state", "2,310 games". */
    fun counted(count: Int, word: Word): String = "%,d".format(java.util.Locale.US, count) + " " + if (count == 1) word.one else word.many

    /**
     * The right side of a folder's row: how many saves the app finds in it; for one in which it finds none, how many files
     * it holds, or "empty". Nothing for a folder too large to count: a count of a part of it would be a wrong number.
     */
    fun said(count: Int, files: Int?, word: Word): String = when {
        count > 0 -> counted(count, word)
        files == null -> ""
        files == 0 -> "empty"
        files == 1 -> "1 file"
        else -> "%,d files".format(java.util.Locale.US, files)
    }

    /** One folder in the folder stood in. [files] is null where they could not be counted. */
    data class Folder(val name: String, val count: Int, val files: Int? = null, /** False while it is still being counted: nothing is said of it then. */ val known: Boolean = true)

    /** Folders that hold saves come first; the others follow, dimmed. Among each the order is by name, A to Z. */
    fun order(folders: List<Folder>): List<Folder> = folders.sortedWith(compareBy<Folder>({ it.count == 0 }, { it.name.lowercase() }, { it.name }))

    /** Tests only: so long the counting takes, as in a large folder on a card. */
    @Volatile internal var slowForTest = 0L

    /** The folders before anything in them was counted: by name, A to Z. */
    fun uncounted(names: List<String>): List<Folder> = names.sortedWith(compareBy<String>({ it.lowercase() }, { it })).map { Folder(it, 0, known = false) }

    /** The folders once all are counted: in their order, or, when the player has [moved] among them, where they stand, so nothing slips away under the highlight. */
    fun settled(shown: List<Folder>, counted: List<Folder>, moved: Boolean): List<Folder> {
        if (!moved) return order(counted)
        val by = counted.associateBy { it.name }; val stood = shown.map { it.name }.toSet()
        return shown.mapNotNull { by[it.name] } + order(counted.filter { it.name !in stood })
    }

    /** A place to start from. [short] is how it begins a folder's path on the card. */
    enum class Spot(val title: String, val short: String, val icon: PxIcon, val app: Boolean) {
        DEVICE("This device", "This device", PxIcon.Handheld, false),
        SD("SD card", "SD card", PxIcon.Card, false),
        APP_DEVICE("App storage on this device", "App storage", PxIcon.LockOpen, true),
        APP_SD("App storage on the SD card", "SD card app storage", PxIcon.LockOpen, true),
    }

    data class Place(val spot: Spot, val root: String)

    /**
     * The places to start from. The place this emulator normally saves in is listed first ([appFirst] for one that keeps its
     * saves in its own app storage). A handheld that has no SD card has neither of the two places on it.
     */
    fun places(device: String?, cards: List<String>, appDevice: String?, appCards: List<String>, appFirst: Boolean): List<Place> {
        val all = listOfNotNull(device?.let { Place(Spot.DEVICE, it) }) + cards.map { Place(Spot.SD, it) } +
            listOfNotNull(appDevice?.let { Place(Spot.APP_DEVICE, it) }) + appCards.map { Place(Spot.APP_SD, it) }
        val first = all.firstOrNull { it.spot == if (appFirst) Spot.APP_DEVICE else Spot.DEVICE }
        return listOfNotNull(first) + all.filter { it !== first }
    }

    /** The place a folder is in. */
    fun placeOf(places: List<Place>, at: String): Place? = places.filter { at == it.root || at.startsWith(it.root + "/") }.maxByOrNull { it.root.length }

    /** One step of the way walked: its word, and the folder it leads to. */
    data class Step(val word: String, val path: String)

    /** The way walked to a folder: the place, then each folder gone into. The last step is the folder stood in. */
    fun way(places: List<Place>, at: String): List<Step> {
        val place = placeOf(places, at) ?: return emptyList()
        val walked = at.removePrefix(place.root).split('/').filter { it.isNotEmpty() }
        return listOf(Step(place.spot.title, place.root)) + walked.indices.map { Step(walked[it], (listOf(place.root) + walked.take(it + 1)).joinToString("/")) }
    }

    /** A folder's path as its card says it, such as "This device/PSP". */
    fun path(places: List<Place>, at: String): String {
        val place = placeOf(places, at) ?: return at
        return place.spot.short + at.removePrefix(place.root)
    }

    /** A folder's name on its card: its own, or the place's for the top of a place. */
    fun name(places: List<Place>, at: String): String = placeOf(places, at)?.takeIf { it.root == at }?.spot?.short ?: at.substringAfterLast('/')

    /** Where B leads from a folder: up one folder, and from the top of a place to the places (null). */
    fun up(places: List<Place>, at: String): String? = placeOf(places, at)?.takeIf { it.root != at }?.let { at.substringBeforeLast('/') }

    /** A whole storage is where to start looking, not a folder to take: "Select" is offered from the first folder inside it. */
    fun selectable(places: List<Place>, at: String): Boolean = placeOf(places, at)?.let { it.spot.app || it.root != at } == true

    /** What the folder stood in holds: [own] in the folder itself, [below] in it and in the folders below it. */
    data class Held(val own: Int, val below: Int)

    /**
     * What a folder holds, from every file below it (as paths from it) and the emulator's own way of counting. A way of
     * keeping saves that [leads] counts only in the folder that is laid out as the emulator lays it out, and below that by
     * the largest count of a folder further down; any other counts the files there are, and they are in this folder when
     * some of them lie directly in it.
     */
    fun held(files: List<String>, leads: Boolean, count: (Collection<String>) -> Int): Held =
        if (leads) count(files).let { own -> Held(own, if (own > 0) own else SavePlaces.within(files) { count(it) }) }
        else count(files).let { all -> Held(if (all > 0 && count(files.filter { '/' !in it }) > 0) all else 0, all) }

    /**
     * The bottom card inside a folder: the folder stood in. Its name and path, then the count with "in this folder" and the
     * tick when it holds them itself, or "in the folders below" with the folder mark, or that none are here. To press:
     * "Select", and beside it "Remove" for a folder that is in use and can be taken away.
     */
    fun card(name: String, path: String, what: What, word: Word, held: Held?, select: Boolean, remove: Boolean, counting: Boolean = false): BottomCards.Card {
        val (first, second, sign) = when {
            held == null -> Triple(if (counting) "Counting" else "", "", Sign.FOLDER)
            held.own > 0 -> Triple(counted(held.own, word), "in this folder", Sign.FOUND)
            held.below > 0 -> Triple(counted(held.below, word), "in the folders below", Sign.FOLDER)
            else -> Triple(what.none, "", Sign.FOLDER)
        }
        return BottomCards.Card(BottomCards.Kind.FOLDER, BottomCards.Picture.GAMES, name, path, sign, first, second, button = "Select".takeIf { select }, other = "Remove".takeIf { remove && select })
    }

    /** A place that cannot be opened: the place and the emulator, and what opens it. Nothing to press. */
    fun shut(emulator: String): BottomCards.Card =
        BottomCards.Card(BottomCards.Kind.FOLDER, BottomCards.Picture.GAMES, "App storage", emulator, Sign.NO_WIFI, "Cannot be opened", "Connect to Wi-Fi once")

    /** "Remove" stands beside "Select" in a folder that is in use: an added save states folder, or a games folder. Never for saves. */
    fun removable(target: Target, at: String, statesFolder: String?, gamesFolders: List<String>): Boolean = when (target.what) {
        What.SAVES -> false
        What.STATES -> target.emulator != Engine.RETROARCH && statesFolder == at
        What.GAMES -> gamesFolders.any { File(it) == File(at) }
    }
}

/** What the folder browser hands to the bottom card, which the frame draws: the card of the folder stood in, and what its buttons do. */
object FolderCards {
    var card by mutableStateOf<BottomCards.Card?>(null)
    @Volatile var select: (() -> Unit)? = null
    @Volatile var remove: (() -> Unit)? = null

    /** The button beside the card's own: down from the last row moves the highlight onto it. */
    val other = FocusRequester()

    private fun browsing(route: String) = route.substringBefore('|') == "browse"

    /** The card on show: inside a folder it is always the folder's, and the card of another matter waits for the page gone back to. */
    fun over(route: String, usual: BottomCards.Card?): BottomCards.Card? = if (browsing(route)) card ?: usual else usual

    /** In the browser, that this emulator's save folder is to be chosen is no other matter: its card is not shown there. */
    fun without(route: String, facts: BottomCards.Facts): BottomCards.Facts {
        if (!browsing(route)) return facts
        val emulator = FolderBrowser.target(route.substringAfter('|')).emulator ?: return facts
        return facts.copy(choose = facts.choose.filter { it.id != emulator })
    }
}

/**
 * One folder as the browser read it: the folders in it, and every file below it, as paths from it.
 * [whole] is false for a folder too large to read through in a moment: nothing is counted in it then.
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

/** How long a page stays as it is before it says that it is reading, in milliseconds: anything quicker would only flicker. */
internal const val SOON = 250L

/** A folder as the page shows it: the folders in it, in their order, and what the folder itself holds. */
private class Seen(val folders: List<FolderBrowser.Folder>, val held: FolderBrowser.Held?)

/**
 * The folder browser, drawn. The bar holds Disko, Back with the emulator's logo and name, and on the right the folder that
 * is being chosen. Under it the places to start from or, inside a folder, the way walked on a line that stays put and the
 * folders, which scroll under the floating pieces and under the bottom card.
 */
@Composable
fun BrowsePage(engine: Engine, which: String, /** Where Back leads, by name, outside the app's frame: in setup. */ from: String? = null, /** In setup: takes the folder that was selected, for the page Games folder. Not on the screen's own thread. */ pick: ((String) -> Unit)? = null, back: () -> Unit) {
    val target = remember(which) { FolderBrowser.target(which) }
    val id = target.emulator
    val states = target.what == FolderBrowser.What.STATES
    val context = LocalContext.current
    val found = remember(id) { if (id == null) null else Emulators.installed(context).firstOrNull { it.emulator.id == id } }
    val name = if (id == null) "" else found?.label ?: Emulators.nameOf(id)
    // The page the browser was opened from, by name: the emulator, or for a games folder Settings. Null for any other.
    val opener = if (id != null) shortTitle(name).takeIf { backToEmulator(id) } else from ?: "Settings".takeIf { LocalBeneath.current == "settings" }
    // The emulator's own line of saves. One with plain save files, each named after its game, has none described.
    val source = remember(id) { SaveSources.of(id) }
    val cards = id in Engine.CARD_EMULATORS
    val word = FolderBrowser.word(target.what, cards)

    // How many saves a folder holds, by the emulator's own layout, given every file below it.
    fun savesIn(below: Collection<String>): Int = when {
        states -> StateLines.of(id.orEmpty())?.kind.let { kind -> below.count { path -> (if (kind == null) StateScanner.parse(path.substringAfterLast('/')) else kind.parse(kind.sentAs(path))) != null } }
        cards -> below.count { '/' !in it && it.endsWith(".ps2", ignoreCase = true) }
        source != null -> source.count(below)
        // A game's save is counted once, however many cores have a copy of it in a folder of their own.
        else -> below.filter { path -> SaveScanner.SAVE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) } }.let { SaveScanner.games(it.map { path -> path.substringAfterLast('/').substringBeforeLast('.') to path.split('/').dropLast(1) }) }
    }
    // A rule that takes any name at all for a game's cannot lead anywhere: for it a folder says only what is in itself.
    val leads = cards || (!states && source != null && source.keyOf("any folder/any file") == null)

    var places by remember { mutableStateOf<List<FolderBrowser.Place>?>(null) }

    // Other apps' own storage cannot be opened as files; everything else in the storage can.
    fun closed(it: File) = it.parentFile?.name == "Android" && it.name in setOf("data", "obb") && Storage.roots().any { root -> root == it.parentFile?.parentFile }

    // Everything in a folder, wherever it is: through the unlock inside app storage, as plain files anywhere else.
    fun read(folder: String, names: (List<String>) -> Unit): Listing? =
        if (engine.locked(folder)) ProtectedAccess.withDevice(context) { adb ->
            val at = ProtectedAccess.quoted(folder)
            Listing(
                adb.shell("find $at -mindepth 1 -maxdepth 1 -type d 2>/dev/null").output.lines().filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") }.also(names),
                adb.shell("find $at -type f 2>/dev/null | head -n ${LIMIT + 1}").output.lines().filter { it.startsWith("$folder/") }.map { it.removePrefix("$folder/") },
            ).let { all -> if (all.files.size <= LIMIT) all else Listing(all.folders, all.files.take(LIMIT), whole = false, parts = emptyMap()) }
        } else File(folder).takeIf { it.isDirectory }?.let { top ->
            // Far enough down for any emulator's layout, and no further than can be read in a moment.
            fun under(from: File, depth: Int) = from.walkTopDown().maxDepth(depth).onEnter { !closed(it) }
                .filter { it.isFile }.take(LIMIT + 1).map { it.relativeTo(from).invariantSeparatorsPath }.toList()
            val folders = top.listFiles().orEmpty().filter { it.isDirectory && !closed(it) }.map { it.name }.also(names)
            val files = under(top, SavePlaces.DEEPEST)
            if (files.size <= LIMIT) Listing(folders, files)
            // Too much to read as one: each folder in it is read by itself, so the small ones are still counted.
            else Listing(folders, files.take(LIMIT), whole = false, parts = folders.associateWith { name -> under(File(top, name), SavePlaces.DEEPEST - 1).takeIf { it.size <= LIMIT } })
        }

    // A folder as the page shows it. It reads through folders, so never on the screen's own thread.
    // The names are told as soon as they are read, and each folder as it is counted.
    fun look(folder: String, names: (List<String>) -> Unit, each: (FolderBrowser.Folder) -> Unit): Seen? {
        if (target.what == FolderBrowser.What.GAMES) {
            val top = File(folder).takeIf { it.isDirectory } ?: return null
            // Counted by the games folders' own layout. In setup the games folder may lie in the one that is picked, so all the folders below count, and null
            // is one too large for that. A folder that is added is taken as it is: what the app reads in it, and no more.
            fun games(dir: File) = runCatching { if (pick != null) RomFolders.below(dir) { !closed(it) } else RomFolders.shown(dir) }.getOrDefault(emptyList())
            fun files(dir: File): Int? = dir.walkTopDown().maxDepth(4).onEnter { !closed(it) }.filter { it.isFile }.take(1_001).count().takeIf { it <= 1_000 }
            val folders = top.listFiles().orEmpty().filter { it.isDirectory && !closed(it) }.also { subs -> names(subs.map { it.name }) }
                .map { sub -> games(sub)?.size.let { count -> FolderBrowser.Folder(sub.name, count ?: 0, if (count != 0) null else files(sub)) }.also(each) }
            // The top of a place is not to be taken and has no card, so it is not counted as a whole.
            if (!FolderBrowser.selectable(places.orEmpty(), folder)) return Seen(FolderBrowser.order(folders), null)
            val all = games(top) ?: return Seen(FolderBrowser.order(folders), null)
            val own = if (Systems.of(top.name) != null && RomFolders.score(top) == 0) all.size else all.count { File(it.path).parentFile == top }
            return Seen(FolderBrowser.order(folders), FolderBrowser.Held(if (own == all.size) own else 0, all.size))
        }
        val listing = read(folder) { names(it); if (FolderBrowser.slowForTest > 0) Thread.sleep(FolderBrowser.slowForTest) } ?: return null
        val folders = listing.folders.map { sub -> listing.below(sub).let { below -> FolderBrowser.Folder(sub, below?.let { if (leads) SavePlaces.within(it) { some -> savesIn(some) } else savesIn(it) } ?: 0, below?.size) } }
        return Seen(FolderBrowser.order(folders), if (listing.whole) FolderBrowser.held(listing.files, leads, ::savesIn) else null)
    }

    // The folder the player is standing in. Null on the places to start from: the browser opens there every time.
    // "Change" on a games folder begins in that folder, with its card in view; every other way begins on the places.
    var at by remember { mutableStateOf(target.change?.takeIf { target.what == FolderBrowser.What.GAMES && File(it).isDirectory }) }
    var seen by remember { mutableStateOf<Seen?>(null) }
    // Which folder that is of. One that is read before the page is drawn again takes the place of the one before without a gap.
    var seenOf by remember { mutableStateOf<String?>(null) }
    // Nothing of the folder is known yet, and it has taken longer than a moment.
    var waiting by remember { mutableStateOf(false) }
    // Where the page last put the highlight and the list: the player has moved once they are elsewhere.
    var put by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    // Goes up when the counted folders took their order, so the highlight is put again.
    var ordered by remember { mutableStateOf(0) }
    // The folder just come out of, so going back up stands on it again.
    var left by remember { mutableStateOf<String?>(null) }
    // A place that could not be opened just now: said on the card, not left out in silence.
    var shut by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        val all = withContext(Dispatchers.IO) {
            val home = android.os.Environment.getExternalStorageDirectory().path
            val roots = Storage.roots().filter { it.isDirectory }.map { it.path }
            val pkg = found?.packageName.orEmpty()
            var appDevice: String? = null
            var appCards = emptyList<String>()
            // The emulator's own storage on this device and on each card that has anything in it, opened at the one folder
            // Android gives an app for its files. It is reached only once the handheld was unlocked.
            if (pkg.isNotEmpty() && ProtectedAccess.paired(context)) {
                // The rest is on the page at once; the emulator's own storage is asked for through the unlock, which takes a moment.
                places = FolderBrowser.places(roots.firstOrNull { it == home }, roots.filter { it != home }, "$home/Android/data/$pkg", emptyList(), appFirst = id != null && engine.keepsInAppStorage(id))
                val asked = runCatching {
                    ProtectedAccess.withDevice(context) { adb ->
                        adb.shell("for r in /storage/emulated/0 /storage/*; do d=\"\$r\"/Android/data/${ProtectedAccess.quoted(pkg)}; [ -d \"\$d\"/files ] && d=\"\$d\"/files; [ -d \"\$d\" ] && [ -n \"\$(ls -A \"\$d\" 2>/dev/null)\" ] && echo \"\$d\"; done 2>/dev/null").output.lines().filter { it.startsWith("/storage/") }.distinct()
                    }
                }.getOrNull()
                if (asked == null) appDevice = "$home/Android/data/$pkg"
                else { appDevice = asked.firstOrNull { it.startsWith("/storage/emulated/") }; appCards = asked.filter { !it.startsWith("/storage/emulated/") } }
            }
            FolderBrowser.places(roots.firstOrNull { it == home }, roots.filter { it != home }, appDevice, appCards, appFirst = id != null && engine.keepsInAppStorage(id))
        }
        // Not under the player's feet: the way walked starts from a place, so the places change only on their own page.
        // Opened in a folder there is no such page yet, and the way to that folder waits for them.
        snapshotFlow { at }.first { it == null || places.isNullOrEmpty() }
        places = all
        // The folder it opened in, written as a way from its place: the steps, the card and going up all go by that.
        at?.let { now ->
            val from = all.filter { File(now).startsWith(File(it.root)) }.maxByOrNull { it.root.length } ?: return@let
            at = File(now).relativeTo(File(from.root)).invariantSeparatorsPath.let { if (it.isEmpty()) from.root else from.root + "/" + it }
        }
    }

    val allPlaces = places.orEmpty()
    val stood = at
    val way = remember(allPlaces, stood) { if (stood == null) emptyList() else FolderBrowser.way(allPlaces, stood) }
    val folders = seen?.folders.orEmpty()
    val gamesFolders = if (target.what == FolderBrowser.What.GAMES) engine.library.romsRoots.map { it.path } else emptyList()
    val removable = pick == null && stood != null && FolderBrowser.removable(target, stood, if (states && id != null) engine.statesFolderOf(id) else null, gamesFolders)

    val place = LocalPlace.current
    val list = remember(stood) { LazyListState() }
    LaunchedEffect(stood, allPlaces.isEmpty()) {
        seen = null; waiting = false; put = null
        val now = stood
        if (now == null) { FolderCards.card = if (shut) FolderBrowser.shut(name) else null; return@LaunchedEffect }
        // The card is the folder stood in from the first moment; "Select" is on it once the folder is known to open.
        fun say(held: FolderBrowser.Held?, opened: Boolean, counting: Boolean) {
            FolderCards.card = if (!FolderBrowser.selectable(allPlaces, now)) null
            else FolderBrowser.card(FolderBrowser.name(allPlaces, now), if (pick != null) now else FolderBrowser.path(allPlaces, now), target.what, word, held, select = opened, remove = removable, counting = counting)
        }
        say(null, opened = false, counting = true)
        val rows = java.util.concurrent.atomic.AtomicReference<List<FolderBrowser.Folder>?>(null)
        val job = currentCoroutineContext().job
        // What is known is shown after a moment, and more as it comes; a folder read within that moment is shown whole.
        val showing = launch {
            delay(SOON)
            while (true) {
                val known = rows.get()
                waiting = known == null
                if (known != null && seen?.folders != known) { if (seen == null) say(null, opened = true, counting = true); seen = Seen(known, null); seenOf = now }
                delay(150)
            }
        }
        val read = withContext(Dispatchers.IO) {
            runCatching {
                look(now, names = { job.ensureActive(); rows.set(FolderBrowser.uncounted(it)) }) { one -> job.ensureActive(); rows.updateAndGet { all -> all?.map { if (it.name == one.name) one else it } } }
            }.getOrNull()
        }
        showing.cancel(); waiting = false
        if (at != now) return@LaunchedEffect
        if (read == null) {
            // It cannot be opened: the player is on the places again, and for app storage the card says what opens it.
            shut = FolderBrowser.placeOf(allPlaces, now)?.spot?.app == true
            left = now; at = null
            return@LaunchedEffect
        }
        shut = false
        val shown = seen?.folders
        val moved = shown != null && put != null && put != (place?.last?.value to list.firstVisibleItemIndex)
        seen = Seen(if (shown == null) read.folders else FolderBrowser.settled(shown, read.folders, moved), read.held); seenOf = now
        if (shown != null && !moved) ordered++
        say(read.held, opened = true, counting = false)
    }
    // The highlight is always on something: the first place or folder, or the one just come out of. A folder that holds no
    // folders has nothing for it, but "Remove" where that is on the card; B goes up and X is "Select" as everywhere.
    LaunchedEffect(stood, seen != null, seenOf, ordered, places) {
        if (stood == null) {
            val first = allPlaces.firstOrNull() ?: return@LaunchedEffect
            place?.first = "place:" + first.root
            // Places that came in later leave the highlight where the player has it.
            val held = allPlaces.firstOrNull { left == null && "place:" + it.root == place?.last?.value }
            place?.ask = "place:" + (held ?: allPlaces.firstOrNull { it.root == left } ?: first).root
        } else if (seen != null && seenOf == stood) {
            val to = folders.indexOfFirst { "$stood/${it.name}" == left }.takeIf { it >= 0 } ?: 0
            val first = folders.getOrNull(to)
            // Whoever looks for a lost highlight meanwhile leads to the same folder.
            place?.first = first?.let { "folder:" + it.name }
            if (first == null) { if (removable) runCatching { FolderCards.other.requestFocus() } }
            else { place?.last?.value = "folder:" + first.name; runCatching { list.scrollToItem(to) }; place?.ask = "folder:" + first.name; put = ("folder:" + first.name) to list.firstVisibleItemIndex }
        }
    }

    // B goes up one folder; on the places to start from it goes back to the page the browser was opened from, and nothing is changed.
    val up = {
        val now = at
        if (now == null) back() else { left = now; at = FolderBrowser.up(allPlaces, now) }
    }
    androidx.activity.compose.BackHandler(enabled = at != null) { up() }

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    // "Select": the folder stood in is taken, exactly as it is. It does not ask first; the saves in a folder left behind stay where they are.
    val select = rememberUpdatedState {
        val folder = at
        if (folder != null && seen != null && FolderBrowser.selectable(allPlaces, folder)) {
            // In setup what is meant is looked up in the storage first, and the list then has it ticked.
            if (pick != null) { if (!picking) { picking = true; scope.launch { withContext(Dispatchers.IO) { pick(folder) }; back() } }; return@rememberUpdatedState }
            when (target.what) {
                FolderBrowser.What.SAVES -> if (id != null) {
                    engine.give(id, folder, name); engine.useChosen(id)
                    kotlin.concurrent.thread(name = "pixelrelay-folder-chosen") { runCatching { engine.sync() } }
                }
                FolderBrowser.What.STATES -> if (id != null) engine.giveStatesOf(id, folder)
                FolderBrowser.What.GAMES -> {
                    val was = target.change?.takeIf { File(it) != File(folder) }
                    if (was != null && engine.store.romsFolder?.let(::File) == File(was)) kotlin.concurrent.thread(name = "pixelrelay-games-folder", isDaemon = true) { engine.changeFolders { engine.library.changeMain(folder) } }
                    else { was?.let { engine.library.removeFolder(it) }; engine.library.addFolder(folder) }
                }
            }
            back()
        }
    }
    // "Remove": the app no longer looks in that folder. The folder and what is in it stay on the handheld.
    val remove = rememberUpdatedState {
        val folder = at
        if (folder != null && removable) {
            if (target.what == FolderBrowser.What.GAMES) engine.library.removeFolder(folder) else if (id != null) engine.giveStatesOf(id, null)
            back()
        }
    }
    DisposableEffect(Unit) {
        FolderCards.select = { select.value() }; FolderCards.remove = { remove.value() }
        onDispose { FolderCards.card = null; FolderCards.select = null; FolderCards.remove = null }
    }

    val density = LocalDensity.current
    var wayHeight by remember { mutableStateOf(0.dp) }
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { event ->
        // Down from the last row moves the highlight onto "Remove".
        val last = folders.lastOrNull()?.let { "folder:" + it.name }
        if (event.key != Key.DirectionDown || !removable || seen == null || place?.last?.value != last) false
        else { if (event.type == KeyEventType.KeyDown) runCatching { FolderCards.other.requestFocus() }; true }
    }) {
        UnderPieces(top = ContentTop + if (stood == null) 0.dp else wayHeight + 8.dp, bottom = LocalFoot.current) { padding ->
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Look.RowGap)) {
                // A place shows its icon, its name and the arrow, and nothing on its right.
                if (stood != null && waiting) item(key = "waiting") { SetupStrip(Strip("Reading the folder", bar = true)) }
                if (stood == null) items(allPlaces, key = { "place:" + it.root }) { one -> BrowserRow("place:" + one.root, one.spot.icon, one.spot.title, "", holds = false, dimmed = false) { shut = false; FolderCards.card = null; left = null; at = one.root } }
                else items(folders, key = { "folder:" + it.name }) { one -> BrowserRow("folder:" + one.name, PxIcon.Folder, one.name, FolderBrowser.said(one.count, one.files, word), holds = one.count > 0, dimmed = one.known && one.count == 0, counting = !one.known) { left = null; at = "$stood/${one.name}" } }
            }
        }
        // The way walked stays in place while the rows scroll under it. One longer than the line wraps onto a second line.
        if (way.isNotEmpty()) Way(way, Modifier.padding(top = ContentTop).onSizeChanged { wayHeight = with(density) { it.height.toDp() } }) { step -> left = null; at = way[step].path }
        // Inside a folder B goes up one, so Back names no page there.
        val named = opener.takeIf { at == null }
        PageBar(named, up, found?.icon.takeIf { named != null }, emulator = named != null && id != null, right = {
            // The folder that is being chosen: nothing is pressed on it. Whose it is stands before it where Back does not say it.
            BarPiece {
                if (id != null && named == null) Whose(shortTitle(name), found?.icon)
                if (pick == null) PixelIcon(PxIcon.Folder, 15.dp, Px.Dim, Modifier.padding(start = 6.dp))
                Text(if (pick != null) GamesFolderPage.BROWSE else if (target.what != FolderBrowser.What.GAMES) target.what.piece else target.change?.let { File(it).name } ?: FolderBrowser.ADD, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Line, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp, end = 4.dp))
            }
        })
    }
}

/** One row of the browser: an icon, the name, on its right what the app finds in it, and an arrow. Pressing the row opens it; it has no button of its own. */
@Composable
private fun BrowserRow(id: String, icon: PxIcon, name: String, said: String, holds: Boolean, dimmed: Boolean, counting: Boolean = false, open: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth().place(id).rowCard(focused)
            .semantics(mergeDescendants = true) { contentDescription = listOf(name, said).filter { it.isNotEmpty() }.joinToString(": ") }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = open)
            .defaultMinSize(minHeight = 42.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 16.5.dp, Px.Dim)
        RowName(name, Modifier.weight(1f), if (dimmed) Px.Dim else Px.Ink)
        if (counting) WorkingBar(Modifier.width(36.dp))
        // The count on a row that holds saves is set off from the dimmed counts of the others.
        if (said.isNotEmpty()) Text(said, color = if (holds) MarkLook.SYNCED.color() else Px.Dim, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 1, softWrap = false)
        PixelIcon(PxIcon.Right, 10.5.dp, Px.Dim)
    }
}

/** The way walked, as steps: a tap on one goes to that folder, and the step stood in is marked. It is of the bar: the highlight never stands on it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Way(steps: List<FolderBrowser.Step>, modifier: Modifier, go: (Int) -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        steps.forEachIndexed { index, step ->
            androidx.compose.runtime.key(index) {
                val here = index == steps.lastIndex
                val source = remember { MutableInteractionSource() }
                Row(horizontalArrangement = Arrangement.spacedBy(4.5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) PixelIcon(PxIcon.Right, 7.5.dp, Px.Dim)
                    Box(
                        Modifier.byButton()
                            .pixelPanel(if (here) Px.Accent else Px.Card, border = if (here) Color.Transparent else Px.Rim, shadow = false, corner = PillCorner)
                            .semantics { contentDescription = step.word }
                            .clickable(interactionSource = source, indication = null, role = Role.Button) { go(index) }
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    ) { Text(step.word, color = if (here) Px.OnAccent else Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}
