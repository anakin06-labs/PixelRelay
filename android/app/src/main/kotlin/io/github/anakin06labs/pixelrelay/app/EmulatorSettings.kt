package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.anakin06labs.pixelrelay.core.FileTree
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/*
 * An emulator's settings (PR-FIND-6, PR-FIND-1, PR-FIND-7, PR-SETUP-2): one row for each thing, in one layout: "Sync",
 * "Saves", "Save states", "Access". A folder row is found, waiting, or needs the player, and nothing else; one that needs
 * the player says the one reason and has one of two buttons, "Unlock" or "Choose". What the rows say is worked out here
 * in plain Kotlin, from what the last check left; the Composables under it only draw that.
 */
object EmulatorSettings {
    const val WAITING = "Waiting for a first save"
    const val SET_IN_RETROARCH = "Set in RetroArch"

    /** What stands in the way of an emulator's saves: the reason on its row, the same reason on the bottom card, and the one button. */
    enum class Need(val row: String, val card: String, val button: String, val sign: Sign, /** What it waits for, where that is known. */ val then: String = "") {
        LOCKED("Locked by Android", BottomCards.LOCKED_BY_ANDROID, "Unlock", Sign.LOCKED),
        SEVERAL("Found in %d folders", "Saves found in %d folders", "Choose", Sign.NEEDS),
        UNREACHABLE("Cannot be reached", "Saves cannot be reached", "Choose", Sign.NEEDS),
        NO_NEW_SAVES("No new saves here", "No new saves here", "Choose", Sign.NEEDS),
        /** App storage opens again only once Wi-Fi was on after a restart of the handheld (PR-SETUP-2). */
        RESTARTED("Locked after a restart", "Saves are locked after a restart", "", Sign.WAITING, "Turn Wi-Fi on once"),
        CARD_OUT("SD card not found", "Saves cannot be reached", "", Sign.WAITING, "SD card not found"),
        /** App storage does not open now, and not for a restart. */
        SHUT("Cannot be reached", "Saves cannot be reached", "", Sign.WAITING);

        /** The folder is the right one, and nothing is chosen: it is waited for. */
        val waits: Boolean get() = sign == Sign.WAITING
    }

    /** The one reason an emulator needs the player, with how many folders its saves were found in where that is the reason. */
    data class Reason(val need: Need, val folders: Int = 0, /** It is the save states' folder that needs the player, and the saves sync. */ val states: Boolean = false) {
        /** As the folder row says it. */
        val row: String get() = need.row.format(folders)
        /** As the line under the emulator's name on the bottom card says it. */
        val card: String get() = need.card.format(folders)
    }

    /**
     * The one reason, the most pressing first (PR-FIND-7): "Unlock" comes before "Choose". None when nothing stands in the
     * way. That no new save came is said only once the check has flagged it; nothing is said before.
     */
    fun reason(locked: Boolean, several: Int, unreachable: Boolean, noNewSaves: Boolean, statesLost: Boolean = false, /** Why its folder is out of reach. */ out: Need = Need.UNREACHABLE): Reason? = when {
        locked -> Reason(Need.LOCKED)
        several > 0 -> Reason(Need.SEVERAL, several)
        unreachable -> Reason(out)
        statesLost -> Reason(out, states = true)
        noNewSaves -> Reason(Need.NO_NEW_SAVES)
        else -> null
    }

    /** A core of RetroArch's that keeps its own folder. */
    data class Core(val name: String, val folder: String, val saves: Int)

    /** What is known of one emulator, as far as its settings show it. */
    data class Facts(
        val name: String,
        val retroArch: Boolean = false,
        /** Its "Sync" switch. */
        val on: Boolean = true,
        /** The app syncs its save states too. */
        val states: Boolean = false,
        /** Its saves folder, in full, and how many saves the app found there. Null while it is not known. */
        val folder: String? = null, val saves: Int = 0,
        /** The app waits for its first save. */
        val waiting: Boolean = false,
        val reason: Reason? = null,
        /** RetroArch's own settings name the folder: there is nothing to change here. */
        val followed: Boolean = false,
        /** The folder RetroArch's settings name that cannot be reached. */
        val wants: String? = null,
        val statesFolder: String? = null, val statesFollowed: Boolean = false,
        /** What its save states' folder waits for, where the saves' folder waits too. */
        val statesWait: Need? = null,
        val cores: List<Core> = emptyList(),
        /** This handheld was unlocked. */
        val unlocked: Boolean = false,
    )

    /** What a press on a row does: A, or a tap, presses the row's button. A row that has none does nothing. */
    enum class Press { SWITCH, SAVES, STATES, UNLOCK, NOTHING }

    /** One row, in the one layout: an icon, the row's name, the thing itself, a mark, and at most one button or the switch. */
    data class Row(
        val id: String, val icon: PxIcon, val name: String,
        /** The thing itself: a folder, or the words in its place. */
        val thing: String,
        /** The storage a folder is on, as a small icon before it. */
        val storage: PxIcon? = null,
        /** What follows the thing on its line, such as " · 1 save". */
        val tail: String = "",
        /** A second line under the thing. */
        val under: String = "",
        /** The mark: only on a row that needs the player (PR-SCREEN-3). */
        val sign: Sign? = null,
        val button: String? = null,
        /** The switch, on or off, for the row that has it. */
        val switch: Boolean? = null,
        /** Indented: a core's row. */
        val sub: Boolean = false,
        val press: Press = Press.NOTHING,
    ) {
        /** Said aloud by a screen reader. */
        val spoken: String get() = listOf(name, thing + tail, under, sign?.takeIf { it != Sign.WAITING }?.spoken.orEmpty(), button.orEmpty(), switch?.let { if (it) "On" else "Off" }.orEmpty()).filter { it.isNotBlank() }.joinToString(". ")
    }

    /** "1 save", "12 saves". */
    fun saves(count: Int): String = if (count == 1) "1 save" else "$count saves"

    private fun counted(count: Int): String = if (count > 0) " · " + saves(count) else ""

    /** What "Sync" covers: saves, and save states where the app syncs them. */
    fun syncs(states: Boolean): String = if (states) "Saves and save states" else "Saves"

    /**
     * The rows, in their order: "Sync", "Saves", "Save states", each core of RetroArch's that keeps its own folder, and
     * "Access". While "Sync" is off the rows keep their folders and their buttons, and no row carries a mark.
     */
    fun rows(f: Facts): List<Row> = buildList {
        val reason = f.reason?.takeIf { f.on && !it.states }
        val lost = f.reason?.takeIf { f.on && it.states }
        // RetroArch's folders are set in RetroArch: its folder rows have no button, and the one button is on the bottom card.
        fun button(word: String, press: Press): Pair<String?, Press> = if (f.retroArch) null to Press.NOTHING else word to press
        add(Row("sync", PxIcon.Sync, "Sync", syncs(f.states), switch = f.on, press = Press.SWITCH))

        val shownFolder = (if (reason?.need == Need.UNREACHABLE || reason?.need?.waits == true) f.wants else null) ?: f.folder
        val (word, press) = when {
            // The folder is the right one: there is nothing to choose.
            reason?.need?.waits == true -> null to Press.NOTHING
            reason?.need == Need.LOCKED -> button("Unlock", Press.UNLOCK)
            reason != null || shownFolder == null || (f.waiting && f.on) -> button("Choose", Press.SAVES)
            else -> button("Change", Press.SAVES)
        }
        add(when {
            reason != null && (reason.need == Need.LOCKED || reason.need == Need.SEVERAL) -> Row("saves", PxIcon.Save, "Saves", reason.row, sign = reason.need.sign, button = word, press = press)
            reason != null && shownFolder != null -> Row("saves", PxIcon.Save, "Saves", shortPlace(shownFolder), TilePlace.icon(shownFolder), under = reason.row, sign = reason.need.sign, button = word, press = press)
            shownFolder == null || (f.waiting && f.on) -> Row("saves", PxIcon.Save, "Saves", WAITING, button = word, press = press)
            else -> Row("saves", PxIcon.Save, "Saves", shortPlace(shownFolder), TilePlace.icon(shownFolder), counted(f.saves), if (f.retroArch && f.followed) SET_IN_RETROARCH else "", button = word, press = press)
        })

        // The folder and no count. An emulator that has no save states has no row for them.
        if (f.states) {
            val states = f.statesFolder
            add(when {
                reason != null && reason.need == Need.LOCKED -> button("Unlock", Press.UNLOCK).let { (its, does) -> Row("states", PxIcon.State, "Save states", reason.row, sign = reason.need.sign, button = its, press = does) }
                reason?.need?.waits == true && f.statesWait != null && states != null -> Row("states", PxIcon.State, "Save states", shortPlace(states), TilePlace.icon(states), under = f.statesWait.row, sign = f.statesWait.sign)
                lost != null -> (if (lost.need.waits) null to Press.NOTHING else button("Choose", Press.STATES)).let { (its, does) -> Row("states", PxIcon.State, "Save states", states?.let(::shortPlace) ?: lost.row, states?.let(TilePlace::icon), under = if (states == null) "" else lost.row, sign = lost.need.sign, button = its, press = does) }
                states == null -> button("Choose", Press.STATES).let { (its, does) -> Row("states", PxIcon.State, "Save states", WAITING, button = its, press = does) }
                else -> button("Change", Press.STATES).let { (its, does) -> Row("states", PxIcon.State, "Save states", shortPlace(states), TilePlace.icon(states), under = if (f.retroArch && f.statesFollowed) SET_IN_RETROARCH else "", button = its, press = does) }
            })
        }
        for (core in f.cores) add(Row("in:" + core.name, PxIcon.Core, core.name + " core", shortPlace(core.folder), TilePlace.icon(core.folder), counted(core.saves), sub = true))

        // Unlock is done once, for the whole handheld: "Manage" and "Unlock" both open the Unlock page.
        if (reason?.need == Need.LOCKED) add(Row("access", PxIcon.Lock, "Access", Need.LOCKED.row, sign = Sign.LOCKED, button = "Unlock", press = Press.UNLOCK))
        else if (f.unlocked) add(Row("access", PxIcon.LockOpen, "Access", "Unlocked", tail = " on this handheld", button = "Manage", press = Press.UNLOCK))
    }

    /** The page a press opens, as the pages that show this one name it. Null for a press that opens none. */
    fun route(press: Press, id: String): String? = when (press) {
        Press.SAVES -> "browse:$id"
        Press.STATES -> "browse:$id/states"
        Press.UNLOCK -> "unlock:$id"
        Press.SWITCH, Press.NOTHING -> null
    }
}

/**
 * What stands in the way of an emulator's saves, as the last check left it (PR-FIND-7, PR-SETUP-2): the one reason that its
 * settings row, the bottom card and its card on Home all say. None for an emulator whose sync is off.
 */
internal fun Engine.needOf(id: String): EmulatorSettings.Reason? {
    if (!Emulators.synced(id) || skipped(id)) return null
    val added = chosen(id)
    return EmulatorSettings.reason(
        locked = needsUnlock(id),
        several = severalPlaces(id).size,
        // RetroArch's folder that is not there and RetroArch's settings that cannot be read are the same to the player.
        unreachable = added && !waiting(id) && !unplaced(id) && ((id == Engine.RETROARCH && retroArchHeld != null) || given(id)?.let { !reachable(it) } == true),
        // Opened again and again with no new save: its saves are somewhere else.
        noNewSaves = added && useOf(id).flagged,
        statesLost = statesLost(id),
        out = outWaits(id, states = !outOfReach(id)) ?: EmulatorSettings.Need.UNREACHABLE,
    )
}

/**
 * Why an emulator's folder is out of reach, where the folder itself is the right one: its card is out, or it is in app storage and no connection
 * opens, after a restart not before Wi-Fi was on (PR-FIND-7.5). Null where its storage is there and the folder is not.
 */
internal fun Engine.outWaits(id: String, states: Boolean = false): EmulatorSettings.Need? {
    val folder = (if (states) statesFolderOf(id) else retroArchWants.takeIf { id == Engine.RETROARCH } ?: given(id)) ?: return null
    return if (TilePlace.icon(folder) == PxIcon.Card && Storage.roots().none { folder == it.path || folder.startsWith(it.path + "/") }) EmulatorSettings.Need.CARD_OUT
    else if (locked(folder) && ProtectedAccess.shut) (if (shutByRestart()) EmulatorSettings.Need.RESTARTED else EmulatorSettings.Need.SHUT) else null
}

/** Everything an emulator's settings show. It looks at folders, so never on the screen's own thread. */
internal fun Engine.settingsFacts(context: android.content.Context, snapshot: Snapshot, found: InstalledEmulator): EmulatorSettings.Facts {
    val id = found.emulator.id
    val retroArch = id == Engine.RETROARCH
    val on = !skipped(id)
    val reason = needOf(id)
    return EmulatorSettings.Facts(
        name = found.label, retroArch = retroArch, on = on, states = hasStates(id),
        folder = given(id).takeUnless { unplaced(id) }, saves = if (on && chosen(id) && !unplaced(id) && (reason == null || reason.states)) savesFound(this, snapshot, found) else 0,
        waiting = waiting(id) || !chosen(id) || unplaced(id), reason = reason,
        followed = retroArch && followed(states = false), wants = if (retroArch) retroArchWants else null,
        statesFolder = statesFolderOf(id).takeUnless { unplaced(id) }, statesFollowed = retroArch && followed(states = true),
        statesWait = outWaits(id, states = true),
        // Inside RetroArch's saves folder, where the core itself put it: there is nothing to point at.
        cores = if (!retroArch || !on) emptyList() else SaveSources.under(Engine.RETROARCH).mapNotNull { core ->
            (treeOf(core) as? FileTree)?.path?.takeIf { File(it).isDirectory }?.let { path -> EmulatorSettings.Core(core.label ?: core.id, path, snapshot.statuses.count { it.source == core.id && it.path != null }) }
        },
        unlocked = ProtectedAccess.paired(context),
    )
}

private val NameWidth = 113.dp
private val ButtonWidth = 78.5.dp

/**
 * An emulator's settings, drawn: Disko, Back with the emulator's logo and name, and on the right the gear with "Settings".
 * Under them the rows, which scroll under the floating pieces and under the bottom card. The highlight stands on the rows.
 */
@Composable
fun EmulatorLinkPage(engine: Engine, id: String, open: (String) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val found = remember(id) { engine.installedHere().firstOrNull { it.emulator.id == id } }
    val name = found?.label ?: Emulators.nameOf(id)
    val snapshot by engine.snapshot.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_500); tick++ } }
    val facts by produceState<EmulatorSettings.Facts?>(null, tick, snapshot) {
        if (found != null) withContext(Dispatchers.IO) { runCatching { engine.settingsFacts(context, snapshot, found) }.getOrNull() }?.let { value = it }
    }
    // The switch answers at once; what the rows say follows with the next reading.
    var flipped by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(facts?.on) { flipped = null }
    val rows = remember(facts, flipped) { facts?.let { EmulatorSettings.rows(if (flipped == null) it else it.copy(on = flipped!!)) }.orEmpty() }

    val place = LocalPlace.current
    val first = rows.firstOrNull()?.id
    var stood by remember { mutableStateOf(false) }
    // The highlight is always on something: the first row as the page opens. Come back to, it stands where it stood.
    LaunchedEffect(first) {
        place?.first = first?.let { "row:$it" }
        if (first == null) return@LaunchedEffect
        val cameBack = !stood && place?.owed != null
        if (!stood && !cameBack) place?.ask = "row:$first"
        stood = true
    }
    val press: (EmulatorSettings.Row) -> Unit = { row ->
        if (row.press == EmulatorSettings.Press.SWITCH) {
            // It does not ask first: nothing is lost, and the same switch turns it on again (PR-FIND-6).
            val to = !(row.switch ?: true)
            flipped = to
            if (to) engine.turnOn(id, name) else engine.remove(id, name)
            tick++
        } else EmulatorSettings.route(row.press, id)?.let(open)
    }
    Box(Modifier.fillMaxSize()) {
        if (facts == null && found != null) Reading("Reading the folders", Modifier.align(Alignment.Center))
        UnderPieces(top = ContentTop, bottom = LocalFoot.current) { padding ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), verticalArrangement = Arrangement.spacedBy(Look.RowGap)) {
                for (row in rows) androidx.compose.runtime.key(row.id) { SettingsRow(row) { press(row) } }
            }
        }
        PageBar(shortTitle(name), back, found?.icon, emulator = true, right = {
            // The name of the page: nothing is pressed on it.
            BarPiece {
                PixelIcon(PxIcon.Gear, 15.dp, Px.Dim)
                Text("Settings", color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Line, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp, end = 4.dp))
            }
        })
    }
}

/** One row of an emulator's settings. Its parts stay in their places whatever it says; a long folder wraps, and the row grows taller. */
@Composable
private fun SettingsRow(row: EmulatorSettings.Row, press: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Row(
        Modifier.padding(start = if (row.sub) 27.dp else 0.dp).fillMaxWidth().place("row:" + row.id).rowCard(focused)
            .semantics(mergeDescendants = true) { contentDescription = row.spoken }
            .rowPress(source, true, press, on = row.switch)
            .defaultMinSize(minHeight = 46.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(row.icon, 16.dp, Px.Dim)
        RowName(row.name, Modifier.width(NameWidth))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.5.dp)) {
                if (row.storage != null) PixelIcon(row.storage, 11.5.dp, Px.Dim, Modifier.padding(top = 2.5.dp))
                val ink = Px.Ink; val dim = Px.Dim
                Text(buildAnnotatedString { withStyle(SpanStyle(color = ink)) { append(row.thing) }; withStyle(SpanStyle(color = dim)) { append(row.tail) } }, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
            }
            if (row.under.isNotEmpty()) Text(row.under, color = Px.Dim, fontFamily = AppFont, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { if (row.sign != null) SignMark(row.sign, 18.dp) }
        Box(Modifier.width(ButtonWidth), contentAlignment = Alignment.CenterEnd) {
            if (row.switch != null) RowSwitch(row.switch)
            else if (row.button != null) RowButton(row.button)
        }
    }
}
