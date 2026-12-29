package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.Answer
import io.github.anakin06labs.pixelrelay.core.Stop
import io.github.anakin06labs.pixelrelay.core.answerOf

/*
 * What is so, as a kind. A card, a mark and a button go by these, and never by the words that are shown (PR-SCREEN-4.4): a text can be
 * put another way without a page changing what it does.
 */

/** How the last look stood as a whole: whether what is shown was held against the server (PR-SYNC-4, PR-SYNC-5). */
enum class LookEnd(val words: String) {
    FINE(""),
    /** No connection, no answer in time, no network, or something that is no RomM answered in its place. */
    NO_ANSWER("Server not reached"),
    /** It answered, with an error. To the player that is no answer; the record has the error itself. */
    SERVER_ERROR("Server not reached"),
    /** It answers and no longer takes this device: the user has to connect it again. */
    REFUSED("The server no longer accepts this device"),
    /** The app itself failed. */
    FAILED("Sync failed"),
    /** Android gives the app no files: no save is read. */
    NO_FILES("File access is off");

    /** The server says nothing of the saves: nothing goes up or comes down. */
    val away: Boolean get() = this == NO_ANSWER || this == SERVER_ERROR || this == REFUSED

    companion object {
        /** What an error in the middle of a look says of it. */
        fun of(error: Throwable): LookEnd = when (answerOf(error)) {
            Answer.NONE -> NO_ANSWER; Answer.ERROR -> SERVER_ERROR; Answer.REFUSED -> REFUSED; null -> FAILED
        }
    }
}

/** Why a game stays on this device although "Delete" was pressed (PR-GAME-6). */
sealed class Kept(val words: String) {
    object NotHere : Kept("It is not on this device")
    object Moving : Kept("The game is downloading")
    /** The server has no such game. */
    object NotThere : Kept("The server does not have this game")
    /** The server has a game of this name that is another file, or not every file of it. */
    object Different : Kept("The server does not have this game")
    object Unreadable : Kept("Some of the game's files could not be read")
    object NotAllowed : Kept("Android did not allow the files to be deleted")
    object NoFolder : Kept("The games folder could not be opened")
    /** The server was asked and did not answer. */
    object NoAnswer : Kept(LookEnd.NO_ANSWER.words)
    /** Anything else, in the app's own words for it. */
    class Other(words: String) : Kept(words)

    companion object {
        fun of(error: Throwable): Kept = LookEnd.of(error).let { if (it == LookEnd.NO_ANSWER) NoAnswer else if (error is java.io.FileNotFoundException) NoFolder else Other(io.github.anakin06labs.pixelrelay.core.plainly(error)) }
    }
}

/** Why a save of a game's history was not put back (PR-SAFE-5). */
class NotRestored(val kind: Kind, val words: String) {
    enum class Kind { /** The game is open, or its emulator is: nothing was tried. */ OPEN, NO_ANSWER, FOLDER, CARD, OTHER }

    companion object {
        val OPEN = NotRestored(Kind.OPEN, "Game still open")
        val FOLDER = NotRestored(Kind.FOLDER, "Save folder not reached")
        val CARD = NotRestored(Kind.CARD, "The memory card could not be opened")
        val NO_ANSWER = NotRestored(Kind.NO_ANSWER, LookEnd.NO_ANSWER.words)
        fun other(words: String) = NotRestored(Kind.OTHER, words)

        /** By what the save itself says after it was tried. */
        fun of(stop: Stop?, waits: Boolean, detail: String): NotRestored = when {
            waits || stop == Stop.OPEN -> OPEN
            stop == Stop.NO_ANSWER -> NO_ANSWER
            stop == Stop.CARD -> CARD
            else -> other(detail)
        }
    }
}
