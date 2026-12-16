package io.github.anakin06labs.pixelrelay.core

/**
 * Everything the app knows about one emulator's saves folder when it decides what to say about it.
 * All of it is plain fact; nothing here looks at a device, and nothing here is about whether the
 * emulator has been "set up": that is the emulator's own business and is never asked.
 *
 * An emulator is looked after from the moment the user points at its saves folder, in this app's own
 * browser: one place to point, for every emulator, locked or not. The browser opens ordinary storage
 * always, and app storage once the device is unlocked.
 */
data class RowFacts(
    /** The app knows how this emulator keeps its saves and has been checked with a real one. */
    val supported: Boolean,
    /**
     * Its saves are in app storage, which Android locks: by the folder the user pointed at when there is
     * one, else by where the emulator keeps them when left as it comes.
     */
    val appStorage: Boolean,
    /** The device has been unlocked. */
    val unlocked: Boolean,
    /** The user pointed at its saves folder. */
    val added: Boolean,
    /** That folder can be reached right now. */
    val located: Boolean,
    /** It syncs only through the server. False for one whose saves are also kept on the device alone. */
    val needsServer: Boolean,
    val serverPaired: Boolean,
)

/** How an emulator stands, for the home screen and its own page. */
enum class SaveLink { READY, FIRST_RUN, UNLOCK, NEEDS_SERVER, NOT_YET }

/** The parts of the Saves page, in the order they are shown. */
enum class RowGroup {
    /** Emulators that keep saves in a folder of the user's. Always open. */
    FOLDERS,
    /** Emulators that keep saves in app storage, once the device is unlocked. */
    APP_STORAGE,
    /** The same emulators while the device is locked: named behind the one Unlock, not usable. */
    GATE,
    /** Recognised, not looked after yet: named in one quiet line. */
    QUIET,
}

/** What a row shows. Three things only can be true of a folder: not given, given, or given and in the way. */
enum class RowKind(
    /** The one button on the row, or null when there is nothing to press. */
    val button: String?,
    /** True when the user gave a folder and something is now in the way. */
    val needsUser: Boolean = false,
) {
    /** Not given: the user may point at it. Nothing is asked. */
    PICK("Add"),
    /** Given and working. */
    READY("Change"),
    /** Given, and the folder cannot be reached any more. */
    NEEDS_PICK("Choose", true),
    /** Given, and the device is locked again. */
    NEEDS_UNLOCK("Unlock", true),
    /** Given, and there is no server to sync through. */
    NEEDS_SERVER("Connect", true),
    /** Behind the gate. */
    LOCKED(null),
    /** Recognised, not looked after yet. */
    SOON(null),
}

object SaveRows {
    /** How the emulator stands. */
    fun link(f: RowFacts): SaveLink = when {
        !f.supported -> SaveLink.NOT_YET
        f.appStorage && !f.unlocked -> SaveLink.UNLOCK
        !f.located -> SaveLink.FIRST_RUN
        f.needsServer && !f.serverPaired -> SaveLink.NEEDS_SERVER
        else -> SaveLink.READY
    }

    /** What an added emulator still wants from the user: the button that settles it, or null. */
    fun want(link: SaveLink): String? = when (link) {
        SaveLink.READY, SaveLink.NOT_YET -> null
        SaveLink.UNLOCK -> "Unlock"
        SaveLink.NEEDS_SERVER -> "Connect"
        SaveLink.FIRST_RUN -> "Choose"
    }

    /** The part of the Saves page an emulator's row is in. */
    fun group(f: RowFacts): RowGroup = when {
        !f.supported -> RowGroup.QUIET
        !f.appStorage -> RowGroup.FOLDERS
        !f.unlocked && !f.added -> RowGroup.GATE
        else -> RowGroup.APP_STORAGE
    }

    /** What the row shows. */
    fun row(f: RowFacts): RowKind {
        if (!f.supported) return RowKind.SOON
        if (!f.added) return if (f.appStorage && !f.unlocked) RowKind.LOCKED else RowKind.PICK
        return when (link(f)) {
            SaveLink.READY -> RowKind.READY
            SaveLink.UNLOCK -> RowKind.NEEDS_UNLOCK
            SaveLink.NEEDS_SERVER -> RowKind.NEEDS_SERVER
            SaveLink.FIRST_RUN -> RowKind.NEEDS_PICK
            SaveLink.NOT_YET -> RowKind.SOON
        }
    }
}
