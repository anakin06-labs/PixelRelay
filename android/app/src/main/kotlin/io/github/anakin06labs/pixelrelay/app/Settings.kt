package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.launch

/** A page reached from another: a back button, a title, then the content. */
@Composable
fun Page(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(ContentTop - BarHeight)) {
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
            .heightIn(min = 36.dp).padding(horizontal = 9.dp, vertical = 4.5.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(icon, 13.5.dp, if (done == false) Px.Need else Px.Dim)
        Column(Modifier.weight(1f)) {
            Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            if (value.isNotEmpty()) Text(value, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        when {
            done == true -> PixelIcon(PxIcon.Check, 12.dp, Px.Ink)
            action == "On" || action == "Off" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(action, color = if (action == "On") Px.Ink else Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                // The knob stands on the side it is switched to.
                Box(Modifier.size(28.5.dp, 15.dp).pixelPanel(if (action == "On") Px.Accent else Px.PanelHi, shadow = false, borderWidth = 0.dp).padding(2.5.dp), contentAlignment = if (action == "On") Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.size(10.5.dp).background(if (action == "On") Px.OnAccent else Px.Dim))
                }
            }
            done == false && action != null -> Text(action, color = Px.Need, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            action in setOf("Open", "Change", "Manage") -> PixelIcon(PxIcon.Right, 10.5.dp, Px.Dim)
            action != null -> Text(action, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        }
    }
}

/** How round a row of Settings and of Activity is, and how wide the place of a row's name is. */
internal val RowCorner = Look.RowCorner
private val RowNameWidth: Dp @Composable get() = if (LocalTight.current) 124.dp else 178.dp
internal val RowGap = Look.RowGap

/** Left or right on a row with minus and plus, with choices or with colors (PR-SCREEN-7): left is minus, right is plus. Any other row lets the press pass. */
private fun sideways(control: SettingsParts.Control, event: androidx.compose.ui.input.key.KeyEvent, step: (Boolean) -> Unit, pick: (Int) -> Unit): Boolean {
    val right = when (event.key) { Key.DirectionRight -> true; Key.DirectionLeft -> false; else -> return false }
    val down = event.type == KeyEventType.KeyDown
    when (control) {
        is SettingsParts.Control.Steps -> if (down && (if (right) control.more else control.less)) step(right)
        is SettingsParts.Control.Choice -> if (down) SettingsParts.beside(control.on, right, control.words.size)?.let(pick)
        is SettingsParts.Control.Diskos -> if (down) SettingsParts.beside(control.on, right, control.words.size)?.let(pick)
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
internal fun SetRow(id: String, row: SettingsParts.Row, press: () -> Unit = {}, step: (Boolean) -> Unit = {}, pick: (Int) -> Unit = {}, /** How high it is at least. */ high: androidx.compose.ui.unit.Dp = 46.dp) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // A permission was just allowed: its row can be pressed no more, and the highlight stays on it.
    val place = LocalPlace.current; val could = remember { booleanArrayOf(row.pressable) }
    if (could[0] != row.pressable) { could[0] = row.pressable; if (focused) androidx.compose.runtime.SideEffect { place?.ask = "row:$id" } }
    val control = row.control
    val spoken = listOf(row.name, row.says.joinToString(", ") { it.strong + it.rest }).filter { it.isNotEmpty() }.joinToString(", ")
    Row(
        Modifier.place("row:$id").fillMaxWidth().rowCard(focused)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
            .onPreviewKeyEvent { sideways(control, it, step, pick) }
            .rowPress(source, row.pressable, press, on = (control as? SettingsParts.Control.Switch)?.on)
            .heightIn(min = high).padding(horizontal = 12.dp, vertical = if (control is SettingsParts.Control.Colors || control is SettingsParts.Control.Diskos) 1.dp else 5.5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.5.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(row.icon, 16.dp, Px.Dim)
        RowName(row.name, Modifier.width(RowNameWidth))
        // The mark stands directly before the words it marks.
        row.mark?.let { SignMark(it, 18.dp) }
        Column(Modifier.weight(1f)) {
            for (said in row.says) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // The words wrap: nothing is cut with dots.
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Ink)); append(said.strong); pop()
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Dim)); append(said.rest); pop()
                    },
                    fontFamily = AppFont, fontSize = Look.Body, lineHeight = 16.sp, modifier = if (said.end.isEmpty()) Modifier else Modifier.weight(1f),
                )
                if (said.end.isNotEmpty()) Text(said.end, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Body, lineHeight = 16.sp, maxLines = 1, softWrap = false)
            }
        }
        if (control != SettingsParts.Control.None) Box(Modifier.widthIn(min = 78.5.dp), contentAlignment = Alignment.CenterEnd) {
            when (control) {
                SettingsParts.Control.None -> Unit
                SettingsParts.Control.Arrow -> PixelIcon(PxIcon.Right, 10.5.dp, Px.Dim)
                is SettingsParts.Control.Button -> RowButton(control.word, red = control.red)
                SettingsParts.Control.Busy -> Box(Modifier.width(78.dp)) { WorkingBar() }
                SettingsParts.Control.Turning -> Box(Modifier.width(78.dp), contentAlignment = Alignment.Center) { WorkingCircle() }
                SettingsParts.Control.Allowed -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PxIcon.Check, 10.5.dp, Px.Dim); Words("Allowed", Look.Body, color = Px.Dim, lines = 1)
                }
                is SettingsParts.Control.Switch -> RowSwitch(control.on)
                is SettingsParts.Control.Steps -> Row(horizontalArrangement = Arrangement.spacedBy(4.5.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepKey(plus = false, lit = control.less) { step(false) }
                    // As wide for one figure as for two: the keys do not move.
                    if (control.number.isNotEmpty()) Words(control.number, Look.Line, Modifier.width(24.dp), bold = true, lines = 1, align = androidx.compose.ui.text.style.TextAlign.Center)
                    StepKey(plus = true, lit = control.more) { step(true) }
                }
                is SettingsParts.Control.Choice -> Segments {
                    control.words.forEachIndexed { at, word ->
                        Segment(word, at == control.on, Modifier.focusProperties { canFocus = false }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { pick(at) })
                    }
                }
                is SettingsParts.Control.Diskos -> Segments {
                    control.words.forEachIndexed { at, word ->
                        DiskoSegment(control.of, at, word, at == control.on, Modifier.focusProperties { canFocus = false }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { pick(at) })
                    }
                }
                is SettingsParts.Control.Colors -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Px.Accents.forEachIndexed { at, color ->
                        val on = at == control.on
                        Box(
                            Modifier.swatch(color, on).semantics { contentDescription = ACCENT_NAMES.getOrElse(at) { "Color" }; selected = on }.focusProperties { canFocus = false }
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { pick(at) },
                        )
                    }
                }
            }
        }
    }
}

/** One choice of Disko's page: himself, as he is with it. On the accent he stands on a dark ground, or his own color would be lost in it. */
@Composable
private fun DiskoSegment(of: SettingsParts.Control.Diskos.Look, at: Int, word: String, on: Boolean, modifier: Modifier) {
    val starts = of == SettingsParts.Control.Diskos.Look.STARTS
    Box(
        Modifier.size(if (starts) 57.dp else 48.dp, 36.dp).drawBehind { if (on) drawRoundRect(Px.Accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }
            .semantics { contentDescription = word; selected = on }.then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box((if (on) Modifier.background(Color(0xFF17130F), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)) else Modifier).padding(horizontal = 3.5.dp, vertical = 1.5.dp), contentAlignment = Alignment.Center) {
            when {
                of == SettingsParts.Control.Diskos.Look.SIZE -> StillDisko(listOf(16.dp, 21.dp, 27.dp)[at])
                of == SettingsParts.Control.Diskos.Look.CLEAR -> StillDisko(23.dp, Modifier.graphicsLayer { alpha = OpenDisko.CLEAR[at]; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen })
                at == 0 -> StillDisko(23.dp)
                else -> Box(Modifier.size(5.dp, 25.dp).background(if (on || Px.dark) Color(0xFFB9B5B0) else Color(0xFF77736E), androidx.compose.foundation.shape.RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp)))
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
        Modifier.size(43.dp, 30.dp).pixelPanel(Px.Card, border = Px.Border, shadow = false, corner = Look.Button)
            .semantics { contentDescription = if (plus) "Plus" else "Minus" }.focusProperties { canFocus = false }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = lit, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(10.5.dp).drawBehind {
            val w = 2.dp.toPx()
            drawRect(ink, androidx.compose.ui.geometry.Offset(0f, (size.height - w) / 2), androidx.compose.ui.geometry.Size(size.width, w))
            if (plus) drawRect(ink, androidx.compose.ui.geometry.Offset((size.width - w) / 2, 0f), androidx.compose.ui.geometry.Size(w, size.height))
        })
    }
}

/** The name of a page, at the right of its bar: a floating piece that is not pressed. */
@Composable
internal fun NamePiece(name: String) {
    BarPiece { Text(name, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Line, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp)) }
}

/**
 * The rows of a page of Settings, under its bar (PR-SCREEN-5): they scroll up and down where they do not fit, under the
 * floating pieces and with room for the bottom card. [first] is the row the highlight stands on as the page opens;
 * come back to, the page has it where it stood.
 */
@Composable
internal fun RowsUnderBar(first: String?, gap: androidx.compose.ui.unit.Dp = RowGap, content: @Composable ColumnScope.() -> Unit) {
    val place = LocalPlace.current
    val shownNow = LocalShown.current
    androidx.compose.runtime.SideEffect { place?.first = first?.let { "row:$it" } }
    LaunchedEffect(shownNow, first != null) { if (shownNow && first != null && place?.last?.value == null) place?.ask = "row:$first" }
    val foot = if (LocalFramed.current) LocalFoot.current else 0.dp
    UnderPieces(top = ContentTop, bottom = foot) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), verticalArrangement = Arrangement.spacedBy(gap), content = content)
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
    val lockedCount = remember(tick / 4, unlocked) { if (unlocked) 0 else installed.count { engine.needsUnlock(it.emulator.id) } }

    // The part that is open, or none on the first page.
    var part by rememberSaveable { mutableStateOf(SettingsParts.MORE.takeIf { engine.store.flag(Engine.OPEN_MORE) }) }
    LaunchedEffect(Unit) { engine.store.setFlag(Engine.OPEN_MORE, false) }
    // A part another page leads to.
    val wanted = openPart.value
    // Back leads from it to the page it was opened from.
    var from by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wanted, shownNow) { if (wanted != null && shownNow) { part = wanted; from = true; openPart.value = null } }
    // Every device that has sent a save, by what the server says of the saves it holds. Asked once the part is opened.
    var devicesSaid by remember { mutableStateOf(LookEnd.FINE) }
    // Help begins as it is each time it is opened.
    var noBrowser by remember(part) { mutableStateOf(false) }
    var logs by remember(part) { mutableStateOf<SettingsParts.Logs>(SettingsParts.Logs.Ready) }
    val signOut = androidx.compose.runtime.rememberCoroutineScope()
    val refused = remember(snapshot) { engine.refused }
    val devices by produceState<List<SettingsParts.Device>?>(null, part == SettingsParts.SERVER, store.paired, refused) {
        val answer = if (part != SettingsParts.SERVER || !store.paired) null else withContext(Dispatchers.IO) {
            runCatching { engine.devicesSending().map { SettingsParts.Device(it.name ?: "Another device", savedLong(it.lastSave), it.id == store.deviceId) } }
        }
        value = answer?.getOrNull(); devicesSaid = answer?.exceptionOrNull()?.let(LookEnd::of) ?: LookEnd.FINE
    }
    val facts = remember(tick, snapshot, library.games, library.known, toAllow, unlocked, lockedCount, appStorage, devices, devicesSaid, noBrowser, logs, Px.dark, Px.Accent) {
        val roots = engine.library.shownRoots
        SettingsParts.Facts(
            paired = store.paired, address = store.serverUrl, found = installed.size, appStorage = appStorage, unlocked = unlocked, lockedCount = lockedCount,
            folders = roots.map { root -> SettingsParts.Folder(root.name, SettingsParts.removable(root.path), library.games.count { it.here && it.local?.path?.startsWith(root.path + "/") == true }) }, gamesKnown = library.known,
            dark = Px.dark, color = Px.Accents.indexOf(Px.picked), toAllow = toAllow,
            statesOn = engine.statesOn, diskoOn = !store.flag("openOff"), kept = engine.versionsKept,
            diskoLeft = store.flag(OpenDisko.LEFT), diskoEdge = store.flag(OpenDisko.STARTS_AT_EDGE), diskoSize = OpenDisko.choice(store, OpenDisko.SIZE), diskoClear = OpenDisko.choice(store, OpenDisko.CLEARNESS),
            devices = devices, devicesSaid = devicesSaid, noBrowser = noBrowser, logs = logs, version = Engine.appVersion(context), library = SettingsParts.libraryPage() != null, refused = refused,
        )
    }
    val place = LocalPlace.current
    val now = part
    val rows = if (now == null) SettingsParts.first(facts) else SettingsParts.part(now, facts)
    fun id(row: SettingsParts.Row) = if (now == null) row.id else now + "/" + row.id
    // A part opens with the highlight on its first row; B goes back to the seven rows, with the highlight on the row that was opened.
    fun openPart(name: String) { place?.ask = "row:" + name + "/" + SettingsParts.part(name, facts).first().id; part = name }
    fun closePart() {
        // Disko's page is behind a row of Emulators, and leads back to that row.
        if (now == SettingsParts.DISKO) { place?.ask = "row:" + SettingsParts.EMULATORS + "/" + SettingsParts.DISKO; part = SettingsParts.EMULATORS; return }
        // Left as it is, the page goes away whole: a part taken down first would let the highlight fall on the page beneath.
        if (from) return open(ONE_UP)
        place?.ask = "row:$now"; part = null
    }
    BackHandler(enabled = now != null && shownNow) { closePart() }
    // The bottom card leaves out what a row of the open part says with the same button.
    if (shownNow) androidx.compose.runtime.SideEffect { SettingsParts.shown = now }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { SettingsParts.shown = null } }
    // A smaller number of earlier saves asks once, at the first press of minus, and not again while the player stays in the part.
    var askedFewer by remember(now) { mutableStateOf(false) }

    // Set below: a press on a row of choices takes the next one, and after the last the first.
    val picks = remember { arrayOfNulls<(SettingsParts.Row, Int) -> Unit>(1) }
    val press: (SettingsParts.Row) -> Unit = { row ->
        when {
            row.choices != null -> row.choices!!.let { (count, on) -> picks[0]?.invoke(row, (on + 1) % count) }
            now == null -> openPart(row.id)
            now == SettingsParts.SERVER -> when (row.id) {
                "Connect" -> open(SettingsParts.SERVER_PAGE)
                // The server page of one that refuses this device connects that one again. Another takes its place as with "Use another": the app signs out first, and asks.
                "Address" -> if (!engine.refused) open(SettingsParts.SERVER_PAGE) else Warnings.ask(SettingsParts.SIGN_OUT) { signOut.launch { withContext(Dispatchers.IO) { engine.disconnect() }; tick++; open(SettingsParts.SERVER_PAGE) } }
                // The server's own pages open in the device's browser, never inside the app (PR-SETUP-3).
                "Server website" -> { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.serverUrl))) } }
                else -> Unit
            }
            now == SettingsParts.EMULATORS -> when (row.id) {
                "App storage" -> open(SettingsParts.UNLOCK_PAGE)
                "Save states" -> { engine.statesOn = !engine.statesOn; tick++ }
                "Disko" -> openPart(SettingsParts.DISKO)
                else -> Unit
            }
            // Disko over an open emulator (PR-DISKO-1): on unless switched off. Syncing goes on either way.
            now == SettingsParts.DISKO -> { if (row.id == "Show Disko") { store.setFlag("openOff", !store.flag("openOff")); tick++ } }
            now == SettingsParts.GAMES -> { if (row.id == "Set up game library") SettingsParts.libraryPage()?.let(open) else open(SettingsParts.folderPage(row.id, engine.library.shownRoots.map { it.path })) }
            now == SettingsParts.PERMISSIONS -> when (SettingsParts.Permission.entries.firstOrNull { it.word == row.id }) {
                SettingsParts.Permission.FILES -> { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)) } }
                SettingsParts.Permission.BACKGROUND -> { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) } }
                SettingsParts.Permission.NOTIFICATIONS -> askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                SettingsParts.Permission.OVER_APPS -> { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } }
                SettingsParts.Permission.USAGE -> { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
                null -> Unit
            }
            now == SettingsParts.HELP -> when (row.id) {
                // The page of questions opens in the device's browser (PR-SCREEN-5.6).
                "Questions" -> noBrowser = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Release.QUESTIONS))) }.isFailure
                // The logs are handed, as one file, to Android's own page for sharing. Gathering them asks the server a question
                // and looks into folders, so it is done off the screen's own thread.
                "Logs" -> {
                    logs = SettingsParts.Logs.Preparing
                    kotlin.concurrent.thread {
                        runCatching { Diag.bundle(context, engine) }
                            .onSuccess { file -> runCatching { Diag.share(context, file) }.onFailure { Diag.error("the page for sharing", it) }; logs = SettingsParts.Logs.Ready }
                            .onFailure { Diag.error("the file of the logs", it); logs = SettingsParts.Logs.NotMade(Diag.full(it)) }
                    }
                }
                else -> Unit
            }
            now == SettingsParts.MORE -> when (row.id) {
                "Setup" -> { MainActivity.setupOpen.value = true; runSetup() }
                // The app forgets the server, and nothing else: it stays where it is, and says that no server is connected.
                "Sign out" -> if (!store.paired) open(SettingsParts.SERVER_PAGE) else Warnings.ask(SettingsParts.SIGN_OUT) { kotlin.concurrent.thread { engine.disconnect(); tick++ } }
                "Reset app" -> Warnings.ask(SettingsParts.RESET) { kotlin.concurrent.thread { engine.eraseEverything() } }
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
            else Warnings.ask(SettingsParts.keepFewer(to)) { askedFewer = true; engine.versionsKept = to; tick++ }
        }
    }
    val pick: (SettingsParts.Row, Int) -> Unit = { row, at ->
        if (now == SettingsParts.DISKO) {
            when (row.id) {
                "Side" -> store.setFlag(OpenDisko.LEFT, at == 0)
                "Starts as" -> store.setFlag(OpenDisko.STARTS_AT_EDGE, at == 1)
                "Size" -> store.setText(OpenDisko.SIZE, at.toString())
                "Transparency" -> store.setText(OpenDisko.CLEARNESS, at.toString())
            }
            tick++
        }
        // The look changes at once.
        else if (row.id == "Theme") Px.choose(store, light = at == 1) else if (row.id == "Color") Px.Accents.getOrNull(at)?.let { Px.choose(store, color = it) }
    }

    picks[0] = pick

    Box(Modifier.fillMaxSize()) {
        androidx.compose.runtime.key(now) {
            RowsUnderBar(rows.firstOrNull()?.let(::id), gap = if (now == null) Look.PartGap else RowGap) {
                for (row in rows) androidx.compose.runtime.key(id(row)) { SetRow(id(row), row, { press(row) }, { step(row, it) }, { pick(row, it) }, high = if (now == null) Look.PartHeight else 46.dp) }
            }
        }
        // Inside a part the bar holds no tabs: Back with "Settings", and the part's name on the right. LB and RB do nothing there.
        // Disko's page is behind Emulators and leads back there. A part opened from Activity leads back to that: Back is the arrow alone.
        if (now == null) TopBar({ Section.SETTINGS }) else PageBar(if (now == SettingsParts.DISKO) SettingsParts.EMULATORS else "Settings".takeIf { !from }, { closePart() }, emulator = false, right = { NamePiece(now) })
    }
}

/** How many earlier saves of a game can be kept. */
internal val KEPT_AMOUNTS = SettingsParts.KEPT
internal fun fewerVersions(now: Int): Int = SettingsParts.keptAfter(now, up = false)

/** A part of Settings that another page leads to: Settings opens it and forgets it. */
internal val openPart = mutableStateOf<String?>(null)

/** In the place of a page: back to the one this was opened from, as it was left. */
internal const val ONE_UP = "up"

/**
 * The games the rows of Activity are about, by the server's number of each. One with a save in a second emulator, or with its file
 * here twice, stands there more than once: the one with its file is what the row opens.
 */
internal fun byRom(engine: Engine, entries: List<Entry>): Map<Long, Entry> =
    entries.mapNotNull { one -> (one.game?.rom?.id ?: one.status?.let(engine::romIdOf))?.let { it to one } }.groupBy({ it.first }, { it.second })
        .mapValues { (_, all) -> all.lastOrNull { it.game?.here == true } ?: all.last() }

/**
 * "Filter" in the bar of Activity (PR-SCREEN-2), where Home has Search and View: Y or a tap opens its menu. While rows are
 * left out it says which choice is on. Then, and while its menu is open, it is filled with the accent as a chosen tab is:
 * the see-through look belongs to the highlight alone.
 */
@Composable
private fun FilterPiece(on: ActivityRows.Show, opened: Boolean, press: () -> Unit) {
    val word = ActivityRows.filterWord(on); val chosen = on != ActivityRows.Show.ALL; val lit = chosen || opened
    SidePiece {
        Row(
            Modifier.byButton().fillMaxSize().semantics { contentDescription = if (chosen) "Filter: $word" else word }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = press),
            horizontalArrangement = Arrangement.spacedBy(PieceNear, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelIcon(PxIcon.Filter, 14.dp, Px.Ink)
            // Filled as a tab is, and as large as one: the letter stands beside it, as LB and RB stand beside the tabs.
            // The longest word has the room at its sides that a tab's has.
            Box(Modifier.widthIn(min = tabWidth()).height(FillHeight).drawBehind { if (lit) drawRoundRect(Px.Accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                Text(word, color = if (lit) Px.OnAccent else Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
            KeyCap(PadKey.Y)
        }
    }
}

/**
 * The menu of "Filter": the three choices, a tick on the one that is on. The highlight is in it from the moment it is open
 * and stays in it: up and down go along the choices, A picks one, B or a tap beside it closes it and changes nothing.
 */
@Composable
private fun FilterMenu(on: ActivityRows.Show, pick: (ActivityRows.Show) -> Unit, close: () -> Unit) {
    val place = LocalPlace.current
    var at by remember { mutableStateOf(on) }
    LaunchedEffect(Unit) { place?.ask = ActivityRows.choiceId(on) }
    androidx.activity.compose.BackHandler { close() }
    // Not over the bar: a tap on another tab goes there.
    Box(Modifier.fillMaxSize().padding(top = BarHeight).focusProperties { canFocus = false }.semantics { contentDescription = "Close" }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close))
    androidx.compose.runtime.CompositionLocalProvider(LocalHighlightPage provides "filter") {
        Box(Modifier.fillMaxSize().padding(top = ContentTop), contentAlignment = Alignment.TopEnd) {
            Column(
                Modifier.width(sideWidth()).pixelPanel(Px.PanelLow, corner = Look.RowCorner).padding(5.dp)
                    .onPreviewKeyEvent { event ->
                        val step = when (event.key) { Key.DirectionDown -> true; Key.DirectionUp -> false; Key.DirectionLeft, Key.DirectionRight -> return@onPreviewKeyEvent true; else -> return@onPreviewKeyEvent false }
                        if (event.type == KeyEventType.KeyDown) { at = ActivityRows.beside(at, step); place?.ask = ActivityRows.choiceId(at) }
                        true
                    },
            ) {
                for (one in ActivityRows.Show.entries) {
                    val source = remember { MutableInteractionSource() }
                    val focused by source.collectIsFocusedAsState()
                    Row(
                        Modifier.place(ActivityRows.choiceId(one)).fillMaxWidth().height(32.dp).highlight(focused, Look.RowCorner)
                            .semantics { contentDescription = one.word; selected = one == on }
                            .clickable(interactionSource = source, indication = null, role = Role.RadioButton) { pick(one) }.padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(one.word, color = if (focused || one == on) Px.Ink else Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Body, maxLines = 1, modifier = Modifier.weight(1f))
                        if (one == on) PixelIcon(PxIcon.Check, 14.dp, Px.Accent)
                    }
                }
            }
        }
    }
}

/** The mark of a row of Activity, in its place; a row without one keeps the place empty. */
@Composable
private fun RowMark(mark: ActivityRows.Mark?, spoken: String) {
    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
        when (mark) {
            ActivityRows.Mark.UP -> SignMark(Sign.UP, 16.5.dp, spoken = null)
            ActivityRows.Mark.DOWN -> SignMark(Sign.DOWN, 16.5.dp, spoken = null)
            ActivityRows.Mark.DONE -> SignMark(Sign.SYNCED, 16.5.dp, spoken = null)
            ActivityRows.Mark.WRONG -> SignMark(Sign.NEEDS, 16.5.dp, spoken = null)
            // An earlier save that was put back: the plain mark, neither a move nor a problem.
            ActivityRows.Mark.RESTORED -> SignTone.QUIET.colors().let { (circle, shape) -> Box(Modifier.size(16.5.dp).drawBehind { drawCircle(circle) }, contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Restore, 10.5.dp, shape) } }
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
private fun ActivityRow(engine: Engine, row: ActivityRows.Row, line: String, /** The name of a save's file, with which the line ends. */ file: String, entry: Entry?, logo: androidx.compose.ui.graphics.ImageBitmap?, /** What stands in the place of what happened for a moment: its emulator is not installed. */ instead: String?, /** Opens what the row is about; null for a row that leads nowhere. */ press: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val told = row.told
    val name = if (told.kind.of == ActivityRows.Of.GAME) shortTitle(told.name) else told.name
    val time = remember(told.at) { ActivityRows.time(told.at) }
    Row(
        Modifier.place(row.id).fillMaxWidth().rowCard(focused)
            .semantics(mergeDescendants = true) { contentDescription = listOf(name, line, instead ?: row.word, time).filter { it.isNotEmpty() }.joinToString(", ") }
            .rowPress(source, press != null, { press?.invoke() })
            .heightIn(min = 46.5.dp).padding(horizontal = 9.dp, vertical = 4.5.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(31.5.dp, 37.5.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(5.5.dp)), contentAlignment = Alignment.Center) {
            when (told.kind.of) {
                ActivityRows.Of.GAME -> {
                    val cover by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, entry?.key) { value = if (entry == null) null else withContext(Dispatchers.IO) { engine.library.cover(entry) } }
                    val picture = cover
                    if (picture != null) androidx.compose.foundation.Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter)
                    else Box(Modifier.fillMaxSize().background(Px.PanelHi), contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Cart, 16.5.dp, Px.Dim) }
                }
                ActivityRows.Of.EMULATOR ->
                    if (logo != null) androidx.compose.foundation.Image(logo, contentDescription = null, modifier = Modifier.size(28.5.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)))
                    else Box(Modifier.fillMaxSize().background(Px.PanelHi), contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Pad, 18.dp, Px.Dim) }
                ActivityRows.Of.SERVER -> PixelLogo(25.5.dp)
                ActivityRows.Of.FOLDER -> Box(Modifier.fillMaxSize().background(Px.PanelHi), contentAlignment = Alignment.Center) { PixelIcon(PxIcon.Folder, 16.5.dp, Px.Dim) }
            }
        }
        Column(Modifier.weight(1f)) {
            OneLine(name, focused, size = Look.Name)
            if (line.isNotEmpty()) if (file.isEmpty()) OneLine(line, focused, size = Look.Small, color = Px.Dim, bold = false)
            // Too long, its middle gives way and its end stays, as at Disko and on the bottom card.
            else OneLine(line, focused, size = Look.Small, color = Px.Dim, bold = false, keeps = fileEnd(file))
        }
        Text(instead ?: row.word, color = if (instead != null) Px.Dim else if (told.kind.problem) Px.Need else Px.Ink, fontFamily = AppFont, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
        if (instead == null) RowMark(told.kind.mark, row.word)
        Text(time, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(65.dp))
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
    val entries = rememberEntries(engine)
    val shownNow = LocalShown.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(shownNow) { while (shownNow) { delay(4_000); tick++ } }
    val log = remember(snapshot, library.games, tick) { engine.activityHere() }
    // The choice is kept while the app stays open; Activity opens on "All".
    val kept = remember { sticky("activity:show", ActivityRows.Show.ALL.name) }
    var show by remember { mutableStateOf(ActivityRows.Show.entries.firstOrNull { it.name == kept.value } ?: ActivityRows.Show.ALL) }
    val days = remember(log, show) { ActivityRows.days(log, show) }
    val games = remember(entries) { byRom(engine, entries) }
    val found = remember(tick / 8) { engine.installedHere() }
    // The names of the files of the saves and save states that are here, by the emulator and the game's number, and a state by its slot too.
    val states by engine.states.collectAsState()
    val files by produceState(emptyMap<String, String>(), snapshot, library.games, states) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                engine.saveFiles() + states.filter { it.romId != null && it.path != null }.groupBy({ movedKey(stateOwner(it), it.romId!!) + "/" + it.slot }, { it.path!!.substringAfterLast('/') })
                    .mapNotNull { (key, names) -> names.distinct().singleOrNull()?.let { key to it } }
            }.getOrDefault(value)
        }
    }
    fun fileOf(told: ActivityRows.Told): String {
        val key = movedKey(told.about.emulator ?: return "", told.about.rom ?: return "")
        return files[if (told.state != null) key + "/" + told.state else key].orEmpty()
    }
    // The game's page in the emulator it was played in; a game that is not here is under that emulator's "On server".
    val gameRoute: (Long, String?) -> String? = { rom, emulator ->
        val entry = games[rom]; val owner = emulator ?: entry?.let { engine.library.pageOwner(it) }
        if (entry?.game?.here == true) gamePage(entry.key, owner) else owner?.takeIf { id -> found.any { it.emulator.id == id }  }?.let { HomePage.route(it) }
    }
    // The row that was pressed and leads nowhere, for as long as it says why.
    var notHere by remember { mutableStateOf<String?>(null) }
    var saidAt by remember { mutableIntStateOf(0) }
    LaunchedEffect(saidAt) { if (notHere != null) { delay(3_000); notHere = null } }
    fun go(told: ActivityRows.Told, to: String) {
        if (told.kind.of == ActivityRows.Of.SERVER) openPart.value = SettingsParts.SERVER
        if (told.kind.of == ActivityRows.Of.FOLDER) openPart.value = SettingsParts.GAMES
        if (told.kind.of == ActivityRows.Of.GAME) BottomCards.emulatorOf(to)?.let { sticky("emu:$it:games", "").value = EmulatorPage.Tab.SERVER.id }
        open(to)
    }

    val place = LocalPlace.current
    val first = ActivityRows.first(days)
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    // The menu is open, and the row the highlight comes back to from it.
    var menu by remember { mutableStateOf(false) }
    val before = remember { arrayOfNulls<String>(1) }
    fun openMenu() { before[0] = place?.last?.value; menu = true }
    fun closeMenu() { menu = false; place?.ask = before[0] ?: first }
    LaunchedEffect(shownNow) { if (!shownNow && menu) { menu = false; before[0]?.let { place?.last?.value = it } } }
    OnPad(PadKey.Y) { if (menu) closeMenu() else openMenu() }
    // Another choice is a list of its own: from its top, with the highlight on its first row.
    val chosen = remember { arrayOf(show) }
    LaunchedEffect(show) { if (chosen[0] != show) { chosen[0] = show; list.scrollToItem(0); place?.ask = first } }
    androidx.compose.runtime.SideEffect { place?.first = if (menu) ActivityRows.choiceId(show) else first }
    // The highlight is always on something: the first row as the page opens.
    LaunchedEffect(shownNow) { if (shownNow && place?.last?.value == null) place?.ask = first }

    Box(Modifier.fillMaxSize()) {
        val foot = LocalFoot.current
        if (days.isEmpty()) Box(Modifier.fillMaxSize().padding(top = ContentTop, bottom = foot), contentAlignment = Alignment.Center) {
            Text("No activity", color = Px.Dim, fontFamily = AppFont, fontSize = 12.5.sp)
        }
        else UnderPieces(top = ContentTop, bottom = foot) { padding ->
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(RowGap)) {
                for ((day, rows) in days) {
                    // A day's heading scrolls with its rows.
                    item(key = day.toString()) { Text(ActivityRows.heading(day), color = Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, top = 4.5.dp)) }
                    items(rows.size, key = { day.toString() + "/" + rows[it].id }) { at ->
                        val row = rows[at]
                        val route = ActivityRows.route(row.told, gameRoute) { id -> found.any { it.emulator.id == id } }
                        ActivityRow(
                            engine, row, ActivityRows.line(row.told, fileOf(row.told)), fileOf(row.told),
                            entry = row.told.about.rom?.let(games::get),
                            logo = found.firstOrNull { it.emulator.id == row.told.about.emulator }?.icon.takeIf { row.told.kind.of == ActivityRows.Of.EMULATOR },
                            instead = Engine.NOT_INSTALLED.takeIf { notHere == row.id },
                            // About an emulator that is not installed: nothing is opened, and that is said on the row for a moment.
                            press = if (row.told.about.emulator?.let(engine::gone) == true) ({ notHere = row.id; saidAt++ }) else route?.let { to -> { go(row.told, to) } },
                        )
                    }
                }
            }
        }
        if (menu) FilterMenu(show, pick = { if (it == show) closeMenu() else { menu = false; show = it; kept.value = it.name } }, close = { closeMenu() })
        TopBar({ Section.ACTIVITY }) { FilterPiece(show, menu) { if (menu) closeMenu() else openMenu() } }
    }
}

/** One of Android's own settings pages, opened at one line of it. */
fun settingsAt(action: String, line: String): Intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    .putExtra(":settings:fragment_args_key", line)
    .putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", line) })

