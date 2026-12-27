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
private fun KeptRow(name: String, count: Int?, path: String, note: String? = null, noteColor: Color = Px.Dim, action: String? = null, primary: Boolean = false, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = Px.Ink, fontFamily = HeadFont, fontSize = 16.sp)
                if (count != null) Text(count.toString(), color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp)
            }
            if (path.isNotEmpty()) Text(path, style = TechText, color = Px.Ink)
            if (note != null) Text(note, color = noteColor, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp)
        }
        if (action != null) PixelButton(action, onClick, primary = primary)
    }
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

/** True for an emulator whose save states the app syncs. */
fun hasStates(id: String): Boolean = id == Engine.RETROARCH || StateLines.of(id) != null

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
        // A device with no games yet: a new folder, on the storage of their choice (PR-GAME-1).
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
                // What Scan found is on the page itself, where the button was pressed (PR-DISKO-3, PR-GAME-1).
                Text(if (different) "Updated" else "Nothing new", color = Px.Ink, fontFamily = BodyFont, fontSize = 19.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PixelButton("Scan", scan, primary = roots.isEmpty(), enabled = !scanning, icon = PxIcon.Search, autoFocus = if (next != null && roots.isEmpty()) Unit else null)
            PixelButton("Add", { picker.launch(null) }, primary = false, icon = PxIcon.Folder)
        }
    }
}
