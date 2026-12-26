package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * How things stand, said by the home page itself in one line above the emulators (SCREEN-2, DISKO-3): the first of these
 * that is so. The page does not lean on the mascot to tell it: his mood shows the same, and his words wait for a press.
 * Formal, one sentence, and never more than was looked at.
 */
object HomeStatus {
    enum class Kind { NEEDS, WORKING, WAITING, WELL, QUIET }
    data class Line(val kind: Kind, val text: String, val button: String? = null, /** The newest save that moved, after the sentence. */ val last: String? = null)

    /** What a problem of the look means, in the page's own words. */
    fun problem(problem: String): String = when {
        problem.startsWith("Offline") -> "Server cannot be reached. Saves stay on this device."
        "no longer accepts" in problem -> "The server asks for this device to be connected again."
        "settings cannot be read" in problem -> "RetroArch's settings cannot be read. Open RetroArch once."
        problem == Engine.RETROARCH_TROUBLE -> "RetroArch's saves could not be read. It is tried again."
        else -> "A saves folder cannot be reached. Check the SD card."
    }

    fun of(
        transferring: String?, paused: Boolean, stuck: Engine.Tile?, running: Boolean, progress: Engine.Progress?, problem: String?,
        blockedBy: String?, tiles: List<Engine.Tile>, last: Moved?, time: (Long) -> String,
    ): Line {
        val newest = last?.let { (if (it.count > 1) "${it.count} saves" else it.title) + (if (it.arrived) " downloaded" else " uploaded") + ", " + time(it.atMillis) }
        return when {
            transferring != null -> Line(Kind.WORKING, transferring)
            paused -> Line(Kind.WAITING, "Sync is paused.", "Resume")
            stuck != null -> Line(Kind.NEEDS, "${stuck.name}: ${stuck.words}", "Open")
            // Work under way is said as work, with the emulator in hand and how far, never as a bare word (SCREEN-2).
            running && progress != null -> Line(Kind.WORKING, if (progress.step >= progress.of) "Checking save states." else "Checking ${progress.name}. Emulator ${progress.step} of ${progress.of}.")
            running -> Line(Kind.WORKING, "Checking saves.")
            problem != null -> Line(Kind.WAITING, problem(problem))
            blockedBy != null -> Line(Kind.NEEDS, "A newer save is ready. Close $blockedBy to receive it.")
            tiles.isEmpty() -> Line(Kind.QUIET, "No emulator found.")
            // Nothing is called synced that was not looked at and found so: one emulator still to be told leaves the sentence out.
            tiles.all { it.mark == Engine.Mark.SYNCED || it.words == "Off" } && tiles.any { it.mark == Engine.Mark.SYNCED } -> Line(Kind.WELL, "All saves are synced.", last = newest)
            // A game the server lacks keeps its save on this device: with one of those, not every save is synced, and that is said.
            tiles.all { it.mark == Engine.Mark.SYNCED || it.mark == Engine.Mark.OFF || it.words == "Off" } && tiles.any { it.mark == Engine.Mark.SYNCED || it.mark == Engine.Mark.OFF } ->
                Line(Kind.WELL, "Synced, except games that are not on the server.", last = newest)
            tiles.none { it.mark == Engine.Mark.SYNCED } && tiles.any { it.words == "Save once to start" } -> Line(Kind.QUIET, "Syncing starts at the first save.")
            else -> Line(Kind.QUIET, newest?.let { "Last: $it" }.orEmpty())
        }
    }

    /** The lines of Activity that say a save or a save state moved: the newest first. */
    private val MOVED = Regex(": (uploaded|newer save downloaded|downloaded|state \\S+ (uploaded|downloaded))$")
    fun moves(entries: List<Pair<Long, String>>, most: Int = 3): List<Pair<Long, String>> = entries.filter { MOVED.containsMatchIn(it.second) }.take(most)
}

/** The home page's one line on how things stand: its mark, the sentence, the newest save that moved, and a button when there is something to do. */
@Composable
fun StatusLine(line: HomeStatus.Line, modifier: Modifier = Modifier, act: (() -> Unit)? = null) {
    if (line.text.isEmpty()) return
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).pixelPanel(Px.Panel, shadow = false, borderWidth = 2.dp).padding(horizontal = 12.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(line.text, line.last).joinToString(" ") },
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (line.kind) {
                HomeStatus.Kind.NEEDS -> MarkIcon(Engine.Mark.NEEDS, 22.dp)
                HomeStatus.Kind.WORKING -> Working(22.dp)
                HomeStatus.Kind.WELL -> MarkIcon(Engine.Mark.SYNCED, 22.dp)
                HomeStatus.Kind.WAITING -> PixelIcon(PxIcon.Alert, 20.dp, Px.Dim)
                HomeStatus.Kind.QUIET -> PixelIcon(PxIcon.Clock, 20.dp, Px.Dim)
            }
        }
        // The sentence and the newest save take the room there is; the button, when there is one, stands at the end of the line.
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(line.text, color = if (line.kind == HomeStatus.Kind.NEEDS) Px.Need else Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (line.last != null) Text("Last: " + line.last, color = Px.Dim, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
        if (line.button != null && act != null) PixelButton(line.button, act, compact = true)
    }
}

/** The newest saves and save states that moved, under the emulators: what came and what went, by game, with when. Nothing to press. */
@Composable
fun LatestMoves(moves: List<Pair<Long, String>>, time: (Long) -> String, modifier: Modifier = Modifier) {
    if (moves.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("LATEST", color = Px.Dim, fontFamily = HeadFont, fontSize = 13.sp)
        for ((at, said) in moves) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // The game by the name its cards carry, not by its file's.
            val text = said.substringBeforeLast(": ").let(::shortTitle) + ": " + said.substringAfterLast(": ")
            Text(time(at), color = Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 18.sp, maxLines = 1)
            Text(text, color = Px.Ink, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
