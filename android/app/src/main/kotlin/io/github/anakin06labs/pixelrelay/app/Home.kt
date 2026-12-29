package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Runs engine work off the screen's thread. */
fun CoroutineScope.background(work: () -> Unit) = launch(Dispatchers.IO) { work() }

val SYNCED = setOf(GameState.IN_SYNC, GameState.SENT, GameState.RECEIVED)

/** What the user can decide about a save that is waiting for them. */
enum class Choice { PUT_BACK, SEND, MINE, THEIRS }

/** Carries out a decision, whichever kind of save it is about: a file, a game on a memory card, or one with no server. */
fun Engine.choose(status: GameStatus, choice: Choice, begun: () -> Unit = {}) = deciding(status, up = choice == Choice.MINE || choice == Choice.SEND, begun) {
    val key = status.key
    val card = Engine.onCard(status.platform)
    when {
        card -> when (choice) {
            Choice.PUT_BACK, Choice.THEIRS -> decideCard(key) { runner, file -> runner.takeServers(key, file) }
            Choice.SEND, Choice.MINE -> decideCard(key) { runner, file -> runner.sendMine(key, file) }
        }
        else -> when (choice) {
            Choice.PUT_BACK -> decide(status.source, key) { runner, root -> runner.restoreEarlier(key, root) }
            Choice.SEND -> keptHere(decide(status.source, key) { runner, root -> runner.sendHeld(key, root) })
            Choice.MINE -> keptHere(decide(status.source, key) { runner, root -> runner.keepMine(key, root) })
            Choice.THEIRS -> decide(status.source, key) { runner, root -> runner.takeTheirs(key, root) }
        }
    }
}

/**
 * The save the player kept as this device's own is this device's, once it is sent (PR-SCREEN-2): also when another device
 * first sent the same contents. What is noted is only what "Last played" and the save's row say of where it is from.
 */
internal fun Engine.keptHere(sent: GameStatus?) {
    if (sent?.state != GameState.SENT) return
    runCatching { ledger.look(sent.key)?.syncedMd5?.let { store.setText("from:${sent.key}:$it", "1") } }
}

/** What is wrong with a save, by name: the heading of its card. */
fun headline(status: GameStatus): String = when (status.state) {
    GameState.CONFLICT -> "Save conflict"
    GameState.HELD -> "Unexpected save change"
    else -> "Sync failed"
}
