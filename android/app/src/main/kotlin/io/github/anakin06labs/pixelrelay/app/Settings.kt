package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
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
        Modifier.place("line:$name").fillMaxWidth().focusRequester(requester).highlight(focused, ChipCorner)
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

/** How round a row of Settings and of Activity is, and how wide the place of a row's name is. */
internal val RowCorner = 12.dp
private val RowNameWidth = 236.dp
internal val RowGap = 8.dp

/** Left or right on a row with minus and plus, with choices or with colors (PR-SCREEN-7): left is minus, right is plus. Any other row lets the press pass. */
private fun sideways(control: SettingsParts.Control, event: androidx.compose.ui.input.key.KeyEvent, step: (Boolean) -> Unit, pick: (Int) -> Unit): Boolean {
    val right = when (event.key) { Key.DirectionRight -> true; Key.DirectionLeft -> false; else -> return false }
    val down = event.type == KeyEventType.KeyDown
    when (control) {
        is SettingsParts.Control.Steps -> if (down && (if (right) control.more else control.less)) step(right)
        is SettingsParts.Control.Choice -> if (down) SettingsParts.beside(control.on, right, control.words.size)?.let(pick)
        is SettingsParts.Control.Colors -> if (down) SettingsParts.beside(control.on, right, Px.Accents.size)?.let(pick)
        else -> return false
    }
    return true
}

/**
 * The one row of Settings (PR-SCREEN-6): its icon, its name, how it stands now, a mark only when something in it needs
 * the player, and at the right one control. The highlight stands on the row; A, or a tap, presses its button or flips its
 * switch, and left and right move what has minus and plus, choices or colors. A row with nothing to press does nothing.
 */
@Composable
internal fun SetRow(id: String, row: SettingsParts.Row, press: () -> Unit = {}, step: (Boolean) -> Unit = {}, pick: (Int) -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val control = row.control
    val spoken = listOf(row.name, row.says.joinToString(", ") { it.strong + it.rest }, row.mark?.spoken.orEmpty()).filter { it.isNotEmpty() }.joinToString(", ")
    Row(
        Modifier.place("row:$id").fillMaxWidth().highlight(focused, RowCorner).pixelPanel(Px.Card, corner = RowCorner)
            .semantics { contentDescription = spoken }
            .onPreviewKeyEvent { sideways(control, it, step, pick) }
            .clickable(interactionSource = source, indication = null) { if (row.pressable) press() }
            .heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(row.icon, 20.dp, Px.Dim)
        Text(row.name, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, lineHeight = 16.sp, modifier = Modifier.width(RowNameWidth))
        Column(Modifier.weight(1f)) {
            for (said in row.says) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (said.storage != null) PixelIcon(said.storage, 14.dp, Px.Dim)
                // The words wrap: nothing is cut with dots.
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Ink)); append(said.strong); pop()
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Dim)); append(said.rest); pop()
                    },
                    fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp,
                )
            }
        }
        // The mark has its place whether or not there is one, so no row is laid out otherwise than the next.
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { row.mark?.let { SignMark(it, 22.dp) } }
        Box(Modifier.widthIn(min = 104.dp), contentAlignment = Alignment.CenterEnd) {
            when (control) {
                SettingsParts.Control.None -> Unit
                SettingsParts.Control.Arrow -> PixelIcon(PxIcon.Right, 14.dp, Px.Dim)
                is SettingsParts.Control.Button -> Box(Modifier.widthIn(min = 104.dp).pixelPanel(Px.PanelHi, shadow = false, corner = ChipCorner).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(control.word, color = Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1)
                }
                // The knob stands on the side it is switched to.
                is SettingsParts.Control.Switch -> Box(Modifier.size(42.dp, 22.dp).pixelPanel(if (control.on) Px.Accent else Px.PanelHi, shadow = false, borderWidth = 0.dp, corner = PillCorner).padding(3.dp), contentAlignment = if (control.on) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.size(16.dp).drawBehind { drawCircle(if (control.on) Px.OnAccent else Px.Dim) })
                }
                is SettingsParts.Control.Steps -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StepKey(plus = false, lit = control.less) { step(false) }
                    StepKey(plus = true, lit = control.more) { step(true) }
                }
                is SettingsParts.Control.Choice -> Row(Modifier.pixelPanel(Px.PanelHi, shadow = false, corner = PillCorner).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    control.words.forEachIndexed { at, word ->
                        val on = at == control.on
                        Box(
                            Modifier.widthIn(min = 76.dp).drawBehind { if (on) drawRoundRect(Px.Accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
                                .semantics { contentDescription = word; selected = on }.focusProperties { canFocus = false }
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { pick(at) }.padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(word, color = if (on) Px.OnAccent else Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1) }
                    }
                }
                is SettingsParts.Control.Colors -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Px.Accents.forEachIndexed { at, color ->
                        val on = at == control.on
                        Box(
                            Modifier.size(28.dp).drawBehind {
                                drawCircle(color, radius = size.minDimension / 2 - if (on) 4.dp.toPx() else 0f)
                                if (on) drawCircle(Px.Ink, radius = size.minDimension / 2 - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                            }.semantics { contentDescription = ACCENT_NAMES.getOrElse(at) { "Color" }; selected = on }.focusProperties { canFocus = false }
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { pick(at) },
                        )
                    }
                }
            }
        }
    }
}

private val ACCENT_NAMES = listOf("Orange", "Pink", "Yellow", "Green", "Blue", "Indigo", "Purple", "White")

/** Minus or plus, at the right of a row. One that cannot go further is dimmed, and a tap on it does nothing. */
@Composable
private fun StepKey(plus: Boolean, lit: Boolean, onClick: () -> Unit) {
    val ink = if (lit) Px.Ink else Px.Dim.copy(alpha = 0.35f)
    Box(
        Modifier.size(46.dp, 34.dp).pixelPanel(Px.PanelHi, shadow = false, corner = ChipCorner)
            .semantics { contentDescription = if (plus) "Plus" else "Minus" }.focusProperties { canFocus = false }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = lit, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(14.dp).drawBehind {
            val w = 2.5.dp.toPx()
            drawRect(ink, androidx.compose.ui.geometry.Offset(0f, (size.height - w) / 2), androidx.compose.ui.geometry.Size(size.width, w))
            if (plus) drawRect(ink, androidx.compose.ui.geometry.Offset((size.width - w) / 2, 0f), androidx.compose.ui.geometry.Size(w, size.height))
        })
    }
}

/** The name of a page, at the right of its bar: a floating piece that is not pressed. */
@Composable
internal fun NamePiece(name: String) {
    BarPiece { Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp)) }
}

/**
 * The rows of a page of Settings, under its bar (PR-SCREEN-5): they scroll up and down where they do not fit, under the
 * floating pieces and with room for the bottom card. [first] is the row the highlight stands on as the page opens;
 * come back to, the page has it where it stood.
 */
@Composable
internal fun RowsUnderBar(first: String?, content: @Composable ColumnScope.() -> Unit) {
    val place = LocalPlace.current
    val shownNow = LocalShown.current
    androidx.compose.runtime.SideEffect { place?.first = first?.let { "row:$it" } }
    LaunchedEffect(shownNow, first != null) { if (shownNow && first != null && place?.last?.value == null) place?.ask = "row:$first" }
    val foot = if (LocalFramed.current) LocalFoot.current else 0.dp
    UnderPieces(top = BarHeight + CardGap, bottom = foot) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), verticalArrangement = Arrangement.spacedBy(RowGap), content = content)
    }
}

/** What Android has allowed the app, read again every moment the page is shown: only what is still to allow is listed. */
@Composable
private fun permissionsToAllow(tick: Int): List<SettingsParts.Permission> {
    val context = LocalContext.current
    return remember(tick) {
        listOfNotNull(
            SettingsParts.Permission.FILES.takeIf { !Engine.hasAllFilesAccess() },
            SettingsParts.Permission.BACKGROUND.takeIf { !context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) },
            SettingsParts.Permission.NOTIFICATIONS.takeIf { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED },
            SettingsParts.Permission.OVER_APPS.takeIf { !Feedback.canShowPill(context) },
            SettingsParts.Permission.USAGE.takeIf { !Foreground.allowed(context) },
        )
    }
}

/**
 * Settings (PR-SCREEN-5): the third tab. Its first page is six rows, one for each part, each saying how the part stands;
 * a row opens its part, a page of rows of its own with Back and "Settings" in the bar and the part's name on the right.
 * What cannot be undone asks first, in the one warning (PR-SCREEN-4).
 */
@Composable
fun SettingsScreen(engine: Engine, open: (String) -> Unit, runSetup: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val shownNow = LocalShown.current
    LaunchedEffect(shownNow) { while (shownNow) { delay(1_500); tick++ } }
    val app = Uri.parse("package:${context.packageName}")
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val toAllow = permissionsToAllow(tick)
    val unlocked = remember(tick) { ProtectedAccess.paired(context) }
    val installed = remember(tick / 4) { engine.installedHere().filter { Emulators.synced(it.emulator.id) } }
    val appStorage = remember(tick / 4, unlocked) { unlocked || installed.any { engine.appStorage(it.emulator.id) } }

    // The part that is open, or none on the first page.
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    // Every device that has sent a save, by what the server says of the saves it holds. Asked once the part is opened.
    val devices by produceState<List<SettingsParts.Device>?>(null, part == SettingsParts.SERVER, store.paired) {
        value = if (part != SettingsParts.SERVER || !store.paired) null else withContext(Dispatchers.IO) {
            runCatching { engine.devicesSending().map { SettingsParts.Device(it.name ?: "Another device", savedLong(it.lastSave), it.id == store.deviceId) } }.getOrNull()
        }
    }
    val facts = remember(tick, snapshot, library.games, toAllow, unlocked, appStorage, devices, Px.dark, Px.Accent) {
        val roots = engine.library.romsRoots
        SettingsParts.Facts(
            paired = store.paired, address = store.serverUrl, found = installed.size, appStorage = appStorage, unlocked = unlocked,
            folders = roots.map { root -> SettingsParts.Folder(root.name, SettingsParts.removable(root.path), library.games.count { it.here && it.local?.path?.startsWith(root.path + "/") == true }) },
            dark = Px.dark, color = Px.Accents.indexOf(Px.Accent), toAllow = toAllow,
            statesOn = engine.statesOn, diskoOn = !store.flag("openOff"), kept = engine.versionsKept,
            devices = devices, version = Engine.appVersion(context), library = SettingsParts.libraryPage() != null,
        )
    }
    val place = LocalPlace.current
    val now = part
    val rows = if (now == null) SettingsParts.first(facts) else SettingsParts.part(now, facts)
    fun id(row: SettingsParts.Row) = if (now == null) row.id else now + "/" + row.id
    // A part opens with the highlight on its first row; B goes back to the six rows, with the highlight on the row that was opened.
    fun openPart(name: String) { place?.body = null; place?.ask = "row:" + name + "/" + SettingsParts.part(name, facts).first().id; part = name }
    fun closePart() { place?.body = null; place?.ask = "row:$now"; part = null }
    BackHandler(enabled = now != null && shownNow) { closePart() }
    // A smaller number of earlier saves asks once, at the first press of minus, and not again while the player stays in the part.
    var askedFewer by remember(now) { mutableStateOf(false) }

    val press: (SettingsParts.Row) -> Unit = { row ->
        when {
            now == null -> openPart(row.id)
            now == SettingsParts.SERVER -> when (row.id) {
                "Address" -> open(SettingsParts.SERVER_PAGE)
                // The server's own pages open in the device's browser, never inside the app (PR-SETUP-3).
                "Website" -> { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.serverUrl))) } }
                else -> Unit
            }
            now == SettingsParts.EMULATORS -> when (row.id) {
                "App storage" -> open(SettingsParts.UNLOCK_PAGE)
                "Save states" -> { engine.statesOn = !engine.statesOn; tick++ }
                // Disko over an open emulator (PR-DISKO-1): on unless switched off. Syncing goes on either way.
                "Disko" -> { store.setFlag("openOff", !store.flag("openOff")); tick++ }
                else -> Unit
            }
            now == SettingsParts.GAMES -> { if (row.id == "Set up game library") SettingsParts.libraryPage()?.let(open) else open(SettingsParts.FOLDER_PAGE) }
            now == SettingsParts.PERMISSIONS -> when (SettingsParts.Permission.entries.firstOrNull { it.word == row.id }) {
                SettingsParts.Permission.FILES -> { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)) } }
                SettingsParts.Permission.BACKGROUND -> { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) } }
                SettingsParts.Permission.NOTIFICATIONS -> askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                SettingsParts.Permission.OVER_APPS -> { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } }
                SettingsParts.Permission.USAGE -> { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
                null -> Unit
            }
            now == SettingsParts.MORE -> when (row.id) {
                "Setup" -> { store.setupDone = false; runSetup() }
                // The app forgets the server, and nothing else: it stays where it is, and says that no server is connected.
                "Sign out" -> Warnings.ask(SettingsParts.SIGN_OUT) { kotlin.concurrent.thread { engine.disconnect(); tick++ } }
                "Erase everything" -> Warnings.ask(SettingsParts.ERASE) { kotlin.concurrent.thread { engine.eraseEverything() } }
                "About" -> open(SettingsParts.ABOUT_PAGE)
                else -> Unit
            }
            else -> Unit
        }
    }
    val step: (SettingsParts.Row, Boolean) -> Unit = { row, up ->
        if (now == SettingsParts.EMULATORS && row.id == "Earlier saves") {
            val to = SettingsParts.keptAfter(engine.versionsKept, up)
            if (up || askedFewer) { engine.versionsKept = to; tick++ }
            // The row still shows the number as it was while the warning is up.
            else Warnings.ask(SettingsParts.KEEP_FEWER) { askedFewer = true; engine.versionsKept = to; tick++ }
        }
    }
    val pick: (SettingsParts.Row, Int) -> Unit = { row, at ->
        // The look changes at once.
        if (row.id == "Theme") Px.choose(store, light = at == 1) else if (row.id == "Color") Px.Accents.getOrNull(at)?.let { Px.choose(store, color = it) }
    }

    Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.key(now) {
            RowsUnderBar(rows.firstOrNull()?.let(::id)) {
                for (row in rows) androidx.compose.runtime.key(id(row)) { SetRow(id(row), row, { press(row) }, { step(row, it) }, { pick(row, it) }) }
            }
        }
        // Inside a part the bar holds no tabs: Back with "Settings", and the part's name on the right. LB and RB do nothing there.
        if (now == null) TopBar({ Section.SETTINGS }) else PageBar("Settings", { closePart() }, right = { NamePiece(now) })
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

/** How many earlier saves of a game can be kept. */
internal val KEPT_AMOUNTS = SettingsParts.KEPT
internal fun fewerVersions(now: Int): Int = SettingsParts.keptAfter(now, up = false)

/** The game a row of Activity opens, by the name the row gives. Two games of one name are left out: the row does not say which it was (PR-MATCH-2). */
internal fun byName(entries: List<Entry>): Map<String, Entry> = entries.groupBy { it.title }.filterValues { all -> all.distinctBy { it.belongs }.size == 1 }.mapValues { it.value.last() }

/** The four choices under the bar of Activity (PR-SCREEN-2): always there, the chosen one marked. */
@Composable
private fun ShowChoices(on: ActivityRows.Show, pick: (ActivityRows.Show) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (one in ActivityRows.Show.entries) {
            val here = one == on
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Box(
                Modifier.place(ActivityRows.choiceId(one)).height(ChoiceHeight).highlight(focused, PillCorner, onAccent = here).pixelPanel(if (here) Px.Accent else Px.Card, border = if (here) Color.Transparent else Px.Rim, shadow = false, corner = PillCorner)
                    .semantics { contentDescription = one.word; selected = here }
                    .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { pick(one) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(one.word, color = if (here) Px.OnAccent else Px.Ink, fontFamily = HeadFont, fontSize = 13.sp, maxLines = 1) }
        }
    }
}

private val ChoiceHeight = 32.dp

/** The mark of a row of Activity, in its place; a row without one keeps the place empty. */
@Composable
private fun RowMark(mark: ActivityRows.Mark?, spoken: String) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        when (mark) {
            ActivityRows.Mark.UP -> SignMark(Sign.UP, 22.dp, spoken = spoken)
            ActivityRows.Mark.DOWN -> SignMark(Sign.DOWN, 22.dp, spoken = spoken)
            ActivityRows.Mark.DONE -> SignMark(Sign.SYNCED, 22.dp, spoken = spoken)
            ActivityRows.Mark.WRONG -> SignMark(Sign.NEEDS, 22.dp, spoken = spoken)
            // An earlier save that was put back: the plain mark, neither a move nor a problem.
            ActivityRows.Mark.RESTORED -> SignTone.QUIET.colors().let { (circle, shape) -> Box(Modifier.size(22.dp).drawBehind { drawCircle(circle) }, contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Restore, 14.dp, shape) } }
            null -> Unit
        }
    }
}

/**
 * One row of Activity (PR-SCREEN-6): on the left what it is about (a game's cover, or the emulator's or the app's mark),
 * then the name and one line under it, and on the right what happened, its mark and the time. The layout is the same for
 * every kind of row. No row has a button: one about a game or an emulator opens it, and any other does nothing.
 */
@Composable
private fun ActivityRow(engine: Engine, row: ActivityRows.Row, line: String, entry: Entry?, logo: androidx.compose.ui.graphics.ImageBitmap?, press: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val told = row.told
    val name = if (told.kind.of == ActivityRows.Of.GAME) shortTitle(told.name) else told.name
    val time = remember(told.at) { ActivityRows.time(told.at) }
    Row(
        Modifier.place(row.id).fillMaxWidth().highlight(focused, RowCorner).pixelPanel(Px.Card, corner = RowCorner)
            .semantics { contentDescription = listOf(name, line, row.word, time).filter { it.isNotEmpty() }.joinToString(", ") }
            .clickable(interactionSource = source, indication = null, onClick = press)
            .heightIn(min = 62.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp, 50.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
            when (told.kind.of) {
                ActivityRows.Of.GAME -> {
                    val cover by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, entry?.key) { value = if (entry == null) null else withContext(Dispatchers.IO) { engine.library.cover(entry) } }
                    val picture = cover
                    if (picture != null) androidx.compose.foundation.Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter)
                    else Box(Modifier.fillMaxSize().background(Px.PanelHi), contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Cart, 22.dp, Px.Dim) }
                }
                ActivityRows.Of.EMULATOR ->
                    if (logo != null) androidx.compose.foundation.Image(logo, contentDescription = null, modifier = Modifier.size(38.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
                    else Box(Modifier.fillMaxSize().background(Px.PanelHi), contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Pad, 24.dp, Px.Dim) }
                ActivityRows.Of.SERVER -> PixelLogo(34.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(name, color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp)
            if (line.isNotEmpty()) Text(line, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 17.sp)
        }
        Text(row.word, color = if (told.kind.problem) Px.Need else Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, maxLines = 1, softWrap = false)
        RowMark(told.kind.mark, row.word)
        Text(time, color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(86.dp))
    }
}

/**
 * Activity (PR-SCREEN-2): the second tab, the record of what the app did. Under the bar stand the four choices, always
 * there; under them the rows, by day, the newest first, scrolling under the floating pieces. Nothing is settled here:
 * what still needs the player is in the bottom card. The whole sentences are in the logs that can be shared.
 */
@Composable
fun HistoryScreen(engine: Engine, open: (String) -> Unit) {
    val snapshot by engine.snapshot.collectAsState()
    val library by engine.library.flow.collectAsState()
    val states by engine.states.collectAsState()
    val entries = rememberEntries(engine)
    val shownNow = LocalShown.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(shownNow) { while (shownNow) { delay(4_000); tick++ } }
    val log = remember(snapshot, library.games, tick) { engine.activity.entries() }
    // The choice is kept while the app stays open; Activity opens on "All".
    val kept = remember { sticky("activity:show", ActivityRows.Show.ALL.name) }
    var show by remember { mutableStateOf(ActivityRows.Show.entries.firstOrNull { it.name == kept.value } ?: ActivityRows.Show.ALL) }
    val days = remember(log, show) { ActivityRows.days(log, show) }
    val named = remember(entries) { byName(entries) }
    val found = remember(tick / 8) { engine.installedHere() }
    val saveFile: (String) -> String? = { game -> snapshot.statuses.filter { it.title == game && it.path != null && !Engine.onCard(it.platform) }.map { it.path!!.substringAfterLast('/') }.distinct().singleOrNull() }
    val stateFile: (String, String) -> String? = { game, slot -> states.filter { it.title == game && it.slot == slot && it.path != null }.map { it.path!!.substringAfterLast('/') }.distinct().singleOrNull() }
    // A row whose game is no longer on the handheld cannot be pressed.
    val gameRoute: (String) -> String? = { game -> named[game]?.takeIf { it.game?.here == true }?.let { gamePage(it.key, engine.library.pageOwner(it)) } }
    val emulatorOf: (String) -> String? = { label -> found.firstOrNull { it.label == label }?.emulator?.id }

    val place = LocalPlace.current
    val first = ActivityRows.first(days, show)
    androidx.compose.runtime.SideEffect { place?.first = first }
    // The highlight is always on something: the first row as the page opens, or the choices when there is none.
    LaunchedEffect(shownNow) { if (shownNow && place?.last?.value == null) place?.ask = first }

    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        if (days.isEmpty()) Box(Modifier.fillMaxSize().padding(top = BarHeight + ChoiceHeight + CardGap * 2, bottom = foot), contentAlignment = Alignment.Center) {
            Text("No activity", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
        }
        else UnderPieces(top = BarHeight + ChoiceHeight + CardGap, bottom = foot) { padding ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(RowGap - 2.dp)) {
                for ((day, rows) in days) {
                    // A day's heading scrolls with its rows.
                    item(key = day.toString()) { Text(ActivityRows.heading(day), color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 6.dp)) }
                    items(rows.size, key = { day.toString() + "/" + it + "/" + rows[it].id }) { at ->
                        val row = rows[at]
                        val route = ActivityRows.route(row.told, gameRoute, emulatorOf)
                        ActivityRow(
                            engine, row, ActivityRows.line(row.told, saveFile, stateFile),
                            entry = named[row.told.name].takeIf { row.told.kind.of == ActivityRows.Of.GAME },
                            logo = found.firstOrNull { it.label == row.told.name }?.icon.takeIf { row.told.kind.of == ActivityRows.Of.EMULATOR },
                        ) { route?.let(open) }
                    }
                }
            }
        }
        // The four choices stay in place while the rows scroll under them.
        Column(Modifier.fillMaxWidth()) {
            TopBar({ Section.ACTIVITY })
            ShowChoices(show) { show = it; kept.value = it.name }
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
                // The server that is connected. Another one can be connected only after Sign out, in Settings.
                PixelCard(Modifier.fillMaxWidth()) {
                    StageRow("Connected", SettingsParts.address(engine.store.serverUrl), lead = { Badge(PxIcon.Check, Tone.FINE, 26.dp) })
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
