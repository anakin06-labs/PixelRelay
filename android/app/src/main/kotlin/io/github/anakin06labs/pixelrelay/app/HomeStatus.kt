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
 * How things stand, said by the home page itself in one line above the emulators (PR-SCREEN-2, PR-DISKO-3). The app does three
 * things and can be stopped in one way, and the line says which: it is checking; a save is moving; it is synced; or it
 * cannot go on, with the one reason. What is true of a game only (the server does not have it) is its emulator's to say.
 */
object HomeStatus {
    enum class Kind { CHECKING, MOVING, SYNCED, STOPPED }
    data class Line(val kind: Kind, val text: String, val button: String? = null, /** The newest save that moved, after the sentence. */ val last: String? = null)

    /*
     * Every reason is written for someone who has never seen inside the app: what is wrong in their own terms, then what
     * they do about it, or that the app carries on by itself. No word here names a thing only the app knows of.
     */

    /** What a problem of the look means, in the user's words. */
    fun problem(problem: String): String = when {
        problem.startsWith("Offline") -> SERVER_AWAY
        "no longer accepts" in problem -> SERVER_REFUSES
        "settings cannot be read" in problem -> "RetroArch has not been set up. Open RetroArch once."
        problem == Engine.RETROARCH_TROUBLE -> "RetroArch's saves could not be read. The app tries again by itself."
        else -> CARD
    }
    const val SERVER_AWAY = "The server cannot be reached. Saves sync when it is back."
    const val SERVER_REFUSES = "The server has signed this device out. Connect again in Settings."
    const val CARD = "Saves on the SD card cannot be read. Check that the card is in."
    const val FIRST_SAVE = "Nothing to sync yet. Save once in a game and it starts."

    /** Why one emulator's saves are not synced, when no emulator's are: by what its tile says. */
    fun reason(tile: Engine.Tile): String = when (tile.words) {
        "Off" -> "Sync is switched off for every emulator. Switch one on in Settings."
        "Save once to start" -> FIRST_SAVE
        Engine.NEEDS_UNLOCK -> "${tile.name} keeps its saves locked away. Turn on Unlock in Settings."
        Engine.NEEDS_USAGE -> "PixelRelay cannot tell when a game is closed. Allow Usage access in Settings."
        Engine.OUT_OF_REACH -> CARD
        Engine.REFUSED -> SERVER_REFUSES
        Engine.AWAY -> SERVER_AWAY
        else -> "${tile.name}'s saves could not be synced. The app tries again by itself."
    }

    /** A save that waits for the user's answer, by how many games it is. */
    fun choice(stuck: Engine.Tile): String = (stuck.words.substringBefore(' ').toIntOrNull() ?: 1).let { games ->
        if (games == 1) "A save in ${stuck.name} needs your decision. Open it to choose what to keep." else "$games saves in ${stuck.name} need your decision. Open them to choose what to keep."
    }

    fun of(
        moving: String?, paused: Boolean, stuck: Engine.Tile?, running: Boolean, progress: Engine.Progress?, problem: String?,
        blockedBy: String?, tiles: List<Engine.Tile>, last: Moved?, time: (Long) -> String,
    ): Line {
        fun stopped(reason: String, button: String? = null) = Line(Kind.STOPPED, reason, button)
        val checking = Line(Kind.CHECKING, if (progress != null && progress.step < progress.of) "Checking ${progress.name}." else "Checking saves.")
        // Found the same as the server: marked so, or agreeing with it though no save was seen written since.
        fun same(tile: Engine.Tile) = tile.mark == Engine.Mark.SYNCED || tile.mark == Engine.Mark.OFF || tile.words == Engine.LAST_SAVE
        return when {
            moving != null -> Line(Kind.MOVING, moving)
            running -> checking
            // The one reason it cannot go on: the first of these that is so.
            paused -> stopped("Sync is paused.", "Resume")
            stuck != null -> stopped(choice(stuck), "Open")
            problem != null -> stopped(problem(problem))
            blockedBy != null -> stopped("A newer save is ready. Close $blockedBy to receive it.")
            tiles.isEmpty() -> stopped("No emulator that PixelRelay works with is installed.")
            // A save on its way, or an emulator not read yet: the work is not over.
            tiles.any { it.mark == Engine.Mark.GOING || it.mark == null && it.words.isEmpty() } -> checking
            // Nothing is called synced where nothing was found synced: the reason is the first emulator's that has one.
            tiles.none(::same) -> stopped(reason(tiles.firstOrNull { it.words == "Save once to start" } ?: tiles.firstOrNull { it.words != "Off" } ?: tiles.first()))
            else -> Line(Kind.SYNCED, "Synced.", last = last?.let { (if (it.count > 1) "${it.count} saves" else shortTitle(it.title)) + (if (it.arrived) " downloaded" else " uploaded") + ", " + time(it.atMillis) })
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
                HomeStatus.Kind.CHECKING, HomeStatus.Kind.MOVING -> Working(22.dp)
                HomeStatus.Kind.SYNCED -> MarkIcon(Engine.Mark.SYNCED, 22.dp)
                // What the user can settle carries the mark of what needs them; what the app waits out by itself is quiet.
                HomeStatus.Kind.STOPPED -> if (line.button != null) MarkIcon(Engine.Mark.NEEDS, 22.dp) else PixelIcon(PxIcon.Alert, 20.dp, Px.Dim)
            }
        }
        // The sentence and the newest save take the room there is; the button, when there is one, stands at the end of the line.
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(line.text, color = if (line.kind == HomeStatus.Kind.STOPPED && line.button != null) Px.Need else Px.Ink, fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (line.last == null) Modifier.weight(1f, fill = false) else Modifier)
            // "Synced." is short: the newest save takes all the room that is left.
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
