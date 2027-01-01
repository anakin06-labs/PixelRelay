package io.github.anakin06labs.pixelrelay.app

import io.github.anakin06labs.pixelrelay.core.GameState
import io.github.anakin06labs.pixelrelay.core.GameStatus
import io.github.anakin06labs.pixelrelay.core.RetroArchSaves
import io.github.anakin06labs.pixelrelay.core.RommClient
import io.github.anakin06labs.pixelrelay.core.SaveBundle
import io.github.anakin06labs.pixelrelay.core.ServerVersion
import io.github.anakin06labs.pixelrelay.core.StateStatus
import io.github.anakin06labs.pixelrelay.core.saveNameOf

/*
 * A game's history (PR-SCREEN-5): every save and every save state it has in one emulator, on this device and on the
 * server, as one list, the newest first. A game's page is one emulator's: what another
 * emulator has of the same game is on that emulator's page, and here it is one line that leads there.
 */

/** A game's history in one emulator: its rows, and the other emulators on this device that have saved the same game. */
class GameHistory(val rows: List<HistoryRow>, val also: List<String>)

/** The emulators whose line of saves on the server this is: RetroArch's own lines, or the line of an emulator's saves. None for another app's. */
private fun lineOwners(engine: Engine, slot: String?): Set<String> =
    SaveSources.all.filter { engine.slotOf(it) == slot }.map { it.emulator }.toSet() + if (ofRetroArch(slot)) setOf(Engine.RETROARCH) else emptySet()

/** The emulators whose save states are filed on the server under this name. One filed under none is RetroArch's. */
private fun filedOwners(filedAs: String?): Set<String> =
    if (filedAs == null || filedAs == "retroarch") setOf(Engine.RETROARCH) else StateLines.all.filter { it.filedAs == filedAs }.map { it.emulator }.toSet()

/** One save or save state in a game's history. */
class HistoryRow(
    val id: String,
    /** True for a save state, false for a save. */
    val state: Boolean,
    /** The file's own name, as its emulator wrote it. */
    val name: String,
    /** What made it: the emulator, or RetroArch's folder for one of its own. */
    val by: String,
    val at: Long,
    /** The device it was sent from, or null when nothing says. */
    val device: String?,
    val sizeBytes: Long,
    /** The save in use on this device. */
    val current: Boolean = false,
    /** The save here that this one can be put back as. Null when this device has no save of that kind. */
    val status: GameStatus? = null,
    /** The version's hash in this device's own history, when a copy is kept here. */
    val localHash: String? = null,
    val server: ServerVersion? = null,
)

/** Whether a save of a game's history can be put back now: not the one in use, not while a choice waits, and never a save state. */
internal fun restorable(row: HistoryRow, reached: Boolean): Boolean {
    val status = row.status
    return !row.current && status != null && !status.needsUser && when {
        // A card is put together again on the server, and only once what is on it now is safely there.
        Engine.onCard(status.platform) -> status.state in SYNCED && reached
        else -> row.localHash != null || row.server != null
    }
}

/** Puts a save of a game's history back as the one in use; the save it replaces is kept first (PR-SAFE-5). Null when done, else why not. */
internal fun Engine.restore(row: HistoryRow): NotRestored? {
    val status = row.status ?: return NotRestored.other("This save cannot be restored")
    // A game still open would write its own save back over the restored one.
    if (restoreBlocked(status) != null) return NotRestored.OPEN
    // A copy on this device is used when there is one: it needs no server.
    return if (row.localHash != null && (!Engine.onCard(status.platform) || row.server == null)) restoreKeptVersion(status, row.localHash) else restoreServerVersion(status, row.server ?: return NotRestored.other("This save cannot be restored"))
}

/** How a restore ended: done, not begun because the game is still open, or failed for one reason. */
sealed interface RestoreEnd {
    object Done : RestoreEnd
    object GameOpen : RestoreEnd
    data class Failed(val why: NotRestored) : RestoreEnd
}

/** Restores a save of a game's history, and says how it ended (PR-SAFE-5). A game that is still open is not a failure: nothing was tried. */
internal fun Engine.restoreEnd(row: HistoryRow): RestoreEnd {
    val status = row.status
    if (status != null && restoreBlocked(status) != null) return RestoreEnd.GameOpen
    val why = restore(row) ?: return RestoreEnd.Done
    return if (why.kind == NotRestored.Kind.OPEN) RestoreEnd.GameOpen else RestoreEnd.Failed(why)
}

/** A time as the server writes it, in milliseconds. Zero when it cannot be read. */
internal fun serverTime(text: String): Long = runCatching { java.time.Instant.parse(text).toEpochMilli() }
    .recoverCatching { java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }
    .recoverCatching { java.time.LocalDateTime.parse(text.take(26)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
    .getOrDefault(0)

/** RetroArch's saves are on a line for each folder; before that, versions of this app filed them all on the server's usual one. */
internal fun ofRetroArch(slot: String?): Boolean = slot != null && (slot.startsWith(RetroArchSaves.SLOT) || slot == RommClient.SLOT)

/** What made a save, by the line it is on. */
private fun madeBy(version: ServerVersion): String {
    val slot = version.slot
    return when {
        slot == null -> version.emulator.orEmpty()
        slot.startsWith(RetroArchSaves.SLOT) -> slot.removePrefix(RetroArchSaves.SLOT).ifEmpty { "RetroArch" }
        // The line every save was once on: which emulator, and not the name of the line.
        slot == RommClient.SLOT && version.emulator.equals("retroarch", ignoreCase = true) -> "RetroArch"
        slot.startsWith("pixelrelay-") -> SaveSources.all.firstOrNull { "pixelrelay-" + it.line == slot }?.name ?: slot.removePrefix("pixelrelay-")
        else -> slot
    }
}

/** The name of a save this app packed, read from what is in the package; null when it is not one. */
internal fun packedName(data: ByteArray): String? = runCatching { saveNameOf(SaveBundle.unpack(data).keys) }.getOrNull()

/**
 * The same of a package on this device: only the headers in it are read, never the saves, however large they are. What a header holds
 * is said by [SaveBundle].
 */
internal fun packedName(file: java.io.File): String? = runCatching {
    java.io.RandomAccessFile(file, "r").use { from ->
        val names = mutableListOf<String>(); val header = ByteArray(512); var at = 0L
        while (at + header.size <= from.length()) {
            from.seek(at); from.readFully(header)
            if (header.all { it.toInt() == 0 }) break
            fun text(start: Int, length: Int) = String(header, start, length, Charsets.UTF_8).substringBefore('\u0000')
            val size = text(124, 12).trim().toLong(8)
            require(size >= 0 && at + header.size + size <= from.length()) { "the package is cut short" }
            if (header[156].toInt().let { it == '0'.code || it == 0 }) names += (text(345, 155).let { if (it.isEmpty()) "" else "$it/" } + text(0, 100)).replace('\\', '/')
            at += header.size + (size + header.size - 1) / header.size * header.size
        }
        saveNameOf(names)
    }
}.getOrNull()

/**
 * The name of a save's file, as its emulator wrote it, for wherever a save is shown (PR-SCREEN-3.8). One that travels as a package of
 * this app's is named by what is in the package, and always as the file is called on this device. Empty where it is not known, and for a save on a memory card,
 * which has no file of its own. May read the package: not for the screen's thread.
 */
internal fun Engine.saveFileOf(status: GameStatus): String = when {
    Engine.onCard(status.platform) -> ""
    status.source == null -> status.path?.substringAfterLast('/').orEmpty()
    else -> runCatching {
        fileOf(status)?.takeIf { it.isFile }?.let { file ->
            val stamp = file.lastModified() to file.length()
            val name = packages[file.path]?.takeIf { it.first == stamp }?.second ?: packedName(file).orEmpty().also { packages[file.path] = stamp to it }
            // Where the game's file is called otherwise here than where the save was first sent from, the package has that other name in it.
            val here = file.name.substringBeforeLast('.'); val sent = sentAs(file.parentFile!!)[here]
            if (sent != null && name.startsWith(sent)) here + name.drop(sent.length) else name
        }
    }.getOrNull().orEmpty()
}
/** What a game is called inside its package, by what it is called here, for those where the two differ: as the app notes it beside its packages. */
private fun sentAs(folder: java.io.File): Map<String, String> = runCatching { java.io.File(folder, ".sent-as").readLines().filter { '\t' in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') } }.getOrDefault(emptyMap())

/** What each package was read to hold, with its time and size then: it is read again only once it has changed. */
private val packages = java.util.concurrent.ConcurrentHashMap<String, Pair<Pair<Long, Long>, String>>()

/** What a save that moves is known by where only its emulator and its game's number are said. */
internal fun movedKey(emulator: String, romId: Long): String = "$emulator/$romId"

/** The names of the saves' files here, by [movedKey]. A game with several of different names in one emulator has none: which is meant is not known. */
internal fun Engine.saveFiles(): Map<String, String> = snapshot.value.statuses.filter { it.path != null }
    .flatMap { status -> val rom = romIdOf(status) ?: return@flatMap emptyList(); val owner = ownedBy(status); setOf(owner, Emulators.familyOf(owner)).map { movedKey(it, rom) to saveFileOf(status) } }
    .groupBy({ it.first }, { it.second }).mapNotNull { (key, names) -> names.distinct().singleOrNull()?.takeIf { it.isNotEmpty() }?.let { key to it } }.toMap()

/** The save in use here: one waiting on a decision or waiting to be sent, else the last one synced. */
private fun inUseOf(record: io.github.anakin06labs.pixelrelay.core.SaveRecord?, status: GameStatus): String? = record?.held?.hash ?: record?.conflict?.localHash ?: record?.pending
    // A save that is only kept here, or waits to be sent: the newest version seen is the one in use, not the last one the server had.
    ?: record?.versions?.lastOrNull()?.hash.takeIf { status.state == GameState.NO_GAME || status.state == GameState.WAITING_FOR_SERVER || status.state == GameState.PAUSED }
    ?: record?.uploadedHash

/**
 * When the save in use here was made, as its row "In use" says it: the time that stands beside "Synced" (PR-SCREEN-3.8). An earlier save
 * that was put back keeps its own time, whatever was seen after it. Null when it is not known.
 */
internal fun Engine.usedAt(status: GameStatus): Long? = runCatching {
    val record = ledger.look(status.key); val hash = inUseOf(record, status)
    val kept = record?.versions?.toList()?.firstOrNull { it.hash == hash }?.seenAtMillis
    val content = record?.syncedMd5?.takeIf { hash != null && hash == record.uploadedHash }?.let { store.text("made:$it")?.toLongOrNull() }
    listOfNotNull(kept, content).filter { it > 0 }.minOrNull()
}.getOrNull()

/**
 * One save's versions, here and on the server. A row is one piece of content, however many times it has been sent:
 * restoring an old version sends it again, and that must not make it look new. So a row is dated by when its content
 * was first seen anywhere, and named for the device that first sent it. Copies are known to be the same by their
 * contents, never by their times.
 */
private fun rowsOf(engine: Engine, status: GameStatus, server: List<ServerVersion>): List<HistoryRow> {
    val record = engine.ledger.look(status.key)
    val onCard = Engine.onCard(status.platform)
    val packed = status.source != null && !onCard
    val owner = Emulators.nameOf(engine.library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status)))
    val inUse = inUseOf(record, status)
    // Copied first: a sync pass may be changing the list at this moment.
    val kept = runCatching { record?.versions.orEmpty().toList() }.getOrDefault(emptyList())
    // A memory card's save has another form on the server: which of its versions one is was noted when the two agreed. One that was
    // kept without its card, by an earlier version of the app, cannot be put back and is not offered.
    val locals = if (onCard) kept.filter { engine.ledger.hasCard(status.key, it.hash) }.map { it to (it.serverMd5 ?: record?.syncedMd5?.takeIf { _ -> it.hash == record.uploadedHash }) } else kept.map { version ->
        val data = runCatching { engine.ledger.readVersion(status.key, version.hash) }.getOrNull()
        val md5 = data?.let(RommClient::md5)
        // What is inside a package is noted under its contents, so a copy only the server has is known by it as well.
        if (packed && md5 != null && engine.store.text("called:$md5") == null) packedName(data)?.let { engine.store.setText("called:$md5", it) }
        version to md5
    }
    val fileHere = status.path?.substringAfterLast('/')
    fun nameOf(md5: String?, sent: String?): String = when {
        packed -> md5?.let { engine.store.text("called:$it") }?.ifEmpty { null } ?: sent ?: status.title
        // A card sent under no game's name, by an earlier version of the app: it is this game's.
        else -> sent?.takeUnless { it.isEmpty() || onCard && it == "card.ps2" } ?: (if (onCard) status.title else fileHere) ?: status.title
    }
    val folder = if (status.source == null && !onCard) status.path?.substringBeforeLast('/', "")?.substringAfterLast('/')?.ifEmpty { null } else null
    val used = mutableSetOf<String>()
    val rows = mutableListOf<HistoryRow>()
    val mine = engine.thisDeviceName()
    // Where a version was made is fixed when it is made. It is noted the first time the version is seen, because the
    // server's oldest record of it can be dropped later, and a restore sends it again from here. Only the server's record
    // of who sent a version settles it; this device's own list cannot tell a save it made from one it fetched. One that never was on the
    // server was made here. Of any other nothing is known, and no device is named (PR-SCREEN-3.8).
    fun madeHere(content: String, server: Boolean?, hash: String?): Boolean? {
        engine.store.text("from:${status.key}:$content")?.let { return it == "1" }
        if (server != null) engine.store.setText("from:${status.key}:$content", if (server) "1" else "0")
        return server ?: true.takeIf { hash != null && hash != record?.uploadedHash && hash !in record?.uploadedHashes.orEmpty() && hash !in record?.agreedBefore.orEmpty() }
    }
    // Another device's name is noted the same way: the copy left on the server may be one that a third device, or this one, sent again.
    fun sentFrom(content: String, first: ServerVersion?, hash: String?): String? {
        if (madeHere(content, first?.own, hash) == true) return THIS_DEVICE
        val noted = "by:${status.key}:$content"
        engine.store.text(noted)?.let { return it }
        return first?.takeIf { !it.own }?.device?.also { engine.store.setText(noted, it) } ?: first?.let { "Another device" }
    }
    val synced = status.state in SYNCED
    val newestOnServer = server.maxByOrNull { it.storedAt }
    // The server's copies, gathered by content. One with no hash stands alone.
    for ((content, copies) in server.groupBy { it.md5 ?: ("id:" + it.saveId) }) {
        val first = copies.minBy { it.storedAt }
        val latest = copies.maxBy { it.storedAt }
        val local = locals.firstOrNull { it.second != null && it.second == content && it.first.hash !in used }?.first
        if (local != null) used += local.hash
        val current = when {
            // On a card, the save in use is the server's newest when this game is in sync.
            onCard -> synced && newestOnServer != null && copies.any { it.saveId == newestOnServer.saveId }
            local != null -> local.hash == inUse
            else -> synced && content == record?.syncedMd5
        }
        // The server drops its oldest copy as new ones arrive, and a restore adds a copy. So the first time this
        // content was seen is remembered here; otherwise a restored version's date would creep forward.
        val remembered = engine.store.text("made:$content")?.toLongOrNull() ?: 0
        val made = listOf(serverTime(first.storedAt), local?.seenAtMillis ?: 0, remembered).filter { it > 0 }.minOrNull() ?: 0
        if (made > 0 && made != remembered) engine.store.setText("made:$content", made.toString())
        rows += HistoryRow(
            "s$content${status.key}", false, nameOf(content, latest.fileName), if (onCard) owner else madeBy(latest), made,
            sentFrom(content, first, local?.hash), latest.sizeBytes, current, status, local?.hash, latest,
        )
    }
    for ((local, md5) in locals) if (local.hash !in used) rows += HistoryRow(
        "l${local.hash}${status.key}", false, nameOf(md5, null), folder ?: owner, local.seenAtMillis,
        if (md5 == null) THIS_DEVICE else sentFrom(md5, null, local.hash), local.sizeBytes, local.hash == inUse, status, local.hash,
    )
    return rows
}

const val THIS_DEVICE = "This device"

/** A state written here since the server had it: what is here was made here. */
private val NOT_THERE_YET = setOf(io.github.anakin06labs.pixelrelay.core.StateOutcome.LOCAL_ONLY, io.github.anakin06labs.pixelrelay.core.StateOutcome.WAITING, io.github.anakin06labs.pixelrelay.core.StateOutcome.FAILED)

/**
 * Everything there is of one game in one [emulator] (PR-SCREEN-5), out of all the game's [saves] and [states]. [server] is null when
 * the server could not be asked, and then only what is here is listed. What another emulator has of the game is left out, and that
 * emulator is named when it is on this device. What is on a line of no emulator here, another app's say, is neither listed nor named.
 */
internal fun historyFor(engine: Engine, emulator: String, saves: List<GameStatus>, states: List<StateStatus>, server: Engine.ServerHistory?): GameHistory {
    val left = server?.saves.orEmpty().filter { it.slot != io.github.anakin06labs.pixelrelay.core.Beside.SLOT }.toMutableList()
    val rows = mutableListOf<HistoryRow>()
    val shown = mutableSetOf<String>()
    val also = mutableSetOf<String>()
    val installed by lazy { engine.installedHere().map { it.emulator.id }.toSet() }
    for (status in saves) {
        val source = SaveSources.of(status.source)
        val theirs = if (Engine.onCard(status.platform)) server?.cards?.get(status.key).orEmpty().also { card -> val ids = card.map { it.saveId }.toSet(); left.removeAll { it.saveId in ids } }
        else engine.romIdOf(status).let { rom -> left.filter { it.romId == rom && if (source != null) it.slot == engine.slotOf(source) else ofRetroArch(it.slot) } }.also { left.removeAll(it) }
        // Another emulator's save of the same game: on that emulator's page, with the server's copies of it.
        val owner = engine.library.saveOwner(Entry(status.platform.orEmpty(), status.title, null, status))
        if (owner != emulator) { also += owner; continue }
        // Two versions of one emulator share one line of saves: a save both have is one save.
        for (row in rowsOf(engine, status, theirs)) if (shown.add(row.localHash?.let { "${status.source?.let { source?.line } ?: status.key}:$it" } ?: row.id)) rows += row
    }
    // Lines no save here is on. This emulator's are listed; another emulator's is that emulator's to list; another app's is nobody's here.
    for ((_, copies) in left.groupBy { it.slot.orEmpty() + ":" + (it.md5 ?: it.saveId) }) {
        val first = copies.minBy { it.storedAt }
        // A version on a memory card's line is a card emulator's, and is listed with that emulator's card: it is never RetroArch's (PR-SCREEN-5).
        if (first.channelId != null) continue
        val owners = lineOwners(engine, first.slot)
        if (emulator !in owners) { also += owners.filter { it in installed }; continue }
        rows += HistoryRow(
            "o${first.saveId}", false, first.md5?.let { engine.store.text("called:$it") }?.ifEmpty { null } ?: first.fileName, madeBy(first), serverTime(first.storedAt),
            if (first.own) THIS_DEVICE else first.device, first.sizeBytes, server = first,
        )
    }
    val filed = StateLines.all.associateBy { it.filedAs }
    // The slots this device has a file for: the server's copy of one is the same state.
    fun slotOf(emulator: String?, name: String): String? = emulator?.let { filed[it] }?.let { it.kind.parse(name)?.second } ?: if (emulator == "retroarch") io.github.anakin06labs.pixelrelay.core.StateScanner.parse(name)?.second else null
    fun filedAs(state: StateStatus): String = (if (state.source == null) null else StateLines.of(stateOwner(state))?.filedAs) ?: "retroarch"
    // The server's copy of a state says who sent it. One that is only here was made here.
    val copies = server?.states.orEmpty().associateBy { Triple<Long?, String?, String?>(it.romId, it.emulator, slotOf(it.emulator, io.github.anakin06labs.pixelrelay.core.ownName(it.fileName))) }
    fun sender(state: StateStatus): String? = if (!state.onServer || state.outcome in NOT_THERE_YET) THIS_DEVICE else copies[Triple(state.romId, filedAs(state), state.slot)]?.fromDeviceId?.let { server?.devices?.get(it) }
    val here: Set<Triple<Long?, String?, String?>> = states.filter { it.path != null }.map { Triple(it.romId, filedAs(it), it.slot) }.toSet()
    for (state in states) {
        val path = state.path ?: continue
        if (stateOwner(state) != emulator) { also += stateOwner(state); continue }
        val owner = Emulators.nameOf(stateOwner(state))
        rows += HistoryRow(
            "state:${state.source}:$path", true, path.substringAfterLast('/'),
            if (state.source == null) path.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { owner } else owner, state.atMillis, sender(state), state.sizeBytes,
        )
    }
    for (state in server?.states.orEmpty()) {
        val name = io.github.anakin06labs.pixelrelay.core.ownName(state.fileName)
        if (Triple(state.romId, state.emulator, slotOf(state.emulator, name)) in here) continue
        // A state filed under RetroArch's name for a system kept on memory cards is not RetroArch's: it has no such save (PR-SCREEN-5).
        val owners = filedOwners(state.emulator).let { all -> if (Engine.RETROARCH in all && Engine.onCard(engine.library.flow.value.games.firstOrNull { it.rom?.id == state.romId }?.system)) all - Engine.RETROARCH else all }
        if (emulator !in owners) { also += owners.filter { it in installed }; continue }
        rows += HistoryRow("state:${state.id}", true, name, state.emulator?.let { filed[it] }?.name ?: state.folder?.substringAfter('/') ?: state.emulator?.let(Emulators::nameOf).orEmpty(), state.updatedAtMillis, state.fromDeviceId?.let { server?.devices?.get(it) }, state.sizeBytes)
    }
    // The newest first: the save in use is told by its row, wherever it stands.
    return GameHistory(rows.sortedByDescending { it.at }, (also.filterNot(engine::gone).toSet() - emulator - "" - Library.OTHER).sortedBy { Emulators.nameOf(it).lowercase() })
}
