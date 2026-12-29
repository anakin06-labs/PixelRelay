package io.github.anakin06labs.pixelrelay.app

/** For tests that go by what is shown: the kind that has these words, as the app itself gives it. */
internal fun tileOf(id: String, name: String, mark: Engine.Mark?, words: String, dimmed: Boolean) =
    Engine.Tile(id, name, mark, Engine.TileSay.entries.firstOrNull { it.words == words } ?: Engine.TileSay.DECISION, dimmed, words = words)

internal fun sayOf(line: String): Engine.Light.Say = when {
    line == "Synced" -> Engine.Light.Say.SYNCED
    line == "No saves" -> Engine.Light.Say.NO_SAVE
    line == Engine.Light.FOUND -> Engine.Light.Say.FOUND
    line.startsWith("Checking") -> Engine.Light.Say.CHECKING
    line == "Uploading" || line == "Downloading" -> Engine.Light.Say.MOVING
    line.startsWith("Newer save") -> Engine.Light.Say.NEWER
    line == "Sync failed" -> Engine.Light.Say.FAILED
    line == "Save conflict" || line == "Unexpected save change" -> Engine.Light.Say.DECISION
    line == Engine.AWAY -> Engine.Light.Say.AWAY
    line == Engine.Light.OFF -> Engine.Light.Say.OFF
    line == "Sync is paused" -> Engine.Light.Say.PAUSED
    else -> Engine.Light.Say.OTHER
}

/** The server does not answer, or it does. */
internal fun awayIf(away: Boolean) = if (away) LookEnd.NO_ANSWER else LookEnd.FINE
