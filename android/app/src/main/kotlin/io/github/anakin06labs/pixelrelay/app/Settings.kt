package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.focus.focusRequester
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import io.github.anakin06labs.pixelrelay.core.SendingDevice
import io.github.anakin06labs.pixelrelay.core.ActivityLine
import io.github.anakin06labs.pixelrelay.core.About
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** A page reached from another: a back button, a title, then the content. */
@Composable
fun Page(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageBar(title, back)
        content()
    }
}

/**
 * One line of settings, pressed anywhere on it (PR-SCREEN-5): an icon, a name, a value when there is one, and what
 * pressing it does. A tick is done and is not pressed; a switch is on or off; an orange word wants the user;
 * a chevron goes somewhere.
 */
@Composable
internal fun SettingLine(icon: PxIcon, name: String, value: String = "", done: Boolean? = null, action: String? = null, focus: Boolean = false, onClick: () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val pressable = action != null && done != true
    // The line a page was left from is the line it is come back to (PR-SCREEN-7).
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    if (focus) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    Row(
        Modifier.place("line:$name").fillMaxWidth().then(if (focus) Modifier.focusRequester(requester) else Modifier).pixelPanel(Color.Transparent, border = if (focused) Px.Focus else Px.Rim, shadow = false, borderWidth = 3.dp)
            .then(if (pressable) Modifier.clickable(interactionSource = source, indication = null, role = if (action == "On" || action == "Off") Role.Switch else Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 18.dp, if (done == false) Px.Need else Px.Dim)
        Column(Modifier.weight(1f)) {
            Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp)
            if (value.isNotEmpty()) Text(value, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        when {
            done == true -> PixelIcon(PxIcon.Check, 16.dp, Px.Ink)
            action == "On" || action == "Off" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(action, color = if (action == "On") Px.Ink else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
                // The knob stands on the side it is switched to.
                Box(Modifier.size(38.dp, 20.dp).pixelPanel(if (action == "On") Px.Accent else Px.PanelHi, shadow = false, borderWidth = 0.dp).padding(3.dp), contentAlignment = if (action == "On") Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.size(14.dp).background(if (action == "On") Px.OnAccent else Px.Dim))
                }
            }
            done == false && action != null -> Text(action, color = Px.Need, fontFamily = HeadFont, fontSize = 13.sp)
            action in setOf("Open", "Change", "Manage") -> PixelIcon(PxIcon.Right, 14.dp, Px.Dim)
            action != null -> Text(action, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp)
        }
    }
}

/** Settings that belong together: their name, and one panel holding their lines. */
@Composable
internal fun SettingGroup(title: String, lines: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title.isNotEmpty()) Text(title, color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        Column(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Card).padding(vertical = 4.dp), content = lines)
    }
}

@Composable
fun SettingsScreen(engine: Engine, open: (String) -> Unit, runSetup: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val snapshot by engine.snapshot.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val shownNow = LocalShown.current
    LaunchedEffect(shownNow) { while (shownNow) { delay(1_500); tick++ } }
    val app = Uri.parse("package:${context.packageName}")
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val notifications = remember(tick) { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val battery = remember(tick) { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }
    val usage = remember(tick) { Foreground.allowed(context) }
    val pill = remember(tick) { Feedback.canShowPill(context) }
    val paired = remember(tick) { ProtectedAccess.paired(context) }
    val hasCardEmulator = remember(tick) { paired || Emulators.installed(context).any { Emulators.synced(it.emulator.id) && engine.appStorage(it.emulator.id) } }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
    TopBar({ Section.SETTINGS })
    val serverGroup: @Composable () -> Unit = {
        SettingGroup("Server") {
        SettingLine(PxIcon.Server, "Address", store.serverUrl.orEmpty(), null, "Change") { open("server") }
        // The server's own pages open in the device's browser, never inside the app (PR-SETUP-3).
        if (store.paired) SettingLine(PxIcon.Web, "Website", "Opens in the browser", null, "Open") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(store.serverUrl))) }
        }

        // The handhelds that sync with this server are on the server's own page.
        if (store.paired) SettingLine(PxIcon.Handheld, "Devices", "The handhelds that sync with this server", null, "Open") { open("server") }
        }
    }
    val gamesGroup: @Composable () -> Unit = {
        SettingGroup("Games") {
        SettingLine(PxIcon.Folder, "Games folders", engine.library.romsRoots.joinToString("\n") { shortPlace(it.path) }, if (engine.library.romsRoots.isEmpty()) false else null, if (engine.library.romsRoots.isEmpty()) "Add" else "Change") { open("folders") }
        }
    }
    val emulatorsGroup: @Composable () -> Unit = {
        SettingGroup("Emulators") {
        if (hasCardEmulator) {
            if (paired) SettingLine(PxIcon.Key, "App storage", "Unlocked", null, "Manage") { open("pairing") }
            else SettingLine(PxIcon.Key, "App storage", "Locked by Android", false, "Unlock") { open("pairing") }
        }

        var statesOn by remember { mutableStateOf(engine.statesOn) }
        SettingLine(PxIcon.State, "Save states", "All supported emulators", null, if (statesOn) "On" else "Off") { statesOn = !statesOn; engine.statesOn = statesOn }
        // Disko over an open emulator (PR-DISKO-1): on unless switched off.
        var atOpen by remember { mutableStateOf(!engine.store.flag("openOff")) }
        SettingLine(PxIcon.Pad, "Status overlay", "Disko, while an emulator is open", null, if (atOpen) "On" else "Off") { atOpen = !atOpen; engine.store.setFlag("openOff", !atOpen) }

        // How far back a save can be restored. Fewer takes the oldest ones away for good: that is said first, and a second press does it (PR-SCREEN-4).
        var versions by remember { mutableIntStateOf(engine.versionsKept) }
        var fewer by remember { mutableStateOf(false) }
        LaunchedEffect(fewer) { if (fewer) { delay(5_000); fewer = false } }
        StepLine(PxIcon.Clock, "Earlier saves", if (fewer) "Keep ${fewerVersions(versions)}? Older saves will be deleted. Press Less again" else "$versions kept for each game", versions > KEPT_AMOUNTS.first(), versions < KEPT_AMOUNTS.last()) { up ->
            if (!up && !fewer) { fewer = true; return@StepLine }
            fewer = false
            versions = if (up) KEPT_AMOUNTS.first { it > versions } else fewerVersions(versions)
            engine.versionsKept = versions
        }

        }
    }
    val appearanceGroup: @Composable () -> Unit = {
        SettingGroup("Appearance") {
        SettingLine(PxIcon.Pad, "Theme", "", null, if (Px.dark) "Dark" else "Light") { Px.choose(store, light = Px.dark) }
        AccentRow(store)

        }
    }
    val permissionsGroup: @Composable () -> Unit = {
        SettingGroup("Permissions") {
        // One line while there is nothing to do; each that is missing is a line of its own.
        val files = Engine.hasAllFilesAccess()
        val stops = remember(tick) { StayRunning.stopsWhenClosed(context) }
        if (files && notifications && battery && usage && pill && !stops) SettingLine(PxIcon.Key, "All permissions granted", "", true)
        if (!files) SettingLine(PxIcon.Folder, "Files", "Read saves and games", false, "Allow") {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app))
        }
        if (!notifications) SettingLine(PxIcon.Bell, "Notifications", "When a save needs a decision", false, "Allow") { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
        if (!battery) SettingLine(PxIcon.Battery, "Background", "Sync while you play", false, "Allow") {
            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) }
        }
        if (stops) SettingLine(PxIcon.Alert, "Closing the app", "This device stops closed apps, and sync with them", false, "Unlock") { open("pairing") }
        if (!usage) SettingLine(PxIcon.Pad, "Usage access", "Sync as soon as you close a game", false, "Allow") { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
        if (!pill) SettingLine(PxIcon.Check, "Display over other apps", "Status overlay", false, "Allow") { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } }
        }
    }
    val moreGroup: @Composable () -> Unit = {
        SettingGroup("More") {
        SettingLine(PxIcon.Gear, "Setup", "Run setup again. No data is erased", null, "Open") { store.setupDone = false; runSetup() }
        var sure by remember { mutableStateOf("") }
        LaunchedEffect(sure) { if (sure.isNotEmpty()) { delay(5_000); sure = "" } }
        SettingLine(
            PxIcon.Left, "Sign out", if (sure == "over") "Forgets the server, emulators and folders" else "Saves, games and kept versions stay",
            if (sure == "over") false else null, if (sure == "over") "Confirm" else "",
        ) {
            if (sure != "over") sure = "over"
            else { sure = ""; context.stopService(Intent(context, SyncService::class.java)); kotlin.concurrent.thread { engine.startOver(); context.mainExecutor.execute(runSetup) } }
        }
        SettingLine(
            PxIcon.Alert, "Erase everything", if (sure == "erase") "Forgets server, folders, Unlock and kept versions" else "Saves and games stay",
            if (sure == "erase") false else null, if (sure == "erase") "Confirm" else "",
        ) {
            if (sure != "erase") sure = "erase" else { sure = ""; kotlin.concurrent.thread { engine.eraseEverything() } }
        }
        // What the app is, its logs and its developer tools are one page, behind the last line.
        SettingLine(PxIcon.Question, "About", "PixelRelay ${Engine.appVersion(context)}", null, "Open") { open("about") }
        }
    }
    // A short first page: one row for each part, with one line on how it stands, and each opens a page of its own (PR-SCREEN-7).
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    // The part that was last open: its row has the highlight again when the first page is come back to.
    var left by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = part != null) { left = part; part = null }
    val library by engine.library.flow.collectAsState()
    val missing = listOf(Engine.hasAllFilesAccess(), notifications, battery, usage, pill).count { !it }
    val found = remember(tick / 4) { Emulators.installed(context).count { Emulators.synced(it.emulator.id) } }
    val folders = engine.library.romsRoots.size
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (part) {
            null -> SettingGroup("Settings") {
                SettingLine(PxIcon.Server, "Server", SettingsRows.server(store.paired, store.serverUrl), if (store.paired) null else false, "Open", focus = left == "Server") { part = "Server" }
                SettingLine(PxIcon.Pad, "Emulators", SettingsRows.emulators(found, hasCardEmulator, paired), if (hasCardEmulator && !paired) false else null, "Open", focus = left == "Emulators") { part = "Emulators" }
                SettingLine(PxIcon.Folder, "Games", SettingsRows.games(folders, library.games.count { it.here }), if (folders == 0) false else null, "Open", focus = left == "Games") { part = "Games" }
                SettingLine(PxIcon.Gear, "Appearance", if (Px.dark) "Dark" else "Light", null, "Open", focus = left == "Appearance") { part = "Appearance" }
                SettingLine(PxIcon.Key, "Permissions", SettingsRows.permissions(missing), if (missing > 0) false else null, "Open", focus = left == "Permissions") { part = "Permissions" }
                SettingLine(PxIcon.Question, "More", "Setup, sign out, about", null, "Open", focus = left == "More") { part = "More" }
            }
            else -> {
                PixelButton("Settings", { left = part; part = null }, primary = false, icon = PxIcon.Left, compact = true, autoFocus = Unit)
                when (part) { "Server" -> serverGroup(); "Emulators" -> emulatorsGroup(); "Games" -> gamesGroup(); "Appearance" -> appearanceGroup(); "Permissions" -> permissionsGroup(); else -> moreGroup() }
            }
        }
    }
    }
}

/** The accent colors to choose from, as one row: the one in use is marked, and the page takes a color at once (PR-SCREEN-6). */
@Composable
internal fun AccentRow(store: Store) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("COLOR", color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.weight(1f))
        val named = listOf("Orange", "Pink", "Yellow", "Green", "Blue", "Indigo", "Purple", "White")
        for ((place, color) in Px.Accents.withIndex()) {
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            val on = color == Px.Accent
            Box(
                Modifier.size(28.dp).pixelPanel(color, border = if (focused || on) Px.Ink else Px.Dim.copy(alpha = 0.5f), shadow = false, borderWidth = if (on || focused) 4.dp else 1.dp)
                    .semantics { contentDescription = named.getOrElse(place) { "Color" } }
                    .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { Px.choose(store, color = color) },
                contentAlignment = Alignment.Center,
            ) { if (on) PixelIcon(PxIcon.Check, 14.dp, Px.OnAccent) }
        }
    }
}

/** The one line under each row of the first Settings page: how that part stands now. It never repeats the row's name. */
object SettingsRows {
    fun server(paired: Boolean, address: String?): String = if (!paired || address.isNullOrEmpty()) "Not connected" else address.removePrefix("http://").removePrefix("https://")
    fun emulators(found: Int, lockedOnes: Boolean, unlocked: Boolean): String =
        (if (found == 1) "1 found" else "$found found") + if (!lockedOnes) "" else if (unlocked) ". App storage unlocked" else ". App storage is locked"
    fun games(folders: Int, games: Int): String = if (folders == 0) "No games folder" else (if (folders == 1) "1 folder" else "$folders folders") + ". " + (if (games == 1) "1 game" else "%,d games".format(games))
    fun permissions(missing: Int): String = if (missing == 0) "All granted" else if (missing == 1) "1 to allow" else "$missing to allow"
}

/** How many earlier saves of a game can be kept. */
internal val KEPT_AMOUNTS = listOf(5, 10, 20, 50)
internal fun fewerVersions(now: Int): Int = KEPT_AMOUNTS.last { it < now }

/** What Activity can be narrowed to (PR-SCREEN-5). */
internal enum class Show(val word: String) {
    ALL("All"), PROBLEMS("Problems"), SAVES("Saves"), GAMES("Games");
    fun takes(line: ActivityLine): Boolean = when (this) { ALL -> true; PROBLEMS -> line.problem; SAVES -> line.about == About.SAVE; GAMES -> line.about == About.GAME }
}

/** One line of Activity, and how many times in a row it happened. */
internal class Told(val line: ActivityLine, val times: Int)

/** The lines of each day, newest first. The same thing said several times on end is one line, with how often (PR-SCREEN-5). */
internal fun byDay(lines: List<ActivityLine>, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Pair<java.time.LocalDate, List<Told>>> =
    lines.groupBy { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.map { (day, said) ->
        val told = mutableListOf<Told>()
        for (line in said) {
            val last = told.lastOrNull()
            if (last != null && last.line.copy(at = 0) == line.copy(at = 0)) told[told.size - 1] = Told(last.line, last.times + 1) else told += Told(line, 1)
        }
        day to told
    }

private fun dayWord(day: java.time.LocalDate): String {
    val today = java.time.LocalDate.now()
    return when (day) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM")) }
}

/** The game a line of Activity opens, by the name the line gives. Two games of one name are left out: the line does not say which it was (PR-MATCH-2). */
internal fun byName(entries: List<Entry>): Map<String, Entry> = entries.groupBy { it.title }.filterValues { all -> all.distinctBy { it.belongs }.size == 1 }.mapValues { it.value.last() }

/** What the app has done, day by day, newest first (PR-SCREEN-5). The whole sentences are in the logs that can be shared. */
@Composable
fun HistoryScreen(engine: Engine, open: (String) -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    val entries = rememberEntries(engine)
    val lines = remember(snapshot) { engine.activity.entries().map { (at, said) -> ActivityLine.of(at, said) } }
    val kept = remember { sticky("activity:show", Show.ALL.name) }
    var show by remember { mutableStateOf(Show.entries.firstOrNull { it.name == kept.value } ?: Show.ALL) }
    var filterOpen by rememberSaveable { mutableStateOf(show != Show.ALL) }
    val days = remember(lines, show) { byDay(lines.filter(show::takes)) }
    val named = remember(entries) { byName(entries) }
    val clock = remember { java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        TopBar({ Section.ACTIVITY }) {
            Chip("Filter", { filterOpen = !filterOpen; if (!filterOpen) { show = Show.ALL; kept.value = show.name } }, on = filterOpen) { PixelIcon(PxIcon.Filter, 20.dp, if (filterOpen) Px.OnAccent else Px.Ink) }
        }
        if (filterOpen) Choices(Show.entries.map { it.word }, show.ordinal) { show = Show.entries[it]; kept.value = show.name }
        if (days.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth()) { Empty(if (show == Show.PROBLEMS) "NO PROBLEMS" else "NO ACTIVITY") }
        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((day, told) in days) {
                item(key = day.toString()) { Heading(dayWord(day)) }
                items(told) { one ->
                    val line = one.line
                    val entry = line.game?.let { named[it] }
                    // Each line takes focus, so a gamepad can scroll the list. One about a game opens that game.
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    Row(
                        Modifier.fillMaxWidth().then(if (entry != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button) { open(gamePage(entry.key, engine.library.pageOwner(entry))) } else Modifier.focusable(interactionSource = source))
                            .background(if (focused) Px.PanelHi else Color.Transparent).padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            if (entry != null) FileArt(engine, entry)
                            else PixelIcon(if (line.problem) PxIcon.Alert else when (line.about) { About.SAVE -> PxIcon.Save; About.GAME -> PxIcon.Pad; About.APP -> PxIcon.Gear }, 18.dp, if (line.problem) Px.Need else Px.Dim)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(line.game?.let(::shortTitle) ?: line.word, color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 19.sp, maxLines = if (line.game != null) 1 else 2, overflow = TextOverflow.Ellipsis)
                            if (line.why.isNotEmpty()) Text(line.why, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (line.game != null) Text(line.word + if (one.times > 1) " ×${one.times}" else "", color = if (line.problem) Px.Need else Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1)
                        Text(java.time.Instant.ofEpochMilli(line.at).atZone(java.time.ZoneId.systemDefault()).format(clock), color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** One of Android's own settings pages, opened at one line of it. */
fun settingsAt(action: String, line: String): Intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    .putExtra(":settings:fragment_args_key", line)
    .putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", line) })

/** Connecting a server after setup, or changing to a different one. */
@Composable
fun ServerScreen(engine: Engine, back: () -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(false) }
    if (guide) { androidx.activity.compose.BackHandler { guide = false }; return ServerGuide(step = null) { guide = false } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val link = remember { ServerLink(engine, context, scope) }
    Page("Server", back) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Disconnecting leaves this page on the way to another server: it then shows how to connect.
            val paired = remember(snapshot) { engine.store.paired }
            if (paired) {
                PixelCard(Modifier.fillMaxWidth()) {
                    StageRow("Connected", engine.store.serverUrl.orEmpty(), lead = { Badge(PxIcon.Check, Tone.FINE, 26.dp) })
                    Text(if (confirm) "Forgets the server and its queue" else "Saves, games and kept versions stay", style = MaterialTheme.typography.bodySmall, color = Px.Dim)
                    PixelButton(if (confirm) "Confirm" else "Disconnect", {
                        if (confirm) { kotlin.concurrent.thread { engine.disconnect() }; confirm = false } else confirm = true
                    }, primary = false)
                }
                // Every device that has sent a save, by what the server says of the saves it holds (PR-SCREEN-5).
                val devices by produceState<Result<List<SendingDevice>>?>(null, paired) { value = withContext(Dispatchers.IO) { runCatching { engine.devicesSending() } } }
                val known = devices
                SettingGroup("Devices") {
                    if (known == null) SettingLine(PxIcon.Handheld, "Loading")
                    else if (known.isFailure) SettingLine(PxIcon.Handheld, "Unavailable", "Server cannot be reached")
                    else if (known.getOrThrow().isEmpty()) SettingLine(PxIcon.Handheld, "No devices", "No saves on the server")
                    else for (device in known.getOrThrow()) SettingLine(PxIcon.Handheld, (device.name ?: "Another device") + if (device.id == engine.store.deviceId) " · this device" else "", "Last save: ${savedLong(device.lastSave)}")
                }
            } else {
                LaunchedEffect(Unit) { link.keepLooking() }
                LaunchedEffect(link.pairing?.deviceCode) { link.pairing?.let { if (link.awaitApproval(it)) back() } }
                ConnectCards(link) { guide = true }
            }
        }
    }
}

@Composable
private fun StepLine(number: String, title: String, done: Boolean, hint: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) PixelIcon(PxIcon.Check, 20.dp, Px.Ink) else Text(number, color = Px.Accent, style = TechText)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (done) Px.Dim else Px.Ink)
            if (!done) Text(hint, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
        }
        if (!done && action != null) PixelButton(action, onClick, primary = false)
    }
}

/**
 * The one-time unlock for emulators that keep saves where other apps cannot reach. Five steps, each
 * ticked as Android reports it, and what the unlock allows said once, briefly. The last two are the two
 * presses in Android's settings, each a row of its own, so both are read before the app is left (PR-SETUP-2).
 */
@Composable
fun PairingScreen(engine: Engine, emulatorId: String? = null, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stage by PairingService.stage.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var confirmForget by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    val paired = remember(tick, stage) { ProtectedAccess.paired(context) }
    val developer = remember(tick) { ProtectedAccess.developerOptionsOn(context) }
    val wireless = remember(tick) { ProtectedAccess.wirelessDebuggingOn(context) }
    val usb = remember(tick) { ProtectedAccess.usbDebuggingOn(context) }
    // Android's own page is opened at the line to press, lit up, so nothing has to be looked for. The line is named
    // both ways Android's Settings have taken it. A Settings app that knows neither still opens the right page.
    fun at(action: String, line: String) = settingsAt(action, line)
    val openDeveloper = { runCatching { context.startActivity(at(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "toggle_adb_wireless")) }; Unit }
    // Unlocked while this page was open: back to where the user came from, which shows what was opened.
    val cameLocked = remember { !ProtectedAccess.paired(context) }
    LaunchedEffect(paired) { if (paired && cameLocked) back() }
    // The code is typed into a notification, because Android's code dialog closes when another app is opened.
    val notify = remember(tick) { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        // Refused before: Android no longer asks, so the app's own notification settings are opened.
        if (!granted) runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    }

    // Which emulators this is for: the one the user came from, or every picked one that keeps its saves out of reach.
    val names = remember(emulatorId) {
        val installed = Emulators.installed(context)
        (emulatorId?.let { id -> installed.filter { it.emulator.id == id } }
            ?: installed.filter { engine.chosen(it.emulator.id) && engine.appStorage(it.emulator.id) })
            .map { it.label }
    }
    val icon = remember(emulatorId) { emulatorId?.let { id -> Emulators.installed(context).firstOrNull { it.emulator.id == id }?.icon } }
    val whose = when (names.size) { 0 -> "Some emulators keep their saves in app storage"; 1 -> names[0] + " keeps its saves in app storage"; else -> names.dropLast(1).joinToString(", ") + " and " + names.last() + " keep their saves in app storage" }
    val waiting = stage == PairingService.Stage.WaitingForDialog || stage == PairingService.Stage.CodeNeeded || stage == PairingService.Stage.Working
    val ready = developer && wireless && notify
    val (mood, say, prop) = when {
        paired -> Triple(Mood.DONE, "Unlocked.", Prop.PADLOCK_OPEN)
        stage == PairingService.Stage.CodeNeeded -> Triple(Mood.ALERT, "Type the code into my notification.", Prop.PADLOCK)
        waiting -> Triple(Mood.WORKING, "Open the pairing code.", Prop.PADLOCK)
        else -> Triple(Mood.ALERT, "Five steps. Once.", Prop.PADLOCK)
    }
    StagePage(
        mood, say, prop, "App storage", "For emulators that keep saves in app storage", icon = icon, back = back, footer = {},
    ) {
        if (paired) PixelCard(Modifier.fillMaxWidth()) {
            StageRow("Unlocked", if (!usb) "Wi-Fi only, while USB debugging is off" else "", lead = { Badge(PxIcon.Check, Tone.FINE, 26.dp) }, lineColor = if (!usb) Px.Need else Px.Dim)
            StageRule()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton(if (confirmForget) "Confirm" else "Lock", {
                    if (confirmForget) { confirmForget = false; kotlin.concurrent.thread { engine.activity.add(if (ProtectedAccess.forget(context)) "App storage locked again." else "App storage could not be locked: connect to Wi-Fi and try again."); tick++ } } else confirmForget = true
                }, primary = false)
            }
        } else PixelCard(Modifier.fillMaxWidth()) {
            // Each step is ticked as Android reports it; the one to do next has the button.
            @Composable fun mark(done: Boolean, number: String) { if (done) Badge(PxIcon.Check, Tone.FINE, 30.dp) else NumberMark(number) }
            StageRow("Developer options", if (developer) "" else "Tap \"Build number\" 7 times", lead = { mark(developer, "1") }) {
                if (!developer) PixelButton("Open", { runCatching { context.startActivity(at(Settings.ACTION_DEVICE_INFO_SETTINGS, "build_number")) } })
            }
            StageRule()
            StageRow("Wireless debugging", if (wireless) "" else "Needs Wi-Fi", lead = { mark(wireless, "2") }) {
                if (!wireless) PixelButton("Open", openDeveloper, primary = developer)
            }
            StageRule()
            StageRow("Notifications", if (notify) "" else "For the pairing code", lead = { mark(notify, "3") }) {
                if (!notify) PixelButton("Allow", { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }, primary = developer && wireless)
            }
            StageRule()
            // Android opens its settings at the line "Wireless debugging" and no further: that is step 4, and the press there is step 5.
            val reached = stage == PairingService.Stage.CodeNeeded || stage == PairingService.Stage.Working
            StageRow(PairingService.OPEN_STEP, PairingService.openLine(stage, ready), lead = { mark(reached, "4") }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (waiting && !reached) PixelButton("Open", openDeveloper)
                    if (waiting) PixelButton("Cancel", { PairingService.cancel(context) }, primary = false)
                    else if (ready) PixelButton("Open", { PairingService.start(context) })
                }
            }
            StageRule()
            // Nothing to press here: it is pressed in Android's settings, and is done when the device is unlocked.
            StageRow(PairingService.PAIR_STEP, PairingService.pairLine(stage), lead = { mark(false, "5") })
        }
        // What the unlock changes on this device: the main thing always in view, the rest one press away.
        PixelCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Uses USB debugging on this device", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                PixelButton(if (details) "Less" else "More", { details = !details }, primary = false)
            }
            if (details) for (line in listOf(
                "Reads and writes the emulators' saves",
                "Sees which emulator runs, and restarts it",
                "Keeps PixelRelay running once closed",
                "A debugging port stays open until a restart",
                "The approval does not expire after a week",
                "After a restart, it needs Wi-Fi once",
                "Unexpected \"Allow USB debugging?\" Tap Cancel",
            )) Row(Modifier.reachable(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("-", color = Px.Need, fontFamily = BodyFont, fontSize = 19.sp)
                Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}
