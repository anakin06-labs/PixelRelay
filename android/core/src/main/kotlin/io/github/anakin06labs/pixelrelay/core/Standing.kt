package io.github.anakin06labs.pixelrelay.core

/** How a save stands, a save state or a save on a memory card just the same (PR-SYNC-5.3). There are these four and no others. */
enum class Stand { SYNCED, /** On its way, or about to be. */ MOVING, NOT_SYNCED, /** Nothing goes on before the player has done something. */ NEEDS }

/** The one reason for it. What a page says beside the mark goes by this. */
enum class Because {
    /** The server confirmed this very save, or was asked and has the same one. */ PROVEN,
    /** Its emulator has written it, and it was not read yet. */ WRITTEN, UPLOADING, DOWNLOADING,
    /** A newer one waits for the emulator to be closed. */ NEWER, /** Two different ones. */ TWO, HELD,
    /** Its folder or its card cannot be got at, or could not be read. */ UNREAD,
    /** The server has not answered for so long that it is said. */ NO_ANSWER,
    FAILED, PAUSED,
    /** The game has several saves here, and which is the one in use is not known. */ UNTOLD,
    /** Its emulator was installed again, and where it saves now is not known. */ UNPLACED,
    TOO_LARGE, /** On this device alone, for any other reason. */ HERE_ONLY,
    /** The folder was never seen to be written in by its emulator: it may be a copy. The mildest: one save in the game settles it. */ UNSEEN,
}

data class Verdict(val stand: Stand, val because: Because)

/** What is known of the emulator a save belongs to, and of the server, at this moment. */
data class Known(
    /** The games here are being compared with the server's at this moment. */ val comparing: Boolean = false,
    /** It is known where its emulator saves now. */ val placed: Boolean = true,
    /** Its emulator was seen to save where the app looks. */ val trusted: Boolean = true,
    /** Its folder is there and was read. */ val readable: Boolean = true,
    /** The server has been silent for so long that it is said. */ val away: Boolean = false,
    /** It was written since it was last read. */ val written: Boolean = false,
    /** It moves at this moment: up, or down. */ val up: Boolean? = null,
)

/**
 * The one place that decides how a save stands (PR-SYNC-5). It asks nobody and remembers nothing: the same facts have the same answer. Every
 * page, Disko, the cards and the notes show what comes out of here.
 */
object Standing {
    private fun moving(known: Known, otherwise: Because) = Verdict(Stand.MOVING, when (known.up) { true -> Because.UPLOADING; false -> Because.DOWNLOADING; null -> otherwise })

    /** Null for one that has nothing to say: no save yet, no game of the server's, or a second file beside the one that is followed. */
    fun of(save: GameStatus, known: Known): Verdict? {
        val state = save.state
        if (state == GameState.EMPTY || state == GameState.NO_GAME || state == GameState.OTHER_COPY && !save.untold) return null
        // The player is asked first, whatever else goes on.
        if (state == GameState.CONFLICT) return Verdict(Stand.NEEDS, Because.TWO)
        if (state == GameState.HELD) return Verdict(Stand.NEEDS, Because.HELD)
        // What was so of the folder it had before says nothing of the one it uses now (PR-SYNC-5.1).
        if (!known.placed) return Verdict(Stand.NOT_SYNCED, if (known.away) Because.NO_ANSWER else Because.UNPLACED)
        if (!known.readable) return Verdict(Stand.NOT_SYNCED, Because.UNREAD)
        if (state == GameState.PAUSED) return Verdict(Stand.NOT_SYNCED, Because.PAUSED)
        // It has changed here: whatever was so of it before is over (PR-SYNC-5.5).
        if (known.written || state == GameState.WRITING) return if (known.away) Verdict(Stand.NOT_SYNCED, Because.NO_ANSWER) else moving(known, Because.WRITTEN)
        if (state == GameState.OTHER_COPY) return Verdict(Stand.NOT_SYNCED, Because.UNTOLD)
        if (known.away) return Verdict(Stand.NOT_SYNCED, Because.NO_ANSWER)
        if (known.up != null) return moving(known, Because.UPLOADING)
        return when (state) {
            GameState.WAITING_FOR_EMULATOR -> Verdict(Stand.NEEDS, Because.NEWER)
            // Not on its way: whose it is has to be known first. That takes a while with many games, and for some it is never known.
            GameState.WAITING_FOR_SERVER -> if (!save.uncompared) Verdict(Stand.MOVING, Because.UPLOADING) else if (known.comparing) Verdict(Stand.MOVING, Because.WRITTEN) else Verdict(Stand.NOT_SYNCED, Because.HERE_ONLY)
            GameState.FAILED -> Verdict(Stand.NOT_SYNCED, Because.FAILED)
            // Not asked about in the last look: it is the save the two agreed on, and stays so until the break is said (PR-SYNC-4.1).
            else -> if (!known.trusted || save.seen == false) Verdict(Stand.NOT_SYNCED, Because.UNSEEN) else Verdict(Stand.SYNCED, Because.PROVEN)
        }
    }

    /** The same for a save state. Null for one that is only on the server, and for an older file beside the one that is the slot's. */
    fun of(state: StateStatus, known: Known): Verdict? {
        if (state.path == null || state.older) return null
        if (!known.placed) return Verdict(Stand.NOT_SYNCED, if (known.away) Because.NO_ANSWER else Because.UNPLACED)
        if (!known.readable) return Verdict(Stand.NOT_SYNCED, Because.UNREAD)
        if (state.waits == StateWait.TOO_LARGE) return Verdict(Stand.NOT_SYNCED, Because.TOO_LARGE)
        if (known.away) return Verdict(Stand.NOT_SYNCED, Because.NO_ANSWER)
        if (known.up != null) return moving(known, Because.UPLOADING)
        return when (state.outcome) {
            StateOutcome.IN_SYNC, StateOutcome.SENT, StateOutcome.RECEIVED -> Verdict(Stand.SYNCED, Because.PROVEN)
            StateOutcome.FAILED -> Verdict(Stand.NOT_SYNCED, Because.FAILED)
            StateOutcome.LOCAL_ONLY -> Verdict(Stand.NOT_SYNCED, Because.HERE_ONLY)
            StateOutcome.WAITING -> if (state.waitsForEmulator) Verdict(Stand.NEEDS, Because.NEWER) else Verdict(Stand.MOVING, if (state.waits == StateWait.WRITING) Because.WRITTEN else Because.UPLOADING)
        }
    }

    /** How several stand together, as a game's saves or an emulator's do: the one that matters most to the player. Null for none. */
    fun together(all: Collection<Verdict>): Verdict? = all.minWithOrNull(compareBy({ ORDER.indexOf(it.stand) }, { it.because.ordinal }))
    private val ORDER = listOf(Stand.NEEDS, /* What goes on now is seen, also beside one that stays unsynced. */ Stand.MOVING, Stand.NOT_SYNCED, Stand.SYNCED)
}

/**
 * What keeps the status calm (PR-SYNC-4.1, PR-SYNC-5.4 to 5.6). It stands between what is so and what is shown, and has patience with the
 * connection alone: never does it leave "Synced" on a save that has changed here, and never does it say so before [Standing] does.
 */
class Calm(private val patience: Long = PATIENCE, private val stands: Long = STANDS, private val short: Long = SHORT, /** Milliseconds that only ever go forward: a handheld may set its time of day back, or on. */ private val clock: () -> Long) {
    private class Shown(var verdict: Verdict, var since: Long, /** When its first failed try was. */ var failing: Long? = null, var tries: Int = 0, /** A move that began, and is not shown yet. */ var begun: Long? = null, /** It was over once, which was not shown yet as the next began. */ var over: Boolean = false, var again: Boolean = false)
    private val shown = HashMap<String, Shown>()
    private var silentSince: Long? = null
    private var asleep = false

    /** The server is said to be away. */
    @get:Synchronized var away = false
        private set

    /** It was away when the app was last stopped: nothing is said anew. */
    @Synchronized fun wasAway() { away = true; silentSince = clock() }

    /** A question to the server had no answer, or an error for one. True when that is the first of a break: it is asked again soon. */
    @Synchronized fun silent(): Boolean { val first = silentSince == null; if (first) silentSince = clock(); if (!asleep && clock() - silentSince!! >= patience) away = true; return first }

    /**
     * The screen goes off, or on. Nobody sees what is shown meanwhile, and a sleeping handheld lets its network go: a break is counted from
     * the moment it is awake, so that it does not wake with a warning that is over a moment later. What was said before stays said.
     */
    @Synchronized fun screen(on: Boolean) { asleep = !on; if (on && silentSince != null) silentSince = clock() }

    /** The player asked, and the tries for that are over: no patience is owed. */
    @Synchronized fun silentForThePlayer() { silent(); away = true }

    /** A whole look had every answer. Only that ends a break: one answer in the middle does not say how the saves stand. */
    @Synchronized fun answered() { silentSince = null; away = false }

    /** Whether a break has become long enough to be said since this was last asked. */
    @Synchronized fun tick(): Boolean { val was = away; silentSince?.let { if (!asleep && clock() - it >= patience) away = true }; return away != was }

    /** What is shown for a save that stands like [so] now. */
    @Synchronized
    fun show(key: String, so: Verdict): Verdict {
        val now = clock()
        // One that is first met with its transfer failed has its tries before it is said, like any other.
        val one = shown.getOrPut(key) { Shown(if (so.because == Because.FAILED) Verdict(Stand.MOVING, Because.UPLOADING) else so, now) }
        val was = one.verdict
        if (so.because == Because.FAILED) { if (one.failing == null) one.failing = now } else if (so.stand != Stand.MOVING) { one.failing = null; one.tries = 0 }
        val wanted = when {
            // Tried again before it is said (PR-SYNC-5.6). One that is said already stays said.
            so.because == Because.FAILED && was.because != Because.FAILED && one.tries < TRIES && now - one.failing!! < patience -> Verdict(Stand.MOVING, Because.UPLOADING)
            so.stand == Stand.MOVING && was.because == Because.FAILED && one.failing != null -> was
            else -> so
        }
        // Saves in a row: on their way until it has been quiet for a moment, and not back and forth with each (PR-SYNC-5.4).
        if (was.stand == Stand.MOVING && wanted.stand == Stand.MOVING) { if (one.over) { one.over = false; one.again = true }; if (one.again) one.since = now } else if (was.stand == Stand.MOVING) one.over = true
        if (wanted == was) { one.begun = null; return was }
        // A save that comes from the server and is there within a second is not shown on its way. One that was made here is, at once.
        if (wanted.because == Because.DOWNLOADING && was.stand != Stand.MOVING) { val begun = one.begun ?: now.also { one.begun = it }; if (now - begun < short) return was }
        one.begun = null
        if (was.stand == wanted.stand) { one.verdict = wanted; return wanted }
        // What is shown stands for a moment, but "Synced" goes the moment it is not so any more.
        if (was.stand != Stand.SYNCED && now - one.since < stands) return was
        one.verdict = wanted; one.since = now; one.over = false; one.again = false
        return wanted
    }

    /** The player decided about a save: what comes of that is shown at once. */
    @Synchronized fun pressed(key: String, so: Verdict) { shown[key] = Shown(so, clock()) }

    /** A try that failed is over: it counts as one of those that are made before it is said. True while another is to be made soon. */
    @Synchronized fun failed(key: String): Boolean = shown[key]?.let { ++it.tries < TRIES } ?: false

    fun now(): Long = clock()

    /** When something shown may change by itself, or null: to be looked at then. */
    @Synchronized
    fun next(): Long? = (listOfNotNull(silentSince?.takeIf { !away && !asleep }?.let { it + patience }) + shown.values.flatMap { one ->
        listOfNotNull((one.since + stands).takeIf { one.verdict.stand != Stand.SYNCED }, one.begun?.let { it + short }, one.failing?.let { it + patience })
    }).filter { it > clock() }.minOrNull()

    /** Nothing more is said of what is not there any more. */
    @Synchronized fun keep(keys: Set<String>) { shown.keys.retainAll(keys) }

    companion object {
        /** How long the server may be silent, and how long a failed transfer is tried again, before it is said. */
        const val PATIENCE = 30_000L
        /** What is shown stands at least this long. */
        const val STANDS = 2_000L
        const val SHORT = 1_000L
        const val TRIES = 3
    }
}
