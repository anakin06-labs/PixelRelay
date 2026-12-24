package io.github.anakin06labs.pixelrelay.core

/** A game whose saves live on a shared memory card, as the server knows it. */
@kotlinx.serialization.Serializable
data class CardGame(
    val rom: RemoteRom,
    /** The start of the game's save folder names on a card, such as `BASLUS-21242`. Read from the disc by the server. */
    val saveTarget: String,
    /** The server's id for the game's disc file; card saves are filed under it. */
    val fileId: Long,
)

/** The server's current save for a card game. */
data class ChannelSave(
    /** Null until the game has a save on the server. */
    val channelId: String,
    val snapshotId: Long,
    val saveId: Long,
    /** The server's hash of its own copy: a card holding only this game. */
    val md5: String,
    val fromDevice: String?,
    /** When the server was given it. Null when it does not say. */
    val madeAt: Long? = null,
)

/** The memory card file on the device. It may sit in a folder only reachable through the debugging channel. */
interface CardFile {
    /** False for one its emulator has yet to make: it then takes the size of the card the server has. */
    val made: Boolean get() = true

    /** For showing to the user. */
    val path: String

    /** Size and last-changed time, or null when the card cannot be found. */
    fun stat(): Pair<Long, Long>?

    fun read(): ByteArray

    /** Replaces the card. Must leave either the old card or the new one, never a part of each. */
    fun write(data: ByteArray)

    /** Keeps one copy of the card as it was before this app changed it, replacing any earlier copy. */
    fun keepUndo(data: ByteArray)

    /** True while the emulator's process exists. It may hold the card in memory and write it back. */
    fun emulatorRunning(): Boolean
}

/**
 * The card of an emulator that has not made one yet: it reads as a new, empty card does, and is there once a save has been
 * put on it (R120). An emulator makes its card as the first game starts, which is too late for that game.
 */
class FirstCard(private val card: CardFile) : CardFile by card {
    override val made: Boolean get() = card.stat() != null
    override fun stat(): Pair<Long, Long>? = card.stat() ?: (Ps2Card.NEW_SIZE.toLong() to 0L)
    /** Without a card no game has been started, however long the emulator has been open: nothing has the card in use. */
    override fun emulatorRunning(): Boolean = made && card.emulatorRunning()
    override fun read(): ByteArray = if (card.stat() != null) card.read() else ByteArray(Ps2Card.NEW_SIZE) { 0xFF.toByte() }
}

/** The part of the server card sync needs. */
interface CardServer {
    fun current(game: CardGame): ChannelSave?

    /**
     * Sends the whole card; the server keeps only this game's saves from it. [expected] is the save this
     * device believes is current. Returns null when the server's save had moved on, in which case the
     * server keeps what was sent aside and nothing becomes current.
     */
    fun push(game: CardGame, card: ByteArray, expected: ChannelSave?): ChannelSave?

    /** Asks the server to keep this copy outside its limited history. See [SaveServer.pin]. */
    fun pin(save: ChannelSave) {}

    /** The server's copy for one game: a card holding only that game's saves. */
    fun unit(save: ChannelSave): ByteArray

    /** Removes this game's save, and its history, from the server. Only ever on the user's confirmed word. */
    fun delete(save: ChannelSave)

    /** Returns [card] with this game's saves replaced by the server's, and every other game untouched. */
    fun merge(save: ChannelSave, card: ByteArray): ByteArray
}

/**
 * Two-way sync for games that share a memory card.
 *
 * The same three-way comparison as [SyncRunner], made per game: the game's saves on this device's card,
 * the server's copy, and what the two last agreed on. The server does the cutting and joining of cards;
 * this class decides, and checks the server's work before it replaces the card: the game asked for must
 * be there, and no other game may have changed.
 *
 * The card is replaced at most once per pass, only while the emulator is not running, and one copy of
 * the card as it was is kept first.
 */
class CardSyncRunner(
    private val ledger: BackupLedger,
    private val games: List<CardGame>,
    private val server: CardServer,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val quietMillis: Long = 60_000,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    /** Whether a save should be put on the card for a game never saved here; see [SyncRunner]. */
    private val wanted: (CardGame) -> Boolean = { true },
    /**
     * What every record of this runner's saves carries after the game's number: the emulator whose cards
     * these are. A save is a game and the place it sits in, so the same game on two emulators' cards is
     * two saves, each with its own records here and its own history on the server.
     */
    private val keySuffix: String = "",
    /** The games on this device that the server does not have, by the code of their disc, `SLUS-21242`: a save of one is said to be here (R92). */
    private val onlyHere: Map<String, RemoteRom> = emptyMap(),
) {
    private fun looseKey(code: String) = "card:$code$keySuffix"

    /** The saves on the cards of games the server does not have. Each is kept as a version here, and nothing is sent. */
    private fun loose(cards: List<Loaded>): List<GameStatus> = onlyHere.mapNotNull { (code, rom) ->
        val (one, folders) = cards.firstNotNullOfOrNull { one ->
            runCatching { one.parsed.folders().filter { it.name.drop(2).startsWith(code, ignoreCase = true) } }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { one to it }
        } ?: return@mapNotNull null
        if (!planning) runCatching { ledger.addVersion(looseKey(code), Ps2Card.blobOf(folders), folders.mapNotNull { it.modifiedAtMillis }.maxOrNull()?.takeIf { it <= clock() }) }
        GameStatus(looseKey(code), rom.nameNoExtension, rom.platform, one.card.path, GameState.NO_GAME, "This game is not on the server.")
    }

    /** The key a game's save is recorded under by this runner. */
    fun keyFor(game: CardGame): String = BackupRunner.keyFor(game.rom) + keySuffix

    private val byKey = games.associateBy { keyFor(it) }

    private class Pull(val game: CardGame, val save: ChannelSave)

    @Volatile private var planning = false

    /** What a pass would do, without sending anything or touching the card. SENT and RECEIVED mean "would be". */
    fun plan(card: CardFile): List<GameStatus> = plan(listOf(card))

    fun plan(cards: List<CardFile>): List<GameStatus> {
        planning = true
        try {
            return run(cards)
        } finally {
            planning = false
        }
    }

    fun run(card: CardFile, paused: Boolean = false): List<GameStatus> = run(listOf(card), paused)

    /** One card as it was read for a pass. */
    private class Loaded(val card: CardFile, val before: Pair<Long, Long>, val bytes: ByteArray, val parsed: Ps2Card) {
        val pulls = mutableListOf<Pull>()
        fun holds(game: CardGame): Boolean = runCatching { parsed.foldersOf(game.saveTarget).isNotEmpty() }.getOrDefault(false)
    }

    /**
     * One pass over every memory card the emulator has in a slot, the first slot first. The cards are
     * one set: a game is followed on the card that holds its saves, a save arriving for a game on no
     * card goes to the first, and a save counts as gone only when it is on none of them.
     *
     * @param paused record nothing new on the server and fetch nothing.
     * @throws SavesFolderUnavailable when the first card cannot be found.
     */
    fun run(cards: List<CardFile>, paused: Boolean = false): List<GameStatus> {
        val first = cards.firstOrNull() ?: throw SavesFolderUnavailable("the memory card cannot be found")
        val stats = cards.map { it to it.stat() }
        if (stats.first().second == null) throw SavesFolderUnavailable("the memory card cannot be found: ${first.path}")
        fun all(state: GameState, detail: String) = games.filter { ledger.record(keyFor(it)) != null }.map { status(it, first, state, detail) }
        val writing = "The memory card is still being written."
        // A card in a later slot that is not there is left out; the pass goes on with the rest.
        val present = stats.mapNotNull { (card, stat) -> stat?.let { card to it } }
        val fresh = present.any { clock() - it.second.second in 0 until quietMillis }
        val loaded = present.map { (card, before) ->
            val bytes = card.read()
            if (card.stat() != before) return all(GameState.WRITING, writing)
            Loaded(card, before, bytes, Ps2Card(bytes))
        }
        val loose = loose(loaded)
        // A game that has reached the server since goes on with what was kept of its save here.
        if (!planning) for (game in games) ledger.adopt(looseKey(game.saveTarget.drop(2).uppercase()), keyFor(game))
        // Changed a moment ago. When every game on the cards is exactly as this device and the server last agreed,
        // it is this app that has just written them, and nothing is owed a wait. Anything else still waits.
        if (fresh && games.any { game ->
                val here = loaded.firstNotNullOfOrNull { one -> runCatching { Ps2Card.fingerprint(one.parsed.foldersOf(game.saveTarget)) }.getOrNull() }
                here != ledger.record(keyFor(game))?.uploadedHash
            }) return all(GameState.WRITING, writing) + loose

        val statuses = mutableListOf<GameStatus>()
        for (game in games) {
            val recorded = ledger.record(keyFor(game))?.sourcePath
            val holders = loaded.filter { it.holds(game) }
            // Followed where its saves are; on two cards, where it was followed before; on none, where it was, else the first.
            val home = holders.firstOrNull { it.card.path == recorded } ?: holders.firstOrNull()
                ?: loaded.firstOrNull { it.card.path == recorded } ?: loaded.first()
            val result = try {
                one(game, home.card, home.bytes, home.parsed, paused, home.pulls)
            } catch (error: Exception) {
                log("${game.rom.nameNoExtension}: ${error.message ?: error.javaClass.simpleName}")
                status(game, home.card, GameState.FAILED, error.message ?: error.javaClass.simpleName)
            } ?: continue
            val elsewhere = holders.filter { it !== home }.map { it.card.path.substringAfterLast('/') }
            statuses += if (elsewhere.isEmpty()) result
            else result.copy(detail = "${result.detail} Another save for this game is on ${elsewhere.joinToString()}; it stays on this device.")
        }
        statuses += loose
        if (planning) return statuses
        var out: List<GameStatus> = statuses
        for (one in loaded) {
            if (one.pulls.isEmpty()) continue
            val results = apply(one.pulls, one.card, one.bytes, one.parsed, one.before)
            out = out.map { results[it.key] ?: it }
        }
        return out
    }

    /**
     * The card a decision about one game is carried out on: the card holding its saves, the one it was
     * followed on before when two hold them, else the first.
     */
    fun cardOf(key: String, cards: List<CardFile>): CardFile {
        val game = byKey[key] ?: return cards.first()
        if (cards.size == 1) return cards.first()
        val recorded = ledger.record(key)?.sourcePath
        val holders = cards.filter { card -> runCatching { Ps2Card(card.read()).foldersOf(game.saveTarget).isNotEmpty() }.getOrDefault(false) }
        return holders.firstOrNull { it.path == recorded } ?: holders.firstOrNull() ?: cards.firstOrNull { it.path == recorded } ?: cards.first()
    }

    private fun one(game: CardGame, card: CardFile, bytes: ByteArray, parsed: Ps2Card, paused: Boolean, pulls: MutableList<Pull>): GameStatus? {
        val key = keyFor(game)
        val record = ledger.record(key)
        val folders = parsed.foldersOf(game.saveTarget)
        val local = Ps2Card.fingerprint(folders)
        fun say(state: GameState, detail: String) = status(game, card, state, detail)

        if (local != null && (record?.goneSinceMillis != null || record?.leftWithGame == true)) ledger.edit(key) { it.goneSinceMillis = null; it.leftWithGame = false }

        // One that left with its game comes back with it, as for a game that is new here (R124).
        if (local == null && record?.uploadedHash != null && !(record.leftWithGame && wanted(game))) {
            // Its game has gone from this device too: nothing is asked, and with the game the save comes back (R24, R124).
            if (!wanted(game)) {
                if (!planning && (!record.leftWithGame || record.goneSinceMillis != null)) ledger.edit(key) { it.leftWithGame = true; it.goneSinceMillis = null }
                return null
            }
            // The game's saves were on this card and are not any more.
            if (record.goneSinceMillis == null && !planning) {
                ledger.edit(key) { it.goneSinceMillis = clock(); it.title = game.rom.nameNoExtension; it.sourcePath = card.path; it.onCard = true }
                log("${game.rom.nameNoExtension}: its save is no longer on the memory card")
            }
            return say(GameState.GONE, "This game's save is no longer on the memory card. The copy on the server has not been touched.")
        }
        if (paused) {
            if (local == null) return null
            return say(GameState.PAUSED, if (local == record?.uploadedHash) "Paused. Nothing has changed." else "Paused. A change is on the card and waiting.")
        }

        val remote = try {
            server.current(game)
        } catch (error: Exception) {
            if (local == null) return null
            return if (local == record?.uploadedHash) say(GameState.IN_SYNC, "Up to date when the server was last reached.")
            else say(GameState.WAITING_FOR_SERVER, "Changed on this device. It will be uploaded when the server can be reached.")
        }

        if (local == null) {
            // Never saved here. A save on the server is put on the card so the game is ready to continue,
            // when the game itself is on this device.
            if (remote == null) return null
            if (!wanted(game)) return null
            // A card the emulator made and nothing has used yet holds nothing to lose: the server's own card
            // for this game takes its place, as the emulator's own "Import" would put one there. A card that
            // is not formatted and not blank either is something this app does not understand, and is left.
            if (!parsed.formatted && !parsed.blank) return say(GameState.WAITING_FOR_EMULATOR, "A save is on the server. The memory card here cannot be read, so it is left as it is.")
            pulls += Pull(game, remote)
            return say(GameState.RECEIVED, "Downloaded.")
        }

        val blob = Ps2Card.blobOf(folders)
        if (!planning) {
            ledger.addVersion(key, blob)
            ledger.edit(key) { it.title = game.rom.nameNoExtension; it.sourcePath = card.path; it.onCard = true }
        }
        val baseLocal = record?.uploadedHash
        val baseServer = record?.syncedMd5

        record?.conflict?.let { open ->
            if (open.localHash == local && remote?.md5 == open.serverMd5) return say(GameState.CONFLICT, open.reason)
            ledger.edit(key) { it.conflict = null }
        }
        if (record?.held?.hash == local) return say(GameState.HELD, "Held because ${record.held!!.reasons.joinToString("; ")}.")
        if (record != null && local in record.declined) return say(GameState.IN_SYNC, SyncRunner.KEPT_HERE).copy(seen = false)

        if (remote == null) return send(game, card, bytes, local, null, ::say)
        if (baseLocal == null || baseServer == null) {
            // First meeting: the two hashes are of different things, so compare the saves themselves.
            val theirs = Ps2Card.fingerprint(Ps2Card(server.unit(remote)).foldersOf(game.saveTarget))
            if (theirs == local) {
                if (!planning) settle(key, local, remote)
                return say(GameState.IN_SYNC, "Up to date.")
            }
            return conflict(key, local, remote, "This device and the server each have a save for this game, and they differ.", ::say)
        }
        val localSame = local == baseLocal
        val serverSame = remote.md5 == baseServer
        return when {
            localSame && serverSame -> say(GameState.IN_SYNC, "Up to date.")
            localSame -> {
                pulls += Pull(game, remote)
                say(GameState.RECEIVED, "Downloaded.")
            }
            serverSame -> {
                val reasons = if (local in record!!.uploadedHashes) listOf("the save went back to an earlier version that was already backed up")
                else Ps2Card.changedParts(ledger.readVersion(key, baseLocal), blob).let { (was, now) -> Suspicion.reasons(was, now, settings) }
                if (reasons.isNotEmpty() && planning) {
                    say(GameState.HELD, "Held because ${reasons.joinToString("; ")}.")
                } else if (reasons.isNotEmpty()) {
                    ledger.edit(key) { it.held = HeldChange(local, reasons, clock()) }
                    log("${game.rom.nameNoExtension}: not uploaded, ${reasons.joinToString("; ")}")
                    say(GameState.HELD, "Held because ${reasons.joinToString("; ")}.")
                } else {
                    send(game, card, bytes, local, remote, ::say)
                }
            }
            else -> {
                // Both differ from what was last noted. If the card already holds the server's save (it was put
                // there and the app was stopped before that was written down), the two are in step, not at odds.
                val theirs = runCatching { Ps2Card.fingerprint(Ps2Card(server.unit(remote)).foldersOf(game.saveTarget)) }.getOrNull()
                if (theirs == local) {
                    if (!planning) settle(key, local, remote)
                    say(GameState.IN_SYNC, "Up to date.")
                } else conflict(key, local, remote, "The save here and the one on your server both changed since they last matched.", ::say)
            }
        }
    }

    /**
     * Has the server put each fetched game into the card, checks every result, then replaces the card
     * once. A result is refused when the game asked for is missing from it or any other game changed.
     */
    private fun apply(pulls: List<Pull>, card: CardFile, original: ByteArray, parsed: Ps2Card, before: Pair<Long, Long>): Map<String, GameStatus> {
        val results = mutableMapOf<String, GameStatus>()
        if (card.emulatorRunning()) {
            for (pull in pulls) results[keyFor(pull.game)] = status(pull.game, card, GameState.WAITING_FOR_EMULATOR, "A newer save is on the server. Close the emulator and it will be put on the card.")
            return results
        }
        var current = original
        var currentCard = parsed
        val done = mutableListOf<Pull>()
        for (pull in pulls) {
            val key = keyFor(pull.game)
            try {
                // Onto a blank card nothing can be joined: the server's card for the first game becomes the card.
                val fresh = !currentCard.formatted
                val merged = if (fresh) server.unit(pull.save) else server.merge(pull.save, current)
                val mergedCard = Ps2Card(merged)
                val problem = when {
                    (card.made || done.isNotEmpty()) && merged.size != current.size || !mergedCard.formatted -> if (fresh) "the server's card is not the size of the card here" else "the card the server returned is not a valid card"
                    mergedCard.foldersOf(pull.game.saveTarget).isEmpty() -> "the card the server returned does not hold this game's save"
                    !fresh && othersChanged(currentCard, mergedCard, pull.game.saveTarget) -> "the card the server returned changed another game's save"
                    else -> null
                }
                if (problem != null) {
                    log("${pull.game.rom.nameNoExtension}: not updated, $problem")
                    results[key] = status(pull.game, card, GameState.FAILED, "Not updated: $problem. The card on this device was left as it was.")
                    continue
                }
                current = merged
                currentCard = mergedCard
                done += pull
            } catch (error: Exception) {
                results[key] = status(pull.game, card, GameState.FAILED, error.message ?: error.javaClass.simpleName)
            }
        }
        if (done.isEmpty()) return results
        if (card.emulatorRunning() || card.stat() != before) {
            for (pull in done) results[keyFor(pull.game)] = status(pull.game, card, GameState.WAITING_FOR_EMULATOR, "A newer save is on the server. It will be put on the card once the card is left alone.")
            return results
        }
        card.keepUndo(original)
        card.write(current)
        for (pull in done) {
            val key = keyFor(pull.game)
            val folders = currentCard.foldersOf(pull.game.saveTarget)
            ledger.addVersion(key, Ps2Card.blobOf(folders), pull.save.madeAt)
            ledger.edit(key) { it.title = pull.game.rom.nameNoExtension; it.sourcePath = card.path; it.onCard = true }
            settle(key, Ps2Card.fingerprint(folders)!!, pull.save)
            log("${pull.game.rom.nameNoExtension}: newer save downloaded to the memory card")
            results[key] = status(pull.game, card, GameState.RECEIVED, "Downloaded.")
        }
        return results
    }

    private fun othersChanged(before: Ps2Card, after: Ps2Card, target: String): Boolean {
        fun others(card: Ps2Card) = card.folders().filter { !it.name.startsWith(target) }.associate { it.name to Ps2Card.fingerprint(listOf(it)) }
        return others(before) != others(after)
    }

    private fun send(game: CardGame, card: CardFile, bytes: ByteArray, local: String, expected: ChannelSave?, say: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return say(GameState.SENT, "Will be uploaded.")
        val key = keyFor(game)
        ledger.edit(key) { it.pending = local }
        val stored = server.push(game, bytes, expected)
            ?: return say(GameState.WAITING_FOR_SERVER, "The server's save changed while this one was being sent. It will be looked at again on the next pass.")
        settle(key, local, stored)
        log("${game.rom.nameNoExtension}: uploaded")
        return say(GameState.SENT, "Uploaded.")
    }

    private fun conflict(key: String, local: String, remote: ChannelSave, reason: String, say: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return say(GameState.CONFLICT, reason)
        if (ledger.record(key)?.conflict?.let { it.localHash == local && it.serverMd5 == remote.md5 } != true) {
            ledger.edit(key) { it.conflict = Conflict(local, remote.saveId, remote.md5, reason, clock()) }
            log("${byKey[key]?.rom?.nameNoExtension ?: key}: $reason")
        }
        return say(GameState.CONFLICT, reason)
    }

    private fun settle(key: String, local: String, remote: ChannelSave) {
        ledger.markUploaded(key, local)
        ledger.edit(key) { it.syncedMd5 = remote.md5; it.conflict = null; it.held = null; it.goneSinceMillis = null; it.onCard = true }
    }

    // ---- the user's decisions ----

    /** A held change is real progress after all, or in a conflict this device's save wins: send it as the current save. */
    fun sendMine(key: String, card: CardFile): GameStatus = decide(key, card) { game ->
        val bytes = card.read()
        val local = Ps2Card.fingerprint(Ps2Card(bytes).foldersOf(game.saveTarget))
            ?: return@decide status(game, card, GameState.GONE, "This game's save is no longer on the memory card.")
        ledger.addVersion(key, Ps2Card.blobOf(Ps2Card(bytes).foldersOf(game.saveTarget)))
        ledger.edit(key) { it.held = null; it.conflict = null }
        send(game, card, bytes, local, server.current(game)) { state, detail -> status(game, card, state, detail) }
    }

    /** A held change is not wanted on the server: keep it on this device only and stop asking. */
    fun keepEarlier(key: String): Boolean {
        val held = ledger.record(key)?.held ?: return false
        return ledger.declineHeld(key, held.hash)
    }

    /** Put the server's save for this game on the card: undoing a held change, settling a conflict, or bringing back a deleted save. */
    fun takeServers(key: String, card: CardFile): GameStatus = decide(key, card) { game ->
        val remote = server.current(game) ?: return@decide status(game, card, GameState.FAILED, "The server has no save for this game.")
        val before = card.stat() ?: return@decide status(game, card, GameState.FAILED, "The memory card cannot be found.")
        val bytes = card.read()
        ledger.edit(key) { it.held = null; it.conflict = null; it.goneSinceMillis = null }
        apply(listOf(Pull(game, remote)), card, bytes, Ps2Card(bytes), before).getValue(key)
    }

    /**
     * Puts an earlier version of this game's save, from the server's history, on the card and makes it
     * the current save everywhere. Every other game on the card is left as it is.
     *
     * It is all or nothing. The save on the card must already be on the server, so that nothing unsent
     * is replaced; and if the restored card cannot then be sent, the card is put back as it was.
     */
    fun takeVersion(key: String, card: CardFile, version: ChannelSave): GameStatus = decide(key, card) { game ->
        fun say(state: GameState, detail: String) = status(game, card, state, detail)
        val before = card.stat() ?: return@decide say(GameState.FAILED, "The memory card cannot be found.")
        val bytes = card.read()
        val record = ledger.record(key)
        val wasHash = record?.uploadedHash
        val wasMd5 = record?.syncedMd5
        val mine = Ps2Card.fingerprint(Ps2Card(bytes).foldersOf(game.saveTarget))
        if (mine != null && mine != wasHash) return@decide say(GameState.FAILED, "The save on this device has not been uploaded yet. Sync it first, so that it is kept.")
        val taken = apply(listOf(Pull(game, version)), card, bytes, Ps2Card(bytes), before).getValue(key)
        if (taken.state != GameState.RECEIVED) return@decide taken
        log("${game.rom.nameNoExtension}: an earlier save was restored to the card at your request")
        val sent = runCatching {
            val now = card.read()
            send(game, card, now, Ps2Card.fingerprint(Ps2Card(now).foldersOf(game.saveTarget))!!, server.current(game), ::say)
        }.getOrNull()
        if (sent?.state == GameState.SENT) {
            // What was just sent is a second copy of the version restored: set aside, so it takes no place in the history.
            runCatching { server.current(game)?.let(server::pin) }
                .onFailure { log("${game.rom.nameNoExtension}: the copy sent again could not be set aside on the server, so it takes a place in the history there (${it.message ?: it.javaClass.simpleName})") }
            return@decide sent
        }
        // Not made current on the server, so the next pass would only undo it: the card goes back as it was.
        card.write(bytes)
        if (wasHash != null) runCatching { ledger.markUploaded(key, wasHash) }
        ledger.edit(key) { it.syncedMd5 = wasMd5; it.pending = null }
        log("${game.rom.nameNoExtension}: the restored save could not be uploaded, so the card was put back as it was")
        say(GameState.FAILED, "The server could not be reached, so nothing was changed.")
    }

    /**
     * The game's save is gone from the card and is not wanted back: it is removed from the server as well.
     * Only on the user's confirmed word. Nothing on the card is touched.
     */
    fun deleteEverywhere(key: String): GameStatus {
        val game = byKey[key] ?: return GameStatus(key, key, null, null, GameState.FAILED, "This game is no longer on the server.")
        return try {
            server.current(game)?.let(server::delete)
            ledger.edit(key) { it.goneSinceMillis = null; it.syncedMd5 = null; it.uploadedHash = null; it.conflict = null; it.held = null }
            log("${game.rom.nameNoExtension}: save deleted from the server at your request")
            GameStatus(key, game.rom.nameNoExtension, game.rom.platform, null, GameState.EMPTY, "Deleted from the server too.")
        } catch (error: Exception) {
            GameStatus(key, game.rom.nameNoExtension, game.rom.platform, null, GameState.FAILED, error.message ?: error.javaClass.simpleName)
        }
    }

    fun handles(key: String): Boolean = key in byKey

    private inline fun decide(key: String, card: CardFile, action: (CardGame) -> GameStatus): GameStatus {
        val game = byKey[key] ?: return GameStatus(key, key, null, card.path, GameState.FAILED, "This game is no longer on the server.")
        return try {
            action(game)
        } catch (error: Exception) {
            status(game, card, GameState.FAILED, error.message ?: error.javaClass.simpleName)
        }
    }

    private fun status(game: CardGame, card: CardFile, state: GameState, detail: String) =
        GameStatus(keyFor(game), game.rom.nameNoExtension, game.rom.platform, card.path, state, detail)

    companion object {
        fun keyFor(game: CardGame): String = BackupRunner.keyFor(game.rom)
    }
}
