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
 * A game's history (R79): every save and every save state it has, on this device and on the server, as one
 * list: the save in use, then the newest first.
 */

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

/** A time as the server writes it, in milliseconds. Zero when it cannot be read. */
internal fun serverTime(text: String): Long = runCatching { java.time.Instant.parse(text).toEpochMilli() }
    .recoverCatching { java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }
    .recoverCatching { java.time.LocalDateTime.parse(text.take(26)).toInstant(java.time.ZoneOffset.UTC).toEpochMilli() }
    .getOrDefault(0)

/** RetroArch's saves are on a line for each folder; before that, versions of this app filed them all on the server's usual one. */
private fun ofRetroArch(slot: String?): Boolean = slot != null && (slot.startsWith(RetroArchSaves.SLOT) || slot == RommClient.SLOT)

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
    // The save in use here: one waiting on a decision or waiting to be sent, else the last one synced.
    val inUse = record?.held?.hash ?: record?.conflict?.localHash ?: record?.pending ?: record?.uploadedHash
        // A save that is only kept here, never sent: the newest version seen is the one in use.
        ?: record?.versions?.lastOrNull()?.hash.takeIf { status.state == GameState.NO_GAME }
    // Copied first: a sync pass may be changing the list at this moment.
    val kept = runCatching { record?.versions.orEmpty().toList() }.getOrDefault(emptyList())
    // A memory-card game's history on this device is not in a form that can be compared or put back; the server's is.
    val locals = if (onCard) emptyList() else kept.map { version ->
        val data = runCatching { engine.ledger.readVersion(status.key, version.hash) }.getOrNull()
        val md5 = data?.let(RommClient::md5)
        // What is inside a package is noted under its contents, so a copy only the server has is known by it as well.
        if (packed && md5 != null && engine.store.text("called:$md5") == null) packedName(data)?.let { engine.store.setText("called:$md5", it) }
        version to md5
    }
    val fileHere = status.path?.substringAfterLast('/')
    fun nameOf(md5: String?, sent: String?): String = when {
        packed -> md5?.let { engine.store.text("called:$it") }?.ifEmpty { null } ?: sent ?: status.title
        else -> sent?.ifEmpty { null } ?: fileHere ?: status.title
    }
    val folder = if (status.source == null && !onCard) status.path?.substringBeforeLast('/', "")?.substringAfterLast('/')?.ifEmpty { null } else null
    val used = mutableSetOf<String>()
    val rows = mutableListOf<HistoryRow>()
    val mine = engine.thisDeviceName()
    // Where a version was made is fixed when it is made. It is noted the first time the version is seen, because the
    // server's oldest record of it can be dropped later, and a restore sends it again from here. Only the server's record
    // of who sent a version settles it; this device's own list cannot tell a save it made from one it fetched.
    fun madeHere(content: String, server: Boolean?): Boolean {
        engine.store.text("from:${status.key}:$content")?.let { return it == "1" }
        if (server != null) engine.store.setText("from:${status.key}:$content", if (server) "1" else "0")
        return server ?: true
    }
    // Another device's name is noted the same way: the copy left on the server may be one that a third device, or this one, sent again.
    fun sentFrom(content: String, first: ServerVersion?): String? {
        if (madeHere(content, first?.own)) return THIS_DEVICE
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
            sentFrom(content, first), latest.sizeBytes, current, status, local?.hash, latest,
        )
    }
    for ((local, md5) in locals) if (local.hash !in used) rows += HistoryRow(
        "l${local.hash}${status.key}", false, nameOf(md5, null), folder ?: owner, local.seenAtMillis,
        if (md5 == null) THIS_DEVICE else sentFrom(md5, null), local.sizeBytes, local.hash == inUse, status, local.hash,
    )
    return rows
}

const val THIS_DEVICE = "This device"

/** Everything there is of one game (R79). [server] is null when the server could not be asked, and then only what is here is listed. */
internal fun historyOf(engine: Engine, saves: List<GameStatus>, states: List<StateStatus>, server: Engine.ServerHistory?): List<HistoryRow> {
    val left = server?.saves.orEmpty().filter { it.slot != io.github.anakin06labs.pixelrelay.core.Beside.SLOT }.toMutableList()
    val rows = mutableListOf<HistoryRow>()
    val shown = mutableSetOf<String>()
    for (status in saves) {
        val source = SaveSources.of(status.source)
        val theirs = if (Engine.onCard(status.platform)) server?.cards?.get(status.key).orEmpty().also { card -> val ids = card.map { it.saveId }.toSet(); left.removeAll { it.saveId in ids } }
        else engine.romIdOf(status).let { rom -> left.filter { it.romId == rom && if (source != null) it.slot == engine.slotOf(source) else ofRetroArch(it.slot) } }.also { left.removeAll(it) }
        // Two versions of one emulator share one line of saves: a save both have is one save.
        for (row in rowsOf(engine, status, theirs)) if (shown.add(row.localHash?.let { "${status.source?.let { source?.line } ?: status.key}:$it" } ?: row.id)) rows += row
    }
    // Lines no save here is on: another emulator's, or another app's.
    for ((_, copies) in left.groupBy { it.slot.orEmpty() + ":" + (it.md5 ?: it.saveId) }) {
        val first = copies.minBy { it.storedAt }
        rows += HistoryRow(
            "o${first.saveId}", false, first.md5?.let { engine.store.text("called:$it") }?.ifEmpty { null } ?: first.fileName, madeBy(first), serverTime(first.storedAt),
            if (first.own) THIS_DEVICE else first.device, first.sizeBytes, server = first,
        )
    }
    val filed = StateLines.all.associateBy { it.filedAs }
    // The slots this device has a file for: the server's copy of one is the same state.
    fun slotOf(emulator: String?, name: String): String? = emulator?.let { filed[it] }?.let { it.kind.parse(name)?.second } ?: if (emulator == "retroarch") io.github.anakin06labs.pixelrelay.core.StateScanner.parse(name)?.second else null
    fun filedAs(state: StateStatus): String = (if (state.source == null) null else StateLines.of(stateOwner(state))?.filedAs) ?: "retroarch"
    val here: Set<Triple<Long?, String?, String?>> = states.filter { it.path != null }.map { Triple(it.romId, filedAs(it), it.slot) }.toSet()
    for (state in states) {
        val path = state.path ?: continue
        val owner = Emulators.nameOf(stateOwner(state))
        rows += HistoryRow(
            "state:${state.source}:$path", true, path.substringAfterLast('/'),
            if (state.source == null) path.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { owner } else owner, state.atMillis, null, state.sizeBytes,
        )
    }
    for (state in server?.states.orEmpty()) {
        val name = io.github.anakin06labs.pixelrelay.core.ownName(state.fileName)
        if (Triple(state.romId, state.emulator, slotOf(state.emulator, name)) in here) continue
        rows += HistoryRow("state:${state.id}", true, name, state.emulator?.let { filed[it] }?.name ?: state.folder ?: state.emulator?.let(Emulators::nameOf).orEmpty(), state.updatedAtMillis, null, state.sizeBytes)
    }
    // The save in use first: one put back is older than what it replaced, and would be found far down.
    return rows.sortedWith(compareBy({ !it.current }, { -it.at }))
}
