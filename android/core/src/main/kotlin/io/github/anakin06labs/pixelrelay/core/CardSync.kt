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
 * A card that takes long to read: it is read again only when it has changed since (PR-SYNC-6). An emulator has two, and a game
 * writes on one. [kept] outlives the card's own object. A card whose time is of the last seconds is never taken from there: its
 * time is told in whole seconds, and it may have been written twice in one. A card is over eight megabytes, most of it empty:
 * it is kept packed, so that it takes little of the device's memory between two looks.
 */
class CardOnce(private val card: CardFile, private val kept: MutableMap<String, Kept>, private val clock: () -> Long = System::currentTimeMillis) : CardFile by card {
    class Kept(val stat: Pair<Long, Long>, bytes: ByteArray) {
        private val size = bytes.size
        private val packed: ByteArray = java.io.ByteArrayOutputStream().also { out ->
            val packer = java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED)
            try { java.util.zip.DeflaterOutputStream(out, packer, 1 shl 16).use { it.write(bytes) } } finally { packer.end() }
        }.toByteArray()
        /** How much is held. */
        val held: Int get() = packed.size

        /** The card as it was read; null when it cannot be had whole. */
        fun bytes(): ByteArray? = java.util.zip.InflaterInputStream(packed.inputStream()).use { from ->
            val whole = ByteArray(size); var at = 0
            while (at < size) { val read = from.read(whole, at, size - at); if (read < 0) return null; at += read }
            whole
        }
    }

    private var last: Pair<Long, Pair<Long, Long>?>? = null
    override fun stat(): Pair<Long, Long>? = card.stat().also { last = clock() to it }

    override fun read(): ByteArray {
        val now = last?.takeIf { clock() - it.first in 0 until 1_000 }?.second ?: stat()
        kept[path]?.takeIf { it.stat == now }?.bytes()?.let { return it }
        return card.read().also { if (now != null && clock() - now.second > SETTLED) kept[path] = Kept(now, it) else kept.remove(path) }
    }
    override fun write(data: ByteArray) { kept.remove(path); last = null; try { card.write(data) } finally { kept.remove(path) } }

    private companion object { const val SETTLED = 3_000L }
}

/**
 * The card of an emulator that has not made one yet: it reads as a new, empty card does, and is there once a save has been
 * put on it (PR-FIND-1). An emulator makes its card as the first game starts, which is too late for that game.
 */
class FirstCard(private val card: CardFile, /** No card is in any slot. */ private val alone: Boolean = true) : CardFile by card {
    override val made: Boolean get() = card.stat() != null
    override fun stat(): Pair<Long, Long>? = card.stat() ?: (Ps2Card.NEW_SIZE.toLong() to 0L)
    /** Without any card no game has been started, however long the emulator has been open: nothing has the card in use. */
    override fun emulatorRunning(): Boolean = (made || !alone) && card.emulatorRunning()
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
    /** Which game here a save on a card is of, by the code its folders carry, and which of the server's games are here (PR-MATCH-2, PR-MATCH-4). */
    private val device: GamesHere,
    private val settings: SuspicionSettings = SuspicionSettings(),
    private val quietMillis: Long = 60_000,
    /** The quiet a card needs when the save on it looks whole: seconds, in the app. See [quietFor]. */
    private val soonMillis: Long = quietMillis,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    /** The same for a save that moved, with the server's number of its game: a name says nothing certain of which game it is. */
    private val moved: (String, Long) -> Unit = { said, _ -> log(said) },
    /** The cards have been read: what else needs the way to them may go now. */
    private val afterRead: () -> Unit = {},
    /**
     * What every record of this runner's saves carries after the game's number: the emulator whose cards
     * these are. A save is a game and the place it sits in, so the same game on two emulators' cards is
     * two saves, each with its own records here and its own history on the server.
     */
    private val keySuffix: String = "",
    /** Whether sync is paused at this moment: Pause counts in the middle of a look too, before each save. */
    private val pausedNow: () -> Boolean = { false },
    /** The one game this look is for, by its number on the server (PR-DISKO-1.3): no other game's save is compared, sent or fetched. Null for every game. */
    private val only: Long? = null,
) {
    private fun looseKey(code: String) = "card:$code$keySuffix"
    private fun codeOf(target: String) = target.drop(2).take(CODE)

    /** A game's saves on the cards, as one: where they are, and whose they are. */
    private sealed interface Whose {
        class Game(val game: CardGame, val here: HereGame?) : Whose
        /** Of a game here that the server does not have. */
        class Local(val here: HereGame) : Whose
        class Later(val here: HereGame?) : Whose
        object Nobody : Whose
    }

    private fun knows(game: CardGame, print: String) = ledger.record(keyFor(game))?.let { it.uploadedHash == print || it.versions.any { version -> version.hash == print } } == true

    /**
     * Whose the saves of one code are (PR-MATCH-2). The server may have several games of that code: another kind of file of the same
     * disc is another game. The one whose file is here is meant, unless the save is still as it was made in the one before it.
     */
    private fun whose(code: String, of: List<CardGame>, print: String): Whose {
        val before = of.filter { ledger.record(keyFor(it))?.uploadedHash != null }
        val asked = LocalSave(null, code, code, java.io.File(code))
        // Of two files here with this code the save is each one's: one noted for the other is not another game's (PR-MATCH-2.6).
        val sharing = device.sharing(asked)
        fun stillOf(signature: String?) = before.firstOrNull { val game = ledger.record(keyFor(it))?.game; game != null && signature != null && game != signature && game !in sharing && knows(it, print) }?.let { Whose.Game(it, null) }
        // What the saves of this code were at the last look, and the game they were then of: unchanged since, they still are.
        val was = ledger.note(looseKey(code))
        fun other(here: HereGame): Whose? = if (was == null) stillOf(here.signature) else if (here.signature == null || was.game == here.signature || was.game in sharing || was.hash != print && before.none { keyFor(it) == was.key && knows(it, print) }) null
            else before.firstOrNull { keyFor(it) == was.key }?.let { Whose.Game(it, null) } ?: Whose.Nobody
        fun known() = before.let { all -> all.firstOrNull { knows(it, print) } ?: all.maxByOrNull { ledger.record(keyFor(it))?.syncedAtMillis ?: 0 } }?.let { Whose.Game(it, null) }
        val owner = device.owner(asked)
        // Its game is not seen, and a folder cannot be read now: as the server has it, it is still that game's. Changed since, it waits until the games can be read (PR-MATCH-4.4).
        if (owner is Owner.Unsure && owner.unseen) return known()?.let { if (ledger.record(keyFor(it.game))?.uploadedHash == print) it else Whose.Later(null) } ?: Whose.Nobody
        return when (owner) {
            is Owner.Of -> other(owner.game) ?: of.firstOrNull { it.rom.id == owner.rom.id }?.let { Whose.Game(it, owner.game) } ?: Whose.Local(owner.game)
            is Owner.Local -> other(owner.game) ?: Whose.Local(owner.game)
            is Owner.Unsure -> Whose.Later(owner.game)
            is Owner.Several, Owner.Nobody -> known() ?: Whose.Nobody
        }
    }

    /** The key a game's save is recorded under by this runner. */
    fun keyFor(game: CardGame): String = SyncRunner.keyFor(game.rom) + keySuffix

    private val byKey = games.associateBy { keyFor(it) }

    private class Pull(val game: CardGame, val save: ChannelSave, /** The player picked it over the one here. */ val picked: Boolean = false)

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
    /** The card as the console will see it, see [Ps2Card.asSeen]: everything that is read of it, sent, or added to goes by that. */
    private fun CardFile.seen(): ByteArray = Ps2Card.asSeen(read())

    private class Loaded(val card: CardFile, val before: Pair<Long, Long>, val bytes: ByteArray, val parsed: Ps2Card) {
        val pulls = mutableListOf<Pull>()
        val names: List<String> = parsed.names()
        fun holds(game: CardGame): Boolean = names.any { it.startsWith(game.saveTarget) }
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
        val age = present.map { clock() - it.second.second }.filter { it >= 0 }.minOrNull() ?: Long.MAX_VALUE
        val loaded = present.map { (card, before) ->
            val bytes = card.read()
            if (card.stat() != before) return all(GameState.WRITING, writing)
            runCatching { Ps2Card.asSeen(bytes).let { seen -> Loaded(card, before, seen, Ps2Card(seen)) } }.getOrElse { throw CardUnreadable("the memory card is damaged and cannot be read: ${card.path}") }
        }
        afterRead()
        // Whose each save on the cards is, before anything is compared: by the code its folders carry.
        // A number on the server that stands for another file than it did: what is recorded under it is another game's (PR-MATCH-1).
        if (!planning) for (game in games) ledger.record(keyFor(game))?.let { if (!game.rom.isStill(it.there)) ledger.setAside(keyFor(game)) }
        val byCode = games.groupBy { codeOf(it.saveTarget).uppercase() }
        val onCards = loaded.flatMap { it.names }.filter { it.length >= 2 + CODE }.map { codeOf(it).uppercase() }.distinct()
        val prints = onCards.associateWith { code -> loaded.firstNotNullOfOrNull { one -> runCatching { Ps2Card.fingerprint(foldersBy(one.parsed, code)) }.getOrNull() } }
        // A save written since the last look: its game's file is read once more before anything is recorded under it (PR-MATCH-2).
        for ((code, print) in prints) if (ledger.note(looseKey(code))?.hash != print) device.fileOf(LocalSave(null, code, code, java.io.File(code)))?.let(device::still)
        val owners = prints.mapNotNull { (code, print) -> print?.let { code to whose(code, byCode[code].orEmpty(), it) } }.toMap()
        if (!planning) for ((code, whose) in owners) {
            val (here, key) = when (whose) { is Whose.Game -> whose.here to keyFor(whose.game); is Whose.Local -> whose.here to looseKey(code); is Whose.Later -> whose.here to looseKey(code); Whose.Nobody -> null to "" }
            if (whose is Whose.Game && here?.signature != null) ledger.takeBack(key, here.signature)
            // A save that is another game's than at the last look and is not compared yet is noted once that is known.
            here?.signature?.let { if (whose !is Whose.Later || ledger.note(looseKey(code)) == null) ledger.setNote(looseKey(code), SaveNote(prints[code], it, key)) }
        }
        val loose = owners.mapNotNull { (code, whose) -> kept(code, whose, loaded) }
        // A game that has reached the server since goes on with what was kept of its save here.
        if (!planning) for ((code, whose) in owners) if (whose is Whose.Game && whose.here != null && ledger.record(looseKey(code))?.game.let { it == null || it == whose.here.signature }) ledger.adopt(looseKey(code), keyFor(whose.game))
        // Changed a moment ago. When every save on the cards is one that is known here, it is this app that has just written them, or they
        // were whole when they were read before, and nothing is owed a wait. Anything else still waits.
        if (age < quietMillis) {
            // A look for one game waits for that game's save alone.
            fun asked(game: CardGame) = only == null || game.rom.id == only
            val new = prints.filter { (code, print) -> byCode[code].orEmpty().let { of -> of.any(::asked) && (print == null || of.none { knows(it, print) }) } }.keys
                .map { code -> code to ((owners[code] as? Whose.Game)?.game ?: byCode.getValue(code).first()) }
            val missing = games.any { game -> asked(game) && codeOf(game.saveTarget).uppercase() !in prints && ledger.record(keyFor(game))?.let { it.uploadedHash != null && !it.leftWithGame } == true }
            if (missing || new.any { (code, game) -> age < quietFor(game, code, loaded) }) return all(GameState.WRITING, writing) + loose
        }

        val statuses = mutableListOf<GameStatus>()
        for (game in games) {
            if (only != null && game.rom.id != only) continue
            val recorded = ledger.record(keyFor(game))?.sourcePath
            val code = codeOf(game.saveTarget).uppercase()
            val whose = owners[code]
            val mine = whose is Whose.Game && whose.game === game
            // Another game's save has this one's place on the card. It makes way only when its own game is gone from here and the server has it as it is.
            if (whose != null && !mine && !(whose is Whose.Game && whose.here == null && device.here(whose.game.rom) == Where.NotHere && ledger.record(keyFor(whose.game))?.uploadedHash == prints[code])) continue
            // Its save is on a card and cannot be read. It is neither sent nor replaced, and the other saves go on (PR-SAFE-6).
            if (code in prints && prints[code] == null) {
                val here = (device.here(game.rom) as? Where.Here)?.game
                val on = loaded.first { it.holds(game) || it.names.any { name -> name.length >= 2 + CODE && codeOf(name).equals(code, ignoreCase = true) } }.card
                if (here != null || recorded != null) statuses += status(game, on, GameState.FAILED, "This save on the memory card is damaged and cannot be read. It is left as it is.").copy(game = here?.path)
                continue
            }
            val holders = if (mine) loaded.filter { it.holds(game) } else emptyList()
            // Followed where its saves are; on two cards, where it was followed before; on none, where it was, else the first.
            val home = holders.firstOrNull { it.card.path == recorded } ?: holders.firstOrNull()
                ?: loaded.firstOrNull { it.card.path == recorded } ?: loaded.first()
            val result = try {
                one(game, home.card, home.bytes, home.parsed, paused || pausedNow(), home.pulls, mine, (whose as? Whose.Game)?.here?.signature)?.copy(game = (device.here(game.rom) as? Where.Here)?.game?.path)
            } catch (error: Exception) {
                log("${game.rom.nameNoExtension}: ${plainly(error)}")
                status(game, home.card, GameState.FAILED, plainly(error) + ".").copy(stop = Stop.of(error))
            } ?: continue
            // Its game is not here: what was played before it went is seen to, and nothing is said of it (PR-MATCH-4).
            if (device.here(game.rom) == Where.NotHere) continue
            val elsewhere = holders.filter { it !== home }.map { it.card.path.substringAfterLast('/') }
            statuses += if (elsewhere.isEmpty()) result
            else result.copy(detail = "${result.detail} Another save for this game is on ${elsewhere.joinToString()}; it stays on this device.")
        }
        statuses += loose
        if (planning) return statuses
        var out: List<GameStatus> = statuses
        for (one in loaded) {
            if (one.pulls.isEmpty()) continue
            if (pausedNow()) { val held = one.pulls.map { keyFor(it.game) }.toSet(); out = out.map { if (it.key in held) it.copy(state = GameState.PAUSED, detail = "Paused. A newer save is on the server.") else it }; continue }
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
        val holders = cards.filter { card -> runCatching { Ps2Card(card.seen()).names().any { it.startsWith(game.saveTarget) } }.getOrDefault(false) }
        return holders.firstOrNull { it.path == recorded } ?: holders.firstOrNull() ?: cards.firstOrNull { it.path == recorded } ?: cards.first()
    }

    /**
     * How long a changed save's card must have been left alone before the save is read. It goes up while its emulator is open, so
     * seconds are enough for one that is whole. A card is written in pieces, and one that cannot be read, holds nothing or
     * is less than the save before it may be half of a save: it has the long wait (PR-SYNC-2.5). So has a second save within ten
     * minutes, unless the player asks for it (PR-SYNC-2.8).
     */
    private fun quietFor(game: CardGame, code: String, cards: List<Loaded>): Long {
        val key = keyFor(game)
        val folders = cards.firstNotNullOfOrNull { one -> runCatching { foldersBy(one.parsed, code) }.getOrNull()?.takeIf { it.isNotEmpty() } } ?: return quietMillis
        val half = Ps2Card.hasNoData(folders) || ledger.record(key)?.uploadedHash?.let { base -> runCatching { doubts(key, base, Ps2Card.blobOf(folders)).isNotEmpty() }.getOrDefault(false) } == true
        return if (half) quietMillis else soonMillis
    }

    /** What speaks against a save being ordinary progress on the version [base]. */
    private fun doubts(key: String, base: String, blob: ByteArray): List<Suspect> =
        ledger.readVersion(key, base).let { was -> Ps2Card.changedParts(was, blob).let { (a, b) -> Suspicion.suspects(a, b, settings) } + listOfNotNull(Suspect(Doubt.MISSING, "part of the save is no longer there, and nothing else in it changed").takeIf { Ps2Card.onlyLost(was, blob) }) }.distinct()

    private fun foldersBy(card: Ps2Card, code: String) = card.foldersWhere { it.length >= 2 + CODE && codeOf(it).equals(code, ignoreCase = true) }

    /** A save on the cards that is no game's on the server: each version of it is kept here, and nothing is sent. Null for one that is a game's there. */
    private fun kept(code: String, whose: Whose, cards: List<Loaded>): GameStatus? {
        // A game that is here and that the server lacks is not looked after at all: nothing of its save is kept, and nothing is said of it (PR-GAME-3).
        val here = when (whose) { is Whose.Game -> return null; is Whose.Local -> return null; is Whose.Later -> whose.here; Whose.Nobody -> null }
        val (one, folders) = cards.firstNotNullOfOrNull { one -> runCatching { foldersBy(one.parsed, code) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { one to it } } ?: return null
        val key = looseKey(code)
        val blob = Ps2Card.blobOf(folders)
        // Left from a game that is not here, unless it was written since it was first seen: then its game is, in a place not known (PR-MATCH-4).
        if (here == null && whose === Whose.Nobody) {
            val now = Ps2Card.fingerprint(folders); val seen = ledger.note(SyncRunner.LEFT + key)
            if (seen == null && !planning) ledger.setNote(SyncRunner.LEFT + key, SaveNote(now, "", key))
            if (seen == null || seen.hash == now) return null
        }
        // A game that was only opened may have left a file all the same. It holds nothing, and is no save (PR-GAME-3).
        if (ledger.record(key) == null && Ps2Card.hasNoData(folders)) return GameStatus(key, here?.stem ?: code, here?.system ?: "ps2", one.card.path, GameState.EMPTY, "No save yet.", game = here?.path)
        if (!planning) runCatching {
            // Another game of this code took the other's place, and its save has changed since: the history so far is the other's.
            val before = ledger.record(key)?.game
            if (before != null && here?.signature != null && before != here.signature && !ledger.knows(key, blob)) ledger.adopt(key, "$key#${before.takeLast(12)}")
            ledger.addVersion(key, blob, folders.mapNotNull { it.modifiedAtMillis }.maxOrNull()?.takeIf { it <= clock() })
                .let { hash -> ledger.keepCard(key, hash) { one.parsed.only { it.length >= 2 + CODE && codeOf(it).equals(code, ignoreCase = true) } } }
            if (here?.signature != null && ledger.record(key)?.game == null) ledger.edit(key) { it.game = here.signature }
        }
        return if (whose is Whose.Later) GameStatus(key, here?.stem ?: code, here?.system ?: "ps2", one.card.path, GameState.WAITING_FOR_SERVER, "Recorded on this device. It will be uploaded when its game has been compared with the server's.", game = here?.path, uncompared = true)
        else GameStatus(key, here?.stem ?: code, here?.system ?: "ps2", one.card.path, GameState.NO_GAME, if (here == null) "Its game was not found on this device." else "This game is not on the server.", game = here?.path)
    }

    private fun one(game: CardGame, card: CardFile, bytes: ByteArray, parsed: Ps2Card, paused: Boolean, pulls: MutableList<Pull>, mine: Boolean, signature: String?): GameStatus? {
        val key = keyFor(game)
        val record = ledger.record(key)
        val folders = if (mine) parsed.foldersOf(game.saveTarget) else emptyList()
        val local = Ps2Card.fingerprint(folders)
        val where = device.here(game.rom)
        fun say(state: GameState, detail: String) = status(game, card, state, detail)

        if (!planning && local != null && (record?.leftWithGame == true || (signature != null && record != null && record.game != signature))) ledger.edit(key) { it.leftWithGame = false; if (signature != null) it.game = signature }

        // It was on the card and is not any more. With its game gone from here too it comes back with the game (PR-MATCH-4); else it is put back (PR-SAFE-4).
        val unsent = if (local == null) ledger.unsent(key)?.takeIf { ledger.hasCard(key, it) } else null
        val gone = local == null && (record?.uploadedHash != null || unsent != null)
        if (gone && where != Where.Unknown && where !is Where.Here) {
            if (!planning && !record!!.leftWithGame) ledger.edit(key) { it.leftWithGame = true }
            return null
        }
        // Every version is kept here first, whether or not it can go anywhere now (PR-SAFE-1, PR-SYNC-4).
        if (local != null && !planning) {
            ledger.addVersion(key, Ps2Card.blobOf(folders), here = true)
            keepCard(game, local, parsed)
            ledger.edit(key) { it.title = game.rom.nameNoExtension; it.sourcePath = card.path; it.onCard = true; if (signature != null) it.game = signature }
        }
        if (paused) {
            if (local == null) return null
            return say(GameState.PAUSED, if (local == record?.uploadedHash) "Paused. Nothing has changed." else "Paused. A change is on the card and waiting.")
        }

        val remote = try {
            server.current(game)
        } catch (error: Exception) {
            if (local == null) return if (gone && where is Where.Here) say(GameState.WAITING_FOR_SERVER, "The save is not on the memory card. It will be put back when the server can be reached.") else null
            return if (local == record?.uploadedHash) say(GameState.IN_SYNC, SyncRunner.NOT_ASKED).copy(compared = false)
            else say(GameState.WAITING_FOR_SERVER, "Changed on this device. It will be uploaded when the server can be reached.")
        }

        if (local == null) {
            // Never saved here. A save on the server is put on the card so the game is ready to continue,
            // when the game itself is on this device.
            if (where !is Where.Here) return null
            // Saved here and never sent, or gone from the server as well: the copy kept here is what comes back (PR-SAFE-4, PR-SYNC-4).
            val kept = unsent ?: if (remote == null && gone) (listOfNotNull(record?.uploadedHash) + record?.versions.orEmpty().map { it.hash }.reversed()).firstOrNull { ledger.hasCard(key, it) } else null
            if (kept != null) {
                if (remote != null && (record?.syncedMd5 == null || remote.md5 != record.syncedMd5)) return conflict(key, kept, remote, "The save here and the one on your server both changed since they last matched.", ::say)
                if (planning) return say(GameState.SENT, "Will be uploaded.")
                val stored = sendKept(game, kept, remote) ?: return say(GameState.WAITING_FOR_SERVER, MOVED_ON)
                pulls += Pull(game, stored)
                return say(GameState.RECEIVED, "The last save kept on this device was put back.")
            }
            if (remote == null) return if (gone) say(GameState.FAILED, "The save is not on the memory card any more, and the server has none.") else null
            // A card the emulator made and nothing has used yet holds nothing to lose: the server's own card
            // for this game takes its place, as the emulator's own "Import" would put one there. A card that
            // is not formatted and not blank either is something this app does not understand, and is left.
            if (!parsed.formatted && !parsed.blank) return say(GameState.WAITING_FOR_EMULATOR, "A save is on the server. The memory card here cannot be read, so it is left as it is.")
            pulls += Pull(game, remote)
            return say(GameState.RECEIVED, "Downloaded.")
        }

        val blob = Ps2Card.blobOf(folders)
        val baseLocal = record?.uploadedHash
        val baseServer = record?.syncedMd5

        // The player has picked the server's save over this very one, and the emulator had the card open then (PR-SAFE-2).
        if (remote != null && record?.picked == Picked(local, remote.md5)) return pull(game, remote, where, pulls, ::say, picked = true)
        // Or the one here over the server's, and it could not be sent then.
        if (remote != null && record?.picked == Picked(local, remote.md5, mine = true)) return send(game, card, bytes, local, remote, ::say)
        record?.conflict?.let { open ->
            if (open.localHash == local && remote?.md5 == open.serverMd5) return say(GameState.CONFLICT, open.reason)
            if (!planning) ledger.edit(key) { it.conflict = null }
        }
        // A held version stands only while the server has not moved on: once it has, the two are compared again, so a newer save is never missed.
        if (remote == null || baseServer == null || remote.md5 == baseServer) {
            if (record?.held?.hash == local) return say(GameState.HELD, "Held because ${record.held!!.reasons.joinToString("; ")}.")
            if (record != null && local in record.declined) return say(GameState.IN_SYNC, SyncRunner.KEPT_HERE).copy(seen = false)
        }

        if (remote == null) return send(game, card, bytes, local, null, ::say)
        if (baseLocal == null || baseServer == null) {
            // First meeting: the two hashes are of different things, so compare the saves themselves.
            val there = Ps2Card(Ps2Card.asSeen(server.unit(remote))).foldersOf(game.saveTarget)
            if (Ps2Card.fingerprint(there) == local) {
                if (!planning) settle(key, local, remote)
                return say(GameState.IN_SYNC, "Up to date.")
            }
            // The emulator went back to a card it used before, and the save on it is one the server has had from here (PR-SAFE-2).
            if (record != null && local in record.agreedBefore) return pull(game, remote, where, pulls, ::say)
            // One that holds nothing is not a save to choose: the one that does goes over it.
            if (Ps2Card.hasNoData(folders)) return pull(game, remote, where, pulls, ::say)
            if (there.isNotEmpty() && Ps2Card.hasNoData(there)) return send(game, card, bytes, local, remote, ::say)
            return conflict(key, local, remote, "This device and the server each have a save for this game, and they differ.", ::say)
        }
        val localSame = local == baseLocal
        val serverSame = remote.md5 == baseServer
        return when {
            localSame && serverSame -> say(GameState.IN_SYNC, "Up to date.")
            localSame -> pull(game, remote, where, pulls, ::say)
            serverSame -> {
                // A version waiting to be sent was already judged, or was approved by the user: not judged again.
                val reasons = if (local == record!!.pending) emptyList() else if (local in record.uploadedHashes) listOf(Suspect(Doubt.OLDER, "the save went back to an earlier version that was already backed up"))
                else doubts(key, baseLocal, blob)
                if (reasons.isNotEmpty() && planning) {
                    say(GameState.HELD, "Held because ${reasons.joinToString("; ") { it.said }}.")
                } else if (reasons.isNotEmpty()) {
                    ledger.edit(key) { it.held = HeldChange(local, reasons.map { it.said }, clock(), reasons.map { it.doubt }) }
                    log("${game.rom.nameNoExtension}: not uploaded, ${reasons.joinToString("; ") { it.said }}")
                    say(GameState.HELD, "Held because ${reasons.joinToString("; ") { it.said }}.")
                } else {
                    send(game, card, bytes, local, remote, ::say)
                }
            }
            else -> {
                // Both differ from what was last noted. If the card already holds the server's save (it was put
                // there and the app was stopped before that was written down), the two are in step, not at odds.
                val theirs = runCatching { Ps2Card.fingerprint(Ps2Card(Ps2Card.asSeen(server.unit(remote))).foldersOf(game.saveTarget)) }.getOrNull()
                if (theirs == local) {
                    if (!planning) settle(key, local, remote)
                    say(GameState.IN_SYNC, "Up to date.")
                } else conflict(key, local, remote, "The save here and the one on your server both changed since they last matched.", ::say)
            }
        }
    }

    /** A newer save goes on the card, when its game is here. For one that is not, it comes with the game (PR-MATCH-4). */
    private fun pull(game: CardGame, remote: ChannelSave, where: Where, pulls: MutableList<Pull>, say: (GameState, String) -> GameStatus, picked: Boolean = false): GameStatus {
        if (where !is Where.Here) return say(GameState.EMPTY, "The game is not on this device. Its newer save is on the server.")
        pulls += Pull(game, remote, picked)
        return say(GameState.RECEIVED, "Downloaded.")
    }

    /**
     * Has the server put each fetched game into the card, checks every result, then replaces the card
     * once. A result is refused when the game asked for is missing from it or any other game changed.
     */
    private fun apply(pulls: List<Pull>, card: CardFile, original: ByteArray, parsed: Ps2Card, before: Pair<Long, Long>, byUser: Boolean = false): Map<String, GameStatus> {
        val results = mutableMapOf<String, GameStatus>()
        // A card this app does not understand is never replaced, whoever asks: nobody knows what is on it (PR-CARD-1).
        if (!parsed.formatted && !parsed.blank) return pulls.associate { keyFor(it.game) to status(it.game, card, GameState.FAILED, "The memory card here cannot be read, so it is left as it is.").copy(stop = Stop.CARD) }
        @Suppress("NAME_SHADOWING") val pulls = pulls.filter { pull -> stillHere(pull.game).also { if (!it) results[keyFor(pull.game)] = status(pull.game, card, GameState.WAITING_FOR_SERVER, CHANGED_GAME) } }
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
                val merged = Ps2Card.asSeen(if (fresh) server.unit(pull.save) else server.merge(pull.save, current))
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
                // Another device's save is empty where this one has data: never put that in place by itself.
                val mine = currentCard.foldersOf(pull.game.saveTarget)
                if (!byUser && !pull.picked && mine.isNotEmpty() && !Ps2Card.hasNoData(mine) && Ps2Card.hasNoData(mergedCard.foldersOf(pull.game.saveTarget))) {
                    results[key] = conflict(key, Ps2Card.fingerprint(mine)!!, pull.save, "The server's save for this game is empty, and this device's is not.") { state, detail -> status(pull.game, card, state, detail) }
                    continue
                }
                current = merged
                currentCard = mergedCard
                done += pull
            } catch (error: Exception) {
                results[key] = status(pull.game, card, GameState.FAILED, plainly(error) + ".").copy(stop = Stop.of(error))
            }
        }
        if (done.isEmpty()) return results
        if (card.emulatorRunning() || card.stat() != before) {
            for (pull in done) results[keyFor(pull.game)] = status(pull.game, card, GameState.WAITING_FOR_EMULATOR, "A newer save is on the server. It will be put on the card once the card is left alone.")
            return results
        }
        // The card as it is, byte by byte, with a write that was left open on it.
        card.keepUndo(card.read())
        // What each save replaces is kept in the history of the game it is of, before the card is touched (PR-SAFE-1).
        for (pull in done) parsed.foldersOf(pull.game.saveTarget).takeIf { it.isNotEmpty() }?.let { old ->
            val print = Ps2Card.fingerprint(old)!!
            val of = games.firstOrNull { it.saveTarget == pull.game.saveTarget && it !== pull.game && knows(it, print) && !knows(pull.game, print) } ?: pull.game
            ledger.addVersion(keyFor(of), Ps2Card.blobOf(old))
            keepCard(of, print, parsed)
            if (of !== pull.game) ledger.edit(keyFor(of)) { it.leftWithGame = true; it.sourcePath = null }
        }
        card.write(current)
        for (pull in done) {
            val key = keyFor(pull.game)
            val folders = currentCard.foldersOf(pull.game.saveTarget)
            ledger.addVersion(key, Ps2Card.blobOf(folders), pull.save.madeAt)
            ledger.edit(key) { it.title = pull.game.rom.nameNoExtension; it.sourcePath = card.path; it.onCard = true }
            keepCard(pull.game, Ps2Card.fingerprint(folders)!!, currentCard)
            settle(key, Ps2Card.fingerprint(folders)!!, pull.save)
            moved("${pull.game.rom.nameNoExtension}: newer save downloaded to the memory card", pull.game.rom.id)
            results[key] = status(pull.game, card, GameState.RECEIVED, "Downloaded.")
        }
        return results
    }

    private fun othersChanged(before: Ps2Card, after: Ps2Card, target: String): Boolean {
        // One that was damaged before cannot be compared. It has to be there and damaged still.
        fun others(card: Ps2Card) = card.names().filter { !it.startsWith(target) }.associateWith { name -> runCatching { Ps2Card.fingerprint(card.foldersWhere { it == name }) }.getOrDefault("damaged") }
        return others(before) != others(after)
    }

    private fun send(game: CardGame, card: CardFile, bytes: ByteArray, local: String, expected: ChannelSave?, say: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return say(GameState.SENT, "Will be uploaded.")
        if (!stillHere(game)) return say(GameState.WAITING_FOR_SERVER, CHANGED_GAME)
        val key = keyFor(game)
        ledger.edit(key) { it.pending = local }
        val stored = server.push(game, bytes, expected)
            ?: return say(GameState.WAITING_FOR_SERVER, MOVED_ON)
        settle(key, local, stored)
        moved("${game.rom.nameNoExtension}: uploaded", game.rom.id)
        return say(GameState.SENT, "Uploaded.")
    }

    /** Keeps the card a version of this game's save is on: from that it can be sent again, and put back (PR-SAFE-5). */
    private fun keepCard(game: CardGame, hash: String, card: Ps2Card) { runCatching { ledger.keepCard(keyFor(game), hash) { card.only { it.startsWith(game.saveTarget) } } }.onFailure { log("${game.rom.nameNoExtension}: a copy of the save could not be kept (${plainly(it)})") } }

    /** Sends a version from the card it was kept on. Null when the server's save has moved on. */
    private fun sendKept(game: CardGame, hash: String, expected: ChannelSave?): ChannelSave? {
        val stored = server.push(game, Ps2Card.asSeen(ledger.cardWith(keyFor(game), hash) ?: error("the copy kept on this device could not be read")), expected) ?: return null
        settle(keyFor(game), hash, stored)
        moved("${game.rom.nameNoExtension}: a save kept on this device was uploaded", game.rom.id)
        return stored
    }

    /**
     * The same as [SyncRunner.sendOwed] for a save that was on a memory card: the server is given the copy of the card kept with that
     * version, and takes this game's save from it. False too for one whose card was not kept.
     */
    fun sendOwed(key: String): Boolean {
        val game = byKey[key] ?: return false
        val record = ledger.record(key) ?: return false
        if (pausedNow() || !SyncRunner.owes(ledger, key, game.rom, device.here(game.rom)) || !stillHere(game)) return false
        val hash = ledger.unsent(key)?.takeIf { ledger.hasCard(key, it) } ?: return false
        val blob = ledger.readVersion(key, hash)
        if (Ps2Card.hasNoData(Ps2Card(Ps2Card.asSeen(ledger.cardWith(key, hash) ?: return false)).foldersOf(game.saveTarget))) return false
        val theirs = server.current(game)
        if (theirs != null && theirs.md5 != record.syncedMd5) return false
        if (record.uploadedHash?.let { doubts(key, it, blob).isNotEmpty() } == true) return false
        return sendKept(game, hash, theirs) != null
    }

    /** Whether the game's file here is the one it was compared as, read again now. */
    private fun stillHere(game: CardGame): Boolean = (device.here(game.rom) as? Where.Here)?.let { device.still(it.game.path) } != false

    private fun conflict(key: String, local: String, remote: ChannelSave, reason: String, say: (GameState, String) -> GameStatus): GameStatus {
        if (planning) return say(GameState.CONFLICT, reason)
        if (ledger.record(key)?.conflict?.let { it.localHash == local && it.serverMd5 == remote.md5 } != true) {
            ledger.edit(key) { it.conflict = Conflict(local, remote.saveId, remote.md5, reason, clock(), sentAtMillis = remote.madeAt) }
            log("${byKey[key]?.rom?.nameNoExtension ?: key}: $reason")
        }
        return say(GameState.CONFLICT, reason)
    }

    private fun settle(key: String, local: String, remote: ChannelSave) {
        ledger.markUploaded(key, local)
        val there = byKey[key]?.rom?.content
        ledger.edit(key) { it.syncedMd5 = remote.md5; it.conflict = null; it.picked = null; it.held = null; it.leftWithGame = false; it.onCard = true; it.there = there; it.versions.firstOrNull { one -> one.hash == local }?.serverMd5 = remote.md5 }
    }

    // ---- the user's decisions ----

    /** A held change is real progress after all, or in a conflict this device's save wins: send it as the current save. */
    fun sendMine(key: String, card: CardFile): GameStatus = decide(key, card) { game ->
        val bytes = card.seen()
        val local = Ps2Card.fingerprint(Ps2Card(bytes).foldersOf(game.saveTarget))
        // The save chosen is not on the card any more: the copy of it that was kept is.
        if (local == null) return@decide ledger.record(key)?.conflict?.localHash?.takeIf { ledger.hasCard(key, it) }?.let { putKept(game, card, it, ledger.record(key)?.conflict?.serverMd5) }
            ?: status(game, card, GameState.FAILED, "This game's save is no longer on the memory card.")
        // The choice is about the save that was shown, by its contents (PR-SAFE-2). An older one is on the card again: the one that was shown
        // goes back on it. One made since is not sent in its place and not written over: it is asked about.
        val chosen = ledger.record(key)?.let { it.conflict?.localHash ?: it.held?.hash }
        if (chosen != null && chosen != local) {
            val open = ledger.record(key)!!
            if (ledger.wasBefore(key, local, chosen) && ledger.hasCard(key, chosen)) return@decide putKept(game, card, chosen, open.conflict?.serverMd5 ?: open.syncedMd5)
            ledger.addVersion(key, Ps2Card.blobOf(Ps2Card(bytes).foldersOf(game.saveTarget))); keepCard(game, local, Ps2Card(bytes))
            val theirs = if (open.conflict == null) null else server.current(game)
            return@decide if (theirs == null) status(game, card, GameState.FAILED, "The save changed while this was waiting. Look again.")
            else conflict(key, local, theirs, "The save here and the one on your server both changed since they last matched.") { state, detail -> status(game, card, state, detail) }
        }
        ledger.addVersion(key, Ps2Card.blobOf(Ps2Card(bytes).foldersOf(game.saveTarget)))
        val record = ledger.record(key)
        // What was held is progress after all: that stands from here on, also when the server cannot be reached now. In a
        // conflict the question stays open until this save has gone, for the server's may be another one by then.
        if (record?.conflict == null) ledger.edit(key) { it.held = null; it.pending = local }
        fun say(state: GameState, detail: String) = status(game, card, state, detail)
        val asked = runCatching { server.current(game) }
        // The server does not answer: what was picked is kept, and carried out once it does, if neither save has changed by then (PR-SAFE-2).
        asked.exceptionOrNull()?.let { error ->
            if (!silent(error) || record == null) throw error
            record.conflict?.let { open -> ledger.edit(key) { it.conflict = null; it.picked = Picked(local, open.serverMd5, mine = true) } }
            return@decide say(GameState.WAITING_FOR_SERVER, SyncRunner.PICK_KEPT).copy(stop = Stop.NO_ANSWER)
        }
        val remote = asked.getOrNull()
        // The user chose between the saves they were shown. Another device has sent one since: it is shown first (PR-SAFE-2).
        val shown = record?.conflict?.serverMd5 ?: record?.syncedMd5
        if (remote != null && shown != null && remote.md5 != shown) return@decide conflict(key, local, remote, "The save here and the one on your server both changed since they last matched.", ::say)
        send(game, card, bytes, local, remote, ::say)
    }

    private fun silent(error: Throwable): Boolean = answerOf(error).let { it == Answer.NONE || it == Answer.ERROR }

    /** Put the server's save for this game on the card: undoing a held change, or settling a conflict. */
    fun takeServers(key: String, card: CardFile): GameStatus = decide(key, card) { game ->
        val asked = runCatching { server.current(game) }
        asked.exceptionOrNull()?.let { error ->
            val open = ledger.record(key)?.conflict; val here = Ps2Card.fingerprint(Ps2Card(card.seen()).foldersOf(game.saveTarget))
            if (!silent(error) || open == null || here == null) throw error
            ledger.edit(key) { it.conflict = null; it.picked = Picked(here, open.serverMd5) }
            return@decide status(game, card, GameState.WAITING_FOR_SERVER, SyncRunner.PICK_KEPT).copy(stop = Stop.NO_ANSWER)
        }
        val remote = asked.getOrNull() ?: return@decide status(game, card, GameState.FAILED, "The server has no save for this game.")
        val before = card.stat() ?: return@decide status(game, card, GameState.FAILED, "The memory card cannot be found.").copy(stop = Stop.CARD)
        val bytes = card.seen()
        val local = Ps2Card.fingerprint(Ps2Card(bytes).foldersOf(game.saveTarget))
        if (local != null) ledger.edit(key) { it.picked = Picked(local, remote.md5) }
        apply(listOf(Pull(game, remote)), card, bytes, Ps2Card(bytes), before, byUser = true).getValue(key)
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
        val before = card.stat() ?: return@decide say(GameState.FAILED, "The memory card cannot be found.").copy(stop = Stop.CARD)
        val was = card.read(); val bytes = Ps2Card.asSeen(was)
        val record = ledger.record(key)
        val wasHash = record?.uploadedHash
        val wasMd5 = record?.syncedMd5
        val mine = Ps2Card.fingerprint(Ps2Card(bytes).foldersOf(game.saveTarget))
        if (mine != null && mine != wasHash) return@decide say(GameState.FAILED, "The save on this device has not been uploaded yet. Sync it first, so that it is kept.")
        val taken = apply(listOf(Pull(game, version)), card, bytes, Ps2Card(bytes), before, byUser = true).getValue(key)
        if (taken.state != GameState.RECEIVED) return@decide taken
        moved("${game.rom.nameNoExtension}: an earlier save was restored to the card at your request", game.rom.id)
        val sending = runCatching {
            val now = card.seen()
            send(game, card, now, Ps2Card.fingerprint(Ps2Card(now).foldersOf(game.saveTarget))!!, server.current(game), ::say)
        }
        val sent = sending.getOrNull()
        if (sent?.state == GameState.SENT) {
            // What was just sent is a second copy of the version restored: set aside, so it takes no place in the history.
            runCatching { server.current(game)?.let(server::pin) }
                .onFailure { log("${game.rom.nameNoExtension}: the copy sent again could not be set aside on the server, so it takes a place in the history there (${it.message ?: it.javaClass.simpleName})") }
            return@decide sent
        }
        // Not made current on the server, so the next pass would only undo it: the card goes back as it was.
        card.write(was)
        if (wasHash != null) runCatching { ledger.markUploaded(key, wasHash) }
        ledger.edit(key) { it.syncedMd5 = wasMd5; it.pending = null }
        log("${game.rom.nameNoExtension}: the restored save could not be uploaded, so the card was put back as it was")
        val error = sending.exceptionOrNull()
        say(GameState.FAILED, (if (error == null) MOVED_ON else plainly(error) + ".") + " Nothing was changed.").copy(stop = error?.let(Stop::of))
    }

    /**
     * Puts a version kept only on this device on the card, and makes it the current save everywhere. As with one of the
     * server's, the save on the card must be on the server already, so that nothing unsent is replaced.
     */
    fun takeKept(key: String, card: CardFile, hash: String): GameStatus = decide(key, card) { game ->
        val mine = Ps2Card.fingerprint(Ps2Card(card.seen()).foldersOf(game.saveTarget))
        if (mine != null && mine != ledger.record(key)?.uploadedHash) return@decide status(game, card, GameState.FAILED, "The save on this device has not been uploaded yet. Sync it first, so that it is kept.")
        putKept(game, card, hash, ledger.record(key)?.syncedMd5)
    }

    /** Sends a version kept here, then puts it on the card. [shown] is the server's save the user knows of: another one is shown first (PR-SAFE-2). */
    private fun putKept(game: CardGame, card: CardFile, hash: String, shown: String?): GameStatus {
        val key = keyFor(game)
        fun say(state: GameState, detail: String) = status(game, card, state, detail)
        if (!ledger.hasCard(key, hash)) return say(GameState.FAILED, "This version was kept by an earlier PixelRelay and cannot be put back on a memory card.")
        if (card.emulatorRunning()) return say(GameState.FAILED, "Close the emulator first, then try again.").copy(stop = Stop.OPEN)
        if (!stillHere(game)) return say(GameState.FAILED, CHANGED_GAME)
        val before = card.stat() ?: return say(GameState.FAILED, "The memory card cannot be found.").copy(stop = Stop.CARD)
        val bytes = card.seen()
        val remote = server.current(game)
        if (remote != null && shown != null && remote.md5 != shown) return conflict(key, hash, remote, "The save here and the one on your server both changed since they last matched.", ::say)
        val stored = sendKept(game, hash, remote) ?: return say(GameState.FAILED, MOVED_ON)
        val put = apply(listOf(Pull(game, stored)), card, bytes, Ps2Card(bytes), before, byUser = true).getValue(key)
        // It is the server's current save now, so one that could not be put on the card here arrives like any other.
        return if (put.state == GameState.RECEIVED) say(GameState.SENT, "Restored.") else put
    }

    fun handles(key: String): Boolean = key in byKey

    private inline fun decide(key: String, card: CardFile, action: (CardGame) -> GameStatus): GameStatus {
        val game = byKey[key] ?: return GameStatus(key, key, null, card.path, GameState.FAILED, "This game is no longer on the server.")
        return try {
            action(game)
        } catch (error: Exception) {
            status(game, card, GameState.FAILED, plainly(error) + ".").copy(stop = Stop.of(error))
        }
    }

    private fun status(game: CardGame, card: CardFile, state: GameState, detail: String) =
        GameStatus(keyFor(game), game.rom.nameNoExtension, game.rom.platform, card.path, state, detail)

    companion object {
        /** `SLUS-21242`: the disc's code, which a save's folder name has after its first two letters. */
        private const val CODE = 10
        private const val MOVED_ON = "The server's save changed while this one was being sent. It will be looked at again on the next pass."
        private const val CHANGED_GAME = "The game's file on this device has changed. It is compared with the server's first."
        fun keyFor(game: CardGame): String = SyncRunner.keyFor(game.rom)
    }
}
