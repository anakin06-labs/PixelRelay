package io.github.anakin06labs.pixelrelay.app

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.anakin06labs.pixelrelay.core.RowGroup
import io.github.anakin06labs.pixelrelay.core.RowKind
import io.github.anakin06labs.pixelrelay.core.SaveRows
import io.github.anakin06labs.pixelrelay.core.PairingStart
import io.github.anakin06labs.pixelrelay.core.PairingStatus
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveScanner
import io.github.anakin06labs.pixelrelay.core.Systems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** How many steps setup has. Welcome, the server, access, the games, and what the app found (R105). */
const val SETUP_STEPS = 6

/** The file that sets a server up on a Windows PC, as it is named inside the app and when handed over. */
private const val HELPER = "PixelRelay-Server-Setup.cmd"

fun backgroundAllowed(context: Context): Boolean = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

/**
 * First-run setup, led by the mascot, the same on a first device and an added one (R105): what the app is,
 * the server the saves are kept on, what Android has to allow, where the games are, and then the app looks
 * for every emulator's saves and says what it found. Nothing is asked about an emulator, and no saves folder
 * is picked: an emulator whose saves are not found waits for its first save, and is picked up then.
 */
@Composable
fun Onboarding(engine: Engine, refresh: Int, startPage: Int? = null, changed: () -> Unit) {
    val context = LocalContext.current
    val store = engine.store
    val files = remember(refresh) { Engine.hasAllFilesAccess() }
    val background = remember(refresh) { backgroundAllowed(context) }
    val paired = remember(refresh) { store.paired }
    var index by rememberSaveable {
        mutableIntStateOf(
            startPage?.coerceIn(0, SETUP_STEPS - 1) ?: when {
                store.flag("fromStart") || (!paired && !files && store.savesFolder == null) -> 0
                !paired -> 1
                !files || !background -> 2
                engine.library.romsRoots.isEmpty() -> 3
                else -> 4
            },
        )
    }
    // A page opened from a step: the guide to a server, an emulator's links, its unlock, a folder to pick.
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val finish = {
        // An emulator not found yet is left undecided: it is picked up at its first save (R10).
        store.setupDone = true
        store.setFlag("fromStart", false)
        engine.activity.add("Setup finished.")
        SyncService.ensureRunning(context)
        engine.library.refresh()
        changed()
    }
    val leave = { sub = null; changed() }
    sub?.let { page ->
        BackHandler { leave() }
        FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding)) {
            val id = page.substringAfter(':', "")
            when (page.substringBefore(':')) {
                "guide" -> ServerGuide(leave)
                "unlock" -> PairingScreen(engine, id.ifEmpty { null }, leave)
                "folders" -> FoldersScreen(engine, leave)
                "browse" -> BrowsePage(engine, id, leave)
                "server" -> ServerScreen(engine, leave)
                else -> EmulatorLinkPage(engine, id, { sub = it }, leave)
            }
        } }
        return
    }
    BackHandler(enabled = index > 0) { index-- }
    val back: @Composable () -> Unit = { if (index > 0) PixelButton("Back", { index-- }, primary = false, icon = PxIcon.Left) else Spacer(Modifier.width(1.dp)) }

    FitToScreen { Box(Modifier.fillMaxSize().padding(PagePadding)) {
        when (index) {
            0 -> Welcome { index = 1 }
            1 -> ServerStep(engine, refresh, back, { sub = "guide" }, changed) { index = 2 }
            2 -> AccessStep(refresh, back, changed) { index = 3 }
            3 -> FoldersScreen(engine, {}, step = 4, backButton = back) { index = 4 }
            4 -> ServerGamesPage(engine, back) { index = 5 }
            else -> FoundPage(engine, back, finish)
        }
    } }
}

/**
 * Setup's games step (R106): how many games the server holds, and this device's games it lacks, by the folder each
 * goes in on the server. A server is filled from the PC, in bulk; Scan has it look again. Nothing here is required:
 * a game only on this device can be uploaded from it at any time (R92, R97).
 */
@Composable
private fun ServerGamesPage(engine: Engine, back: @Composable () -> Unit, next: () -> Unit) {
    var gap by remember { mutableStateOf<Library.ServerGap?>(null) }
    var looked by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scanFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { gap = withContext(Dispatchers.IO) { engine.library.refreshNow(); engine.library.serverGap() }; looked = true }
    val lacking = gap?.lacking.orEmpty()
    val missing = lacking.values.sum()
    val held = gap?.serverGames ?: 0L
    fun games(n: Number) = if (n.toLong() == 1L) "1 game" else "%,d games".format(n.toLong())
    val (mood, say) = when {
        scanning -> Mood.WORKING to "Scanning your server."
        !looked -> Mood.WORKING to "Looking at your server."
        gap == null -> Mood.ASLEEP to "I can't reach your server."
        held == 0L && missing == 0 -> Mood.HAPPY to "No games anywhere yet."
        held == 0L -> Mood.ALERT to "Your server has no games yet."
        missing == 0 -> Mood.DONE to "Your server has them all!"
        else -> Mood.HAPPY to "Your server lacks some of yours."
    }
    StagePage(
        mood, say, if (held > 0) Prop.SHELF else Prop.SHELF_EMPTY, "Games", "", step = 5, of = SETUP_STEPS,
        footer = {
            back()
            PixelButton("Next", next, enabled = looked && !scanning, icon = PxIcon.Right, iconAfter = true, autoFocus = if (looked && !scanning) true else null)
        },
    ) {
        StageLabel("Server")
        StageCard(Modifier.fillMaxWidth()) {
            StageRow("Games", if (gap == null) (if (looked) "Not reachable" else "…") else games(held))
            StageRule()
            StageRow("Not on server", if (missing == 0) "None from this device" else games(missing) + " from this device")
        }
        if (missing > 0) {
            // What is missing, by the folder it goes in on the server: the names the server reads, one per console.
            StageLabel("Destination folders")
            StageCard(Modifier.fillMaxWidth()) {
                val shown = lacking.entries.take(5)
                for ((at, entry) in shown.withIndex()) {
                    if (at > 0) StageRule()
                    StageRow("library/roms/" + entry.key, (Systems.of(entry.key)?.name ?: entry.key.uppercase()) + " · " + games(entry.value))
                }
                if (lacking.size > shown.size) { StageRule(); StageRow("+" + (lacking.size - shown.size), "More folders") }
            }
            StageLabel("Add the games")
            StageCard(Modifier.fillMaxWidth()) {
                StageRow("On your PC", if (scanFailed) "The scan could not start" else "Copy the games to these folders, then scan", lineColour = if (scanFailed) Px.Need else Px.Dim) {
                    PixelButton("Scan", {
                        scanning = true; scanFailed = false
                        scope.launch {
                            val done = withContext(Dispatchers.IO) { engine.library.scanServer() }
                            gap = withContext(Dispatchers.IO) { engine.library.serverGap() } ?: gap
                            scanFailed = !done; scanning = false
                        }
                    }, enabled = !scanning, primary = false, icon = PxIcon.Server)
                }
                StageRule()
                StageRow("On this device", "Upload in Games after setup")
            }
        }
    }
}

/**
 * Setup's last step (R105): the app looks for every emulator's saves, in each one's own storage and where the
 * games are, and says what it found. Nothing is asked. One whose saves are not found waits for its first save.
 */
@Composable
private fun FoundPage(engine: Engine, back: @Composable () -> Unit, finish: () -> Unit) {
    var looked by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { engine.sync("setup") } }; looked = true; while (true) { delay(3_000); tick++ } }
    val tiles by androidx.compose.runtime.produceState(emptyList<Engine.Tile>(), tick, looked) { value = withContext(Dispatchers.IO) { engine.tiles().filter { it.words.isNotEmpty() } } }
    val waiting = tiles.filter { it.words == "Save once to start" }
    val found = tiles.filter { it !in waiting && it.words != "Off" }
    val (mood, say) = when {
        !looked -> Mood.WORKING to "Looking for your saves."
        tiles.isEmpty() -> Mood.ASLEEP to "I can't find an emulator."
        found.isEmpty() -> Mood.HAPPY to "Play and save once in each. I'll pick them up."
        waiting.isEmpty() -> Mood.DONE to "Found them all!"
        else -> Mood.HAPPY to "Found ${found.size}. The rest start at their first save."
    }
    StagePage(
        mood, say, if (found.isEmpty()) Prop.SHELF_EMPTY else Prop.SHELF, "Emulators found", "", step = SETUP_STEPS, of = SETUP_STEPS,
        footer = {
            back()
            PixelButton("Done", finish, enabled = looked, icon = PxIcon.Check, iconAfter = true, autoFocus = if (looked) true else null)
        },
    ) {
        // What will go up by itself once setup is finished, said before anything does, with the switch beside it (R92).
        // It stands first, above the list of emulators: below it, it would be out of sight on a small screen.
        val toUpload by androidx.compose.runtime.produceState<Pair<String, Long>?>(null, tick, looked) { value = withContext(Dispatchers.IO) { if (looked && engine.canUpload) engine.playedToUpload() else null } }
        toUpload?.let { (games, bytes) ->
            var on by remember { mutableStateOf(engine.autoUpload) }
            StageLabel("Not on server")
            StageCard(Modifier.fillMaxWidth()) {
                StageRow("Upload played games", games + ", " + size(bytes) + ", over Wi-Fi") {
                    PixelButton(if (on) "On" else "Off", { on = !on; engine.autoUpload = on }, primary = false, icon = PxIcon.Upload)
                }
            }
        }
        if (found.isNotEmpty()) {
            StageLabel("Syncing")
            StageCard(Modifier.fillMaxWidth()) {
                for (tile in found) {
                    if (tile !== found.first()) StageRule()
                    StageRow(tile.name, tile.words, lead = tile.mark?.let { mark -> { MarkIcon(mark, 24.dp) } })
                }
            }
        }
        if (waiting.isNotEmpty()) {
            StageLabel("Waiting for a first save")
            StageCard(Modifier.fillMaxWidth()) {
                for (tile in waiting) {
                    if (tile !== waiting.first()) StageRule()
                    StageRow(tile.name, "Save once in the emulator")
                }
            }
        }
        if (looked) Text("Disko will appear when you open an emulator.", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
    }
}

// ------------------------------------------------------------------------------------- 1. welcome

/** A handheld, for the welcome scene: lit with a game on it, or waiting. */
@Composable
private fun Handheld(lit: Boolean, modifier: Modifier = Modifier) {
    val accent = Px.Accent
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val b = w * 0.03f
        drawRect(Color.Black, Offset(b, b), Size(w, h))
        drawRect(Color.Black, size = size)
        drawRect(Color(0xFF2B2B31), Offset(b, b), Size(w - b * 2, h - b * 2))
        drawRect(Color.Black, Offset(w * 0.28f, h * 0.14f), Size(w * 0.44f, h * 0.72f))
        if (lit) {
            drawRect(accent.copy(alpha = 0.9f), Offset(w * 0.3f, h * 0.18f), Size(w * 0.4f, h * 0.64f))
            drawRect(Color.Black, Offset(w * 0.42f, h * 0.42f), Size(w * 0.07f, h * 0.2f))
            drawRect(Color.White, Offset(w * 0.56f, h * 0.3f), Size(w * 0.05f, h * 0.1f))
        }
        // The pad on the left, two buttons on the right.
        val k = w * 0.035f
        drawRect(Color.Black, Offset(w * 0.11f, h * 0.44f), Size(k * 3, k))
        drawRect(Color.Black, Offset(w * 0.11f + k, h * 0.44f - k), Size(k, k * 3))
        drawRect(if (lit) accent else Color(0xFF55555E), Offset(w * 0.8f, h * 0.54f), Size(k * 1.2f, k * 1.2f))
        drawRect(if (lit) accent else Color(0xFF55555E), Offset(w * 0.87f, h * 0.38f), Size(k * 1.2f, k * 1.2f))
    }
}

/**
 * The first page: the app's name, what it does in four words, and the mascot acting it out. A save
 * leaves one handheld, is kept on the server, and is ready on the next. The server has no name on it.
 */
@Composable
private fun Welcome(start: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PIXELRELAY", color = Px.Ink, fontFamily = ArcadeFont, fontSize = 38.sp, maxLines = 1)
            Box(Modifier.size(width = 18.dp, height = 38.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp))
        }
        Text("Your save follows you.", color = Px.Dim, fontFamily = BodyFont, fontSize = 28.sp, modifier = Modifier.padding(top = 10.dp))
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
            Row(
                Modifier.fillMaxWidth().height(170.dp).drawBehind {
                    floor(if (Px.dark) Color(0x8C000000) else Px.Rim, 3.dp.toPx())
                }.padding(horizontal = 30.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Handheld(true, Modifier.padding(bottom = 4.dp).size(width = 180.dp, height = 96.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                    Column(horizontalAlignment = Alignment.Start) {
                        StageSpeech("I'm Disko.", Modifier.wrapContentWidth(Alignment.Start, unbounded = true), oneLine = true)
                        Mascot(Mood.HAPPY, 72.dp, Modifier.padding(start = 8.dp, bottom = 1.dp))
                    }
                }
                StageProp(Prop.SERVER_ON, Modifier.padding(bottom = 3.dp).size(width = 118.dp, height = 124.dp))
                Box(Modifier.weight(1f))
                Box(Modifier.padding(bottom = 4.dp)) { Handheld(false, Modifier.size(width = 180.dp, height = 96.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 30.dp, end = 30.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                for ((number, words) in listOf("1" to "Save", "2" to "Backup on server", "3" to "Continue anywhere")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(number, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 13.sp)
                        Text(words, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StageSteps(1, SETUP_STEPS)
            PixelButton("Start", start, icon = PxIcon.Right, iconAfter = true, autoFocus = Unit)
        }
    }
}

// --------------------------------------------------------------------------------------- 2. server

/** A QR code for [text], drawn by the app itself. Nothing is sent anywhere to make it. */
@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val matrix = remember(text) { runCatching { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.MARGIN to 1)) }.getOrNull() }
    Canvas(modifier.size(size)) {
        drawRect(Color.White)
        val m = matrix ?: return@Canvas
        val cell = this.size.width / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

/**
 * Finding and connecting to the server, as state the page reads. It keeps looking by itself for as
 * long as the page is open, notices a server that has only just been set up and still waits for its
 * first account, and shows the code to approve. The app never sees the server password.
 */
private class ServerLink(private val engine: Engine, private val context: Context, private val scope: CoroutineScope) {
    var looked by mutableStateOf(false)
    var found by mutableStateOf<List<FoundServer>>(emptyList())
    var typing by mutableStateOf(false)
    var address by mutableStateOf("http://")
    var pairing by mutableStateOf<PairingStart?>(null)
    var chosen by mutableStateOf("")
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    /** Looks until told to stop. With nothing found it searches the whole network; with something found it only asks those again. */
    suspend fun keepLooking() {
        while (true) {
            if (pairing == null && !busy) {
                val known = found
                val now = withContext(Dispatchers.IO) {
                    // A server is shown the moment it answers, not when the whole search is over.
                    if (known.isEmpty()) Discovery.find { server -> if (found.none { it.url == server.url }) found = found + server }
                    else known.mapNotNull { Discovery.look(it.url, 1_500) }.ifEmpty { Discovery.find() }
                }
                found = now
                looked = true
            }
            delay(if (found.isEmpty()) 5_000 else 3_000)
        }
    }

    fun connect(url: String) {
        // An address typed without "http://" is still an address.
        val typed = url.trim().trimEnd('/')
        val clean = if ("://" in typed) typed else "http://$typed"
        val host = runCatching { java.net.URI(clean).host }.getOrNull().orEmpty().lowercase()
        // "localhost" is this handheld, not the computer the server runs on: said plainly, since it works in a browser on that computer.
        if (host == "localhost" || host.startsWith("127.") || host == "::1" || host == "[::1]") {
            message = "Enter the address of the PC, not \"localhost\""
            return
        }
        busy = true
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val server = Discovery.look(clean) ?: return@withContext "No RomM answered at that address."
                if (Discovery.tooOld(server.version)) return@withContext "That is RomM ${server.version}. PixelRelay needs 5.5 or newer."
                if (server.fresh) return@withContext "Make an account on the PC first"
                runCatching { RommClient(clean).startPairing(Engine.deviceIdentifier(context), android.os.Build.MODEL, Engine.appVersion(context)) }
                    .fold({ it }, { "RomM did not start pairing: ${it.message}" })
            }
            busy = false
            if (result is PairingStart) { chosen = clean; pairing = result } else message = result as String
        }
    }

    /** Waits for the code to be approved on the server. Returns true once this device is connected. */
    suspend fun awaitApproval(current: PairingStart): Boolean {
        var wait = current.pollEverySeconds
        while (true) {
            delay(wait * 1000)
            val status = try {
                withContext(Dispatchers.IO) { RommClient(chosen).pollPairing(current.deviceCode) }
            } catch (error: Exception) {
                message = "Connection to the server lost."
                continue
            }
            when (status) {
                PairingStatus.Pending -> message = null
                PairingStatus.SlowDown -> wait += 5
                PairingStatus.Denied -> { message = "The request was refused on the server."; pairing = null; return false }
                PairingStatus.Expired -> { message = "The code expired. Try again."; pairing = null; return false }
                is PairingStatus.Approved -> {
                    withContext(Dispatchers.IO) { engine.connect(chosen, status.token, status.deviceId, status.scopes) }
                    pairing = null
                    return true
                }
            }
        }
    }
}

@Composable
private fun ServerStep(engine: Engine, refresh: Int, back: @Composable () -> Unit, guide: () -> Unit, changed: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = engine.store
    val paired = remember(refresh) { store.paired }
    val link = remember { ServerLink(engine, context, scope) }
    LaunchedEffect(paired) { if (!paired) link.keepLooking() }
    val current = link.pairing
    LaunchedEffect(current?.deviceCode) { if (current != null && link.awaitApproval(current)) changed() }
    val fresh = link.found.filter { it.fresh }
    val ready = link.found.filter { !it.fresh }

    val (mood, say, prop) = when {
        paired -> Triple(Mood.DONE, "Plugged in.", Prop.SERVER_ON)
        current != null -> Triple(Mood.ALERT, "Approve this code.", Prop.SERVER_OFF)
        ready.isNotEmpty() -> Triple(Mood.HAPPY, "Found it.", Prop.SERVER_OFF)
        fresh.isNotEmpty() -> Triple(Mood.HAPPY, "Nearly there.", Prop.SERVER_ON)
        !link.looked -> Triple(Mood.WORKING, "Where's your server?", Prop.SERVER_OFF)
        else -> Triple(Mood.ALERT, "I can't see one yet.", Prop.SERVER_OFF)
    }
    StagePage(
        mood, say, prop, "RomM server", "Where your saves are kept", step = 2, of = SETUP_STEPS,
        footer = { back(); PixelButton("Next", next, enabled = paired, icon = PxIcon.Right, iconAfter = true, autoFocus = paired) },
    ) {
        when {
            paired -> PixelCard(Modifier.fillMaxWidth()) {
                StageRow("Connected", store.serverUrl.orEmpty(), lead = { Badge(PxIcon.Check, Tone.FINE, 26.dp) }, lineColour = Px.Ink)
            }
            current != null -> {
                PixelCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("APPROVE THIS CODE", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                            Text(current.userCode, color = Px.Accent, fontFamily = ArcadeFont, fontSize = 28.sp, letterSpacing = 2.sp)
                            Text("Scan with your phone, or open on your PC:", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
                            Text(current.approvalUrl, style = TechText, color = Px.Ink)
                        }
                        QrCode(current.approvalUrl, 112.dp)
                    }
                    // A phone on a VPN does not reach an address inside the home network. What to do is the part in colour.
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        NeedMark(18.dp)
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                append("Page not loading? ")
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = Px.Need)); append("Turn off VPN"); pop()
                            },
                            color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp,
                        )
                    }
                    StageRule()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PixelButton("Open", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.approvalUrl))) } }, primary = false)
                        PixelButton("Cancel", { link.pairing = null }, primary = false)
                        Text("Waiting…", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                        WorkingBar(Modifier.width(110.dp))
                    }
                }
            }
            else -> {
                for (server in ready) PixelCard(Modifier.fillMaxWidth()) {
                    StageRow("Found on your network", server.url + " · RomM " + server.version, lineColour = Px.Ink) {
                        PixelButton("Connect", { link.connect(server.url) }, enabled = !link.busy, icon = PxIcon.Server, autoFocus = server.url)
                    }
                }
                for (server in fresh) PixelCard(Modifier.fillMaxWidth()) {
                    StageRow("Found your new server", server.url + " · RomM " + server.version, lineColour = Px.Ink)
                    StageRule()
                    StageRow("Make your account on the PC", "Setup then continues") { WorkingBar(Modifier.width(90.dp)) }
                }
                // The two ways forward are on the page from the first moment. Looking goes on behind them, and a server that is found appears above.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PixelCard(Modifier.weight(1f)) {
                        Text("I HAVE A SERVER", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                        Text("Enter the server address", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.height(44.dp))
                        PixelButton("Type", { link.typing = true }, primary = link.found.isEmpty())
                    }
                    PixelCard(Modifier.weight(1f)) {
                        Text("I NEED A SERVER", color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                        Text("Windows PC, about 15 minutes", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.height(44.dp))
                        PixelButton("Guide", guide, primary = link.found.isEmpty())
                    }
                }
                if (link.typing) {
                    PixelField(link.address, { link.address = it }, "http://192.168.1.20:8080", Modifier.fillMaxWidth(), address = true) { if (link.address.length > 8) link.connect(link.address) }
                    PixelButton("Connect", { link.connect(link.address) }, enabled = !link.busy && link.address.length > 8, icon = PxIcon.Server)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    WorkingBar(Modifier.width(110.dp))
                    Text(if (link.busy) "Connecting to the server…" else if (link.found.isEmpty()) (if (link.looked) "Still searching the network…" else "Searching the network…") else "Searching for other servers…", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
                }
            }
        }
        link.message?.let { Text(it, color = Px.Bad, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp) }
    }
}

/** Copies the server helper out of the app into the handheld's Download folder, to be moved to a PC by USB. */
private fun copyHelper(context: Context): Boolean = runCatching {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, HELPER)
        put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
    }
    val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
    resolver.openOutputStream(target)!!.use { out -> context.assets.open(HELPER).use { it.copyTo(out) } }
    true
}.getOrDefault(false)

/** One of the four parts of the server guide: its number and a small picture, what to do, one line on it, and a button when it has one. All four are the same size. */
@Composable
private fun GuideTile(number: String, prop: Prop, name: String, line: String, modifier: Modifier = Modifier, lineColour: Color = Px.Dim, extra: (@Composable () -> Unit)? = null) {
    Row(
        modifier.height(166.dp).padding(end = 4.dp, bottom = 4.dp).pixelPanel(Px.Panel).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberMark(number)
            StageProp(prop, Modifier.size(width = 58.dp, height = 62.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp, lineHeight = 20.sp, maxLines = 1)
            Text(line, color = lineColour, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
            extra?.invoke()
        }
    }
}

/**
 * For someone with no server: what one is, and the four things to do that end with it running on
 * their Windows PC. Each part is an instruction, with a picture and one line that says exactly what
 * happens, so nobody has to know already what a server or "the helper" is.
 */
@Composable
fun ServerGuide(back: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf<Boolean?>(null) }
    StagePage(
        if (copied == true) Mood.DONE else Mood.HAPPY, if (copied == true) "Now plug me into your PC." else "I'll set one up with you.", Prop.SERVER_OFF,
        "Set up a server", "Free, on your own PC, about 15 minutes",
        step = 2, of = SETUP_STEPS,
        footer = { PixelButton("Back", back, primary = false, icon = PxIcon.Left, autoFocus = Unit) },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GuideTile("1", Prop.PC, "Windows PC", "One that stays on while you play", Modifier.weight(1f))
            GuideTile(
                "2", Prop.FILE, "Installer",
                when (copied) {
                    true -> "It is in Download. Move PixelRelay-Server-Setup to the PC"
                    false -> "Not copied. Get it from PixelRelay on GitHub"
                    null -> "Copy it, then move it to the PC by USB"
                },
                Modifier.weight(1f), lineColour = if (copied == false) Px.Need else Px.Dim,
            ) { if (copied != true) PixelButton("Copy", { copied = copyHelper(context) }, compact = true) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GuideTile("3", Prop.SERVER_OFF, "Run it", "Double-click it on the PC. Expect one restart", Modifier.weight(1f))
            GuideTile("4", Prop.SERVER_ON, "Account", "Make it on the PC, then come back here", Modifier.weight(1f))
        }
    }
}

@Composable
fun NumberMark(number: String) {
    Box(Modifier.size(30.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 2.dp), contentAlignment = Alignment.Center) {
        Text(number, color = Px.OnAccent, fontFamily = ArcadeFont, fontSize = 13.sp)
    }
}

// --------------------------------------------------------------------------------------- 3. access

/** One permission: what it is called, what it gives, and the mascot's scene before and after it is given. */
private class Access(
    val name: String, val line: String, val needed: Boolean,
    val before: Triple<Mood, String, Prop>, val after: Triple<Mood, String, Prop>,
    val given: () -> Boolean, val ask: () -> Unit,
)

@Composable
private fun AccessStep(refresh: Int, back: @Composable () -> Unit, changed: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    val app = Uri.parse("package:${context.packageName}")
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refused before: Android no longer asks, so the app's own notification settings are opened.
        if (!granted) runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        changed()
    }
    val list = remember {
        listOf(
            Access(
                "Files", "Read saves and games", true,
                Triple(Mood.ALERT, "It's locked. I can't see your saves.", Prop.DRAWER_LOCKED), Triple(Mood.DONE, "Open. I can see your saves.", Prop.DRAWER_OPEN),
                { Engine.hasAllFilesAccess() }, { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app)) } },
            ),
            Access(
                "Background", "Sync while you play", true,
                Triple(Mood.ASLEEP, "I fall asleep when your game starts.", Prop.SCREEN), Triple(Mood.CARRY, "I'll stay up.", Prop.SCREEN),
                { backgroundAllowed(context) }, { runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)) } },
            ),
            Access(
                "Notifications", "When a save needs a decision", false,
                Triple(Mood.ALERT, "I wave, and nobody sees.", Prop.NONE), Triple(Mood.HAPPY, "I'll send you a note.", Prop.NOTE),
                { context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }, { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) },
            ),
            Access(
                "Display over other apps", "Status overlay", false,
                Triple(Mood.ASLEEP, "I'm stuck behind your game.", Prop.SCREEN), Triple(Mood.HAPPY, "I'll peek over the edge.", Prop.SCREEN),
                { Settings.canDrawOverlays(context) }, { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)) } },
            ),
            Access(
                "Usage access", "Sync as soon as you close a game", false,
                Triple(Mood.ALERT, "You stop, and I wait a minute.", Prop.CLOCK), Triple(Mood.CARRY, "You stop, and I'm off.", Prop.SCREEN_OFF),
                { Foreground.allowed(context) }, { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } },
            ),
        )
    }
    val given = remember(refresh, tick) { list.map { it.given() } }
    val ready = list.indices.all { !list[it].needed || given[it] }
    // The scene is for the row the user is on; on arrival, the first one that still wants them.
    var at by rememberSaveable { mutableIntStateOf(-1) }
    val shown = if (at >= 0) at else given.indexOfFirst { !it }.takeIf { it >= 0 } ?: 0
    val scene = if (given[shown]) list[shown].after else list[shown].before

    StagePage(
        scene.first, scene.second, scene.third, "Access", "", step = 3, of = SETUP_STEPS,
        footer = { back(); PixelButton("Next", next, enabled = ready, icon = PxIcon.Right, iconAfter = true, autoFocus = ready) },
    ) {
        for (needed in listOf(true, false)) {
            StageLabel(if (needed) "Required" else "Optional")
            StageCard(Modifier.fillMaxWidth()) {
                val rows = list.indices.filter { list[it].needed == needed }
                for (i in rows) {
                    val one = list[i]
                    if (i != rows.first()) StageRule()
                    val source = remember { MutableInteractionSource() }
                    StageRow(
                        one.name, one.line,
                        Modifier.onFocusChanged { if (it.hasFocus) at = i }.clickable(interactionSource = source, indication = null) { at = i },
                        lead = if (shown == i) ({ Box(Modifier.size(width = 6.dp, height = 34.dp).pixelPanel(Px.Accent, shadow = false, borderWidth = 0.dp)) }) else ({ Box(Modifier.size(width = 6.dp, height = 34.dp)) }),
                    ) {
                        if (given[i]) Badge(PxIcon.Check, Tone.FINE, 26.dp)
                        else PixelButton("Allow", { at = i; one.ask() }, primary = needed, compact = true)
                    }
                }
            }
        }
    }
}

// The pages that show this ask again every second or two. The folder is read through at most once in ten seconds.
private val countedAt = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Int>>()
private fun counted(folder: java.io.File): Int {
    val now = System.currentTimeMillis()
    countedAt[folder.path]?.takeIf { now - it.first in 0 until 10_000 }?.let { return it.second }
    return runCatching { SaveScanner.scan(folder).saves.map { it.stem.lowercase() }.distinct().size }.getOrDefault(0).also { countedAt[folder.path] = now to it }
}

/** How many saves the app has found for an emulator, as far as it can tell without a sync. */
fun savesFound(engine: Engine, snapshot: Snapshot, found: InstalledEmulator): Int {
    val id = found.emulator.id
    return when {
        id == Engine.RETROARCH -> engine.savesRoot?.let(::counted) ?: 0
        id in Engine.CARD_EMULATORS -> snapshot.statuses.count { Engine.onCard(it.platform) && it.key.endsWith("@$id") }
        else -> SaveSources.under(id).sumOf { source -> snapshot.statuses.count { it.source == source.id && it.path != null } }
    }
}

/** What a picked emulator still wants from the user before its saves can be looked after: the words, and the button. */
fun wantOf(link: Link, found: InstalledEmulator): Pair<String, String>? = when (SaveRows.want(link.core)) {
    "Unlock" -> "Saves are locked by Android" to "Unlock"
    "Connect" -> "No server connected" to "Connect"
    "Choose" -> "Its saves folder cannot be reached" to "Choose"
    else -> null
}

// ---------------------------------------------------------------------------------------- 5. saves

/** What the Saves page says about a folder changed later, inside an emulator. */
const val FOLDER_NOTE = "If you change where an emulator saves, change it here too."

/** The one exception, said with it once RetroArch's folder is taken from its own settings (R17). */
const val RETROARCH_NOTE = "RetroArch's folder is followed automatically."

/**
 * Where the saves are. Saves are in one of two places, and the page is laid out by place: a folder of
 * the user's, always open; or an emulator's own app storage, which Android locks, and which one unlock
 * opens for all of them. An emulator is looked after from the moment the user points at its saves
 * folder, in this app's own browser. Whether an emulator has been set up is never asked: a folder is
 * there to point at, or not.
 *
 * The same page is setup's last step and, afterwards, where emulators are added.
 */
@Composable
fun SavesPage(engine: Engine, refresh: Int, step: Int?, back: @Composable () -> Unit, open: (String) -> Unit, changed: () -> Unit, finish: (() -> Unit)?, up: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by engine.snapshot.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); tick++ } }
    val unlocked = remember(tick, refresh) { ProtectedAccess.paired(context) }
    val lines by androidx.compose.runtime.produceState<List<SaveLine>?>(null, tick, refresh, snapshot) {
        value = withContext(Dispatchers.IO) {
            Emulators.installed(context).filter { Emulators.synced(it.emulator.id) }.map { found ->
                engine.saveLine(context, snapshot, found)
            }
        }
    }
    val soon = remember(refresh, tick / 4) { Emulators.installed(context).filter { !Emulators.synced(it.emulator.id) } }
    val all = lines.orEmpty()
    val folders = all.filter { it.group == RowGroup.FOLDERS }
    val inApp = all.filter { it.group == RowGroup.APP_STORAGE }
    val gated = all.filter { it.group == RowGroup.GATE }
    val roots = remember(tick, refresh) { engine.library.romsRoots }
    val ready = all.count { it.kind == RowKind.READY }
    val needs = all.count { it.kind.needsUser }
    // Flagged for want of a new save: their rows say so here, so the home page need not any more (R18).
    val unseen = all.filter { it.kind == RowKind.READY && engine.useOf(it.found.emulator.id).flagged }
    LaunchedEffect(unseen.map { it.found.emulator.id }) { unseen.forEach { engine.useSeen(it.found.emulator.id) } }
    // What the mascot says is counted from the rows, so it can never say other than they do.
    // Just unlocked: said, shown by an open padlock, and the card it opened is lit and brought into view.
    val justUnlocked = remember(tick, lines) { System.currentTimeMillis() - ProtectedAccess.unlockedAt < 120_000 } && inApp.isNotEmpty() && gated.isEmpty()
    val (mood, say) = when {
        lines == null -> Mood.WORKING to "Looking."
        justUnlocked -> Mood.DONE to "Unlocked!"
        all.isEmpty() && soon.isNotEmpty() -> Mood.ASLEEP to "None I can look after yet."
        all.isEmpty() -> Mood.ASLEEP to "I can't find an emulator."
        needs == 1 -> Mood.ALERT to "One needs you."
        needs > 1 -> Mood.ALERT to "$needs need you."
        roots.isEmpty() -> Mood.ALERT to "I need a games folder first. Go back a step."
        unseen.size == 1 -> Mood.ALERT to "I saw no new save from one."
        unseen.size > 1 -> Mood.ALERT to "I saw no new save from ${unseen.size}."
        ready == 0 -> Mood.HAPPY to "Which do you play?"
        ready == 1 -> Mood.HAPPY to "One it is."
        else -> Mood.HAPPY to "$ready. I'll look after them."
    }
    // Done is where a controller starts only when the page is come to with an emulator already added: it does not take
    // the controller away from the list each time a folder is picked.
    val arrived = remember(lines == null) { ready > 0 }
    StagePage(
        mood, say, if (justUnlocked) Prop.PADLOCK_OPEN else if (ready == 0) Prop.SHELF_EMPTY else Prop.SHELF, "Saves", "",
        step = step, of = SETUP_STEPS, back = up,
        footer = {
            back()
            // Done is never held back for an emulator: unlocking is optional (R12), and one can be added later.
            if (finish != null) PixelButton("Done", finish, enabled = roots.isNotEmpty(), icon = PxIcon.Check, iconAfter = true, autoFocus = if (arrived && roots.isNotEmpty()) true else null)
        },
    ) {
        // Emulators the app cannot look after yet are not listed: there is nothing to do about them here.
        if (lines != null && all.isEmpty()) PixelCard(Modifier.fillMaxWidth()) {
            if (soon.isEmpty()) StageRow("Nothing found", "Install an emulator first") else StageRow("None supported", "")
        }
        val row: @Composable (SaveLine) -> Unit = { line -> SavesFolderRow(engine, line, line.found.label, true, open) { tick++; changed() } }
        val yours: @Composable () -> Unit = {
            if (folders.isNotEmpty()) {
                StageLabel("Your folders")
                StageCard(Modifier.fillMaxWidth()) {
                    for (line in folders) {
                        if (line !== folders.first()) StageRule()
                        row(line)
                        // RetroArch keeps its save states in a folder of their own: a second row, the same kind.
                        if (hasStates(line.found.emulator.id) && line.place != null) {
                            StageRule()
                            StatesFolderRow(engine, line.found.label + " save states", line.found.icon, open, line.found.emulator.id)
                        }
                    }
                }
            }
        }
        val inAppStorage: @Composable () -> Unit = {
            if (inApp.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PxIcon.Key, 14.dp, if (justUnlocked) Px.Accent else Px.Dim)
                    StageLabel("App storage", if (justUnlocked) Px.Accent else Px.Dim)
                }
                StageCard(Modifier.fillMaxWidth(), border = if (justUnlocked) Px.Accent else Px.Rim) {
                    for (line in inApp) {
                        if (line !== inApp.first()) StageRule()
                        row(line)
                    }
                }
            }
        }
        // What an unlock has just opened is put first, where it cannot be missed.
        if (justUnlocked) { inAppStorage(); yours() } else yours()
        // App storage: locked by Android, opened for every emulator at once.
        if (gated.isNotEmpty()) {
            StageLabel("Locked by Android")
            StageCard(Modifier.fillMaxWidth()) {
                StageRow(if (gated.size == 1) "1 emulator" else "${gated.size} emulators", gated.joinToString(", ") { it.found.label }) {
                    // The unlock is for all of them at once, so its page is opened for none of them in particular.
                    PixelButton("Unlock", { open("unlock:") }, primary = false, compact = true)
                }
            }
        }
        if (!justUnlocked) inAppStorage()
        // The app follows the folder it was given and cannot tell that an emulator was pointed elsewhere: said here,
        // once, where the folders are given. See R16 in docs/RULES.md.
        if (all.isNotEmpty()) Text(FOLDER_NOTE + if (engine.chosen(Engine.RETROARCH) && engine.followed(states = false)) " $RETROARCH_NOTE" else "", color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, modifier = Modifier.reachable())
    }
}
