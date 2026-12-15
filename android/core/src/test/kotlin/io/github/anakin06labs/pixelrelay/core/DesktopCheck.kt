package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * A developer tool: runs the app's backup logic on a PC against a real RomM
 * server and a folder of saves, so it can be checked before a handheld is
 * involved. Run with `gradlew :core:desktopCheck -PcheckArgs="..."`.
 *
 * Arguments: `<server url> <work dir> pair` to start pairing and wait for approval, or
 * `<server url> <work dir> sync <saves dir> [keepMine|takeTheirs|delete <key>]` to act as a second device
 * with a RetroArch saves folder, kept by folder as the app keeps it, or
 * `<server url> <work dir> card <card file> <ledger name> <emulator id> [sendMine <key>]` to act as a second
 * device with one PS2 emulator's memory card.
 *
 * The token is kept in `<work dir>/token.txt`. Keep the work dir out of version control.
 */
fun main(args: Array<String>) {
    require(args.size >= 3) { "usage: <server url> <work dir> pair | sync <saves dir> | card <card file> <ledger> <emulator id>" }
    val server = args[0]
    val work = File(args[1]).apply { mkdirs() }
    val tokenFile = File(work, "token.txt")
    val deviceFile = File(work, "device.txt")

    if (args[2] == "pair") {
        val start = RommClient(server).startPairing("pixelrelay-desktop-check", "PixelRelay desktop check", "0.1.0")
        println("Approve this device in RomM. Code: ${start.userCode}")
        println("Open: ${start.approvalUrl}")
        val deadline = System.currentTimeMillis() + start.expiresInSeconds * 1000
        var wait = start.pollEverySeconds
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(wait * 1000)
            when (val status = RommClient(server).pollPairing(start.deviceCode)) {
                PairingStatus.Pending -> Unit
                PairingStatus.SlowDown -> wait += 5
                PairingStatus.Denied -> return println("Refused in RomM.")
                PairingStatus.Expired -> return println("The code ran out.")
                is PairingStatus.Approved -> {
                    tokenFile.writeText(status.token)
                    deviceFile.writeText(status.deviceId)
                    return println("Paired. Token saved (not shown).")
                }
            }
        }
        return println("Gave up waiting.")
    }

    require(args.size >= 4) { "a saves folder is needed" }
    val saves = File(args[3])
    val client = RommClient(server, tokenFile.readText().trim())
    val platforms = client.platforms()
    println("Platforms: " + platforms.joinToString { "${it.folder} (${it.romCount})" })
    val roms = platforms.flatMap(client::roms)
    println("ROMs on the server: ${roms.size}")
    val matcher = Matcher(roms)
    val scan = SaveScanner.scan(saves)
    println("Layout: ${scan.layout}; saves: ${scan.saves.size}; skipped entries: ${scan.skipped.size}")

    val device = deviceFile.takeIf { it.isFile }?.readText()?.trim()

    if (args[2] == "card") {
        // Acts as a second device with a PS2 memory card file on this PC. Writes go to the file given.
        val cardFile = saves
        val games = platforms.filter { it.folder == "ps2" }.flatMap(client::cardGames)
        println("Card games on the server: " + games.joinToString { "${it.rom.nameNoExtension} (${it.saveTarget})" })
        val store = object : CardFile {
            override val path = cardFile.path
            override fun stat() = cardFile.takeIf { it.isFile }?.let { it.length() to it.lastModified() }
            override fun read() = cardFile.readBytes()
            override fun write(data: ByteArray) = SyncRunner.writeSafely(cardFile, data)
            override fun keepUndo(data: ByteArray) = File(cardFile.path + ".undo").writeBytes(data)
            override fun emulatorRunning() = false
        }
        // Each emulator's cards are a line of their own: the emulator's id names it, here and on the server.
        val emulator = requireNotNull(args.getOrNull(5)) { "which emulator's card this is: its id, such as armsx2" }
        val line = client.forCards(emulator)
        val cardServer = object : CardServer {
            override fun current(game: CardGame) = line.channelSave(game)
            override fun push(game: CardGame, card: ByteArray, expected: ChannelSave?) = line.pushCard(game, card, expected, device)
            override fun unit(save: ChannelSave) = line.downloadSave(save.saveId, null)
            override fun merge(save: ChannelSave, card: ByteArray) = line.mergeIntoCard(save, card, device)
        }
        val runner = CardSyncRunner(BackupLedger(File(work, args.getOrElse(4) { "card-ledger" }), quietMillis = 0), games, cardServer, quietMillis = 0, log = { println("  log: $it") }, keySuffix = "@$emulator")
        // A decision, when one is given: `sendMine <key>` sends this card's save for a game as the current one.
        if (args.getOrNull(6) == "sendMine") println("  decided: " + runner.sendMine(args[7], store).let { "${it.state} ${it.detail}" })
        runner.run(store).forEach { println("  ${it.state} ${it.title} [${it.key}] ${it.detail}") }
        return
    }

    if (args[2] == "sync") {
        // Acts as a second device: the same two-way sync the app runs, on a folder on this PC. A save is a
        // game and the folder it sits in, so each folder is a line of its own, as it is in the app.
        val ledger = BackupLedger(File(work, "line-ledger"), quietMillis = 0)
        val lines = LineSync(ledger, RommLines(client, device), { println("  log: $it") }) { line, lineServer ->
            SyncRunner(ledger, roms, lineServer, log = { println("  log: $it") }, line = line)
        }
        when (args.getOrNull(4)) {
            null -> Unit
            "keepMine" -> println(lines.runnerFor(args[5]).keepMine(args[5], saves))
            "takeTheirs" -> println(lines.runnerFor(args[5]).takeTheirs(args[5], saves))
            "delete" -> println(lines.runnerFor(args[5]).deleteEverywhere(args[5]))
            else -> error("unknown decision")
        }
        val statuses = lines.run(saves)
        statuses.groupBy { it.state }.forEach { (state, items) -> println("$state: ${items.size}") }
        statuses.filter { it.state !in setOf(GameState.IN_SYNC, GameState.NO_GAME, GameState.EMPTY) }
            .forEach { println("  ${it.state} ${it.title} [${it.key}] ${it.detail}") }
        return
    }

    error("unknown mode: ${args[2]}")
}
