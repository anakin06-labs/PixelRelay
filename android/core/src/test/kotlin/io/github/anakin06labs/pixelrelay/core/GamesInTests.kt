package io.github.anakin06labs.pixelrelay.core

import java.io.File

/** A device whose games are known: each file here with the server's game it is, or null for one the server lacks. */
class KnownTies(private val signature: (LocalGame) -> String? = { "sig:" + it.path }, private val now: () -> List<Pair<LocalGame, RemoteRom?>>) : Tied {
    constructor(pairs: List<Pair<LocalGame, RemoteRom?>>) : this(now = { pairs })
    private val pairs get() = now()
    override fun of(game: LocalGame): Tie = pairs.firstOrNull { it.first.path == game.path }?.second?.let { Tie.Same(it) } ?: Tie.NotThere
    override fun here(rom: RemoteRom): Presence = pairs.firstOrNull { it.second?.id == rom.id }?.let { Presence.Here(it.first) } ?: Presence.NotHere
    override fun signatureOf(game: LocalGame): String? = signature(game)
}

fun gameFile(system: String, name: String, folder: String = system) = LocalGame(Systems.canon(system), name, "/games/$folder/$name", 1)

/** Each of the server's games as a file on this device, called as [nameHere] says, else as it is there. [wanted] leaves some out. */
fun onDevice(roms: List<RemoteRom>, nameHere: (RemoteRom) -> String? = { null }, wanted: (RemoteRom) -> Boolean = { true }): List<Pair<LocalGame, RemoteRom?>> =
    roms.filter(wanted).map { rom -> gameFile(rom.platform, (nameHere(rom) ?: rom.nameNoExtension) + ".rom") to rom }

/** Games may come and go between two looks, so they are asked for at each. */
fun gamesByName(choose: (List<LocalGame>, LocalSave) -> LocalGame? = { _, _ -> null }, now: () -> List<Pair<LocalGame, RemoteRom?>>): GamesHere = object : GamesHere {
    private fun games() = now().let { GamesByName(it.map { one -> one.first }, KnownTies(it), choose = choose) }
    override fun owner(save: LocalSave) = games().owner(save)
    override fun here(rom: RemoteRom) = games().here(rom)
    override fun opens(rom: RemoteRom, place: LocalSave) = games().opens(rom, place)
}

/** A runner on a device that has the server's games, each under its own name: what most tests are about is not which game a save is of. */
fun SyncRunner(
    ledger: BackupLedger, roms: List<RemoteRom>, server: SaveServer,
    settings: SuspicionSettings = SuspicionSettings(), mayWrite: (File) -> Boolean = { true }, running: () -> String? = { null },
    startedIn: (RemoteRom, LongRange) -> Boolean = { _, _ -> false }, began: () -> Long? = { null }, log: (String) -> Unit = {},
    wanted: (RemoteRom) -> Boolean = { true }, nameHere: (RemoteRom) -> String? = { null },
    emptyLayout: SaveLayout? = null, keyPrefix: String = "rom:", playsFrom: PlaysFrom? = null, choose: (List<LocalGame>, LocalSave) -> LocalGame? = { _, _ -> null },
    only: Long? = null, anothers: (File) -> Boolean = { false },
) = SyncRunner(ledger, roms, server, gamesByName(choose) { onDevice(roms, nameHere, wanted) }, settings, mayWrite = mayWrite, running = running,
    startedIn = startedIn, began = began, log = log, emptyLayout = emptyLayout, keyPrefix = keyPrefix, playsFrom = playsFrom, only = only, anothers = anothers)

fun hereOf(roms: List<RemoteRom>) = roms.map { it.nameNoExtension to Systems.canon(it.platform) }

/** The same for memory cards: each game's disc is here, but for those [wanted] leaves out. [onlyHere] are discs the server lacks, by their code. */
fun CardSyncRunner(
    ledger: BackupLedger, games: List<CardGame>, server: CardServer, quietMillis: Long = 60_000, clock: () -> Long = System::currentTimeMillis,
    log: (String) -> Unit = {}, wanted: (CardGame) -> Boolean = { true }, keySuffix: String = "", onlyHere: Map<String, RemoteRom> = emptyMap(),
    pausedNow: () -> Boolean = { false }, only: Long? = null, soonMillis: Long = quietMillis,
): CardSyncRunner {
    fun discs() = games.filter(wanted).map { it.saveTarget.drop(2) to (gameFile("ps2", it.rom.nameNoExtension + ".iso") to it.rom as RemoteRom?) } +
        onlyHere.map { (code, rom) -> code to (gameFile(rom.platform, rom.nameNoExtension + ".iso") to null) }
    return CardSyncRunner(ledger, games, server, GamesByCode(KnownTies(now = { discs().map { it.second } }), { save -> discs().firstOrNull { it.first.equals(save.stem, ignoreCase = true) }?.second?.first }),
        quietMillis = quietMillis, soonMillis = soonMillis, clock = clock, log = log, keySuffix = keySuffix, pausedNow = pausedNow, only = only)
}

/** The same for save states. */
fun StateSyncRunner(
    ledger: StateLedger, roms: List<RemoteRom>, server: StateServer, keepDir: File, mayWrite: () -> Boolean = { true }, wanted: (RemoteRom) -> Boolean = { true },
    quietMillis: Long = 60_000, clock: () -> Long = System::currentTimeMillis, log: (String) -> Unit = {}, read: (File) -> ByteArray = { it.readBytes() },
    pausedNow: () -> Boolean = { false }, only: Long? = null, cores: StateCores? = null,
) = StateSyncRunner(ledger, roms, server, keepDir, gamesByName { onDevice(roms, wanted = wanted) }, mayWrite, quietMillis, clock = clock, log = log, read = read, pausedNow = pausedNow, only = only, cores = cores)
