package io.github.anakin06labs.pixelrelay.core

import java.io.File

/**
 * A developer tool: runs the app's backup logic on a PC against a real RomM
 * server and a folder of saves, so it can be checked before a handheld is
 * involved. Run with `gradlew :core:desktopCheck -PcheckArgs="..."`.
 *
 * Arguments: `<server url> <work dir> pair` to start pairing and wait for approval,
 * `<server url> <work dir> preview <saves dir>` to show what would match, or
 * `<server url> <work dir> backup <saves dir>` to upload.
 *
 * The token is kept in `<work dir>/token.txt`. Keep the work dir out of version control.
 */
fun main(args: Array<String>) {
    require(args.size >= 3) { "usage: <server url> <work dir> pair | preview <saves dir> | backup <saves dir>" }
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

    if (args[2] == "preview") {
        val results = scan.saves.map { it to matcher.match(it) }
        println("Matched: ${results.count { it.second is MatchResult.Matched }} of ${results.size}")
        results.filter { it.second !is MatchResult.Matched }
            .groupBy { it.first.folder }
            .forEach { (folder, items) -> println("  not matched in $folder: ${items.size}") }
        return
    }

    val ledger = BackupLedger(File(work, "ledger"), quietMillis = 0)
    val device = deviceFile.takeIf { it.isFile }?.readText()?.trim()
    val runner = BackupRunner(ledger, matcher) { rom, save, data ->
        client.uploadSave(rom.id, save.file.name, data, save.folder, device)
    }
    val outcomes = runner.run(saves)
    outcomes.groupBy { it::class.simpleName }.forEach { (kind, items) -> println("$kind: ${items.size}") }
    outcomes.filterIsInstance<SaveOutcome.Failed>().take(5).forEach { println("  failed ${it.save.relativePath}: ${it.message}") }
    outcomes.filterIsInstance<SaveOutcome.Held>().forEach { println("  held ${it.save.relativePath}: ${it.reasons}") }
    outcomes.filterIsInstance<SaveOutcome.ServerChanged>().take(5).forEach { println("  server changed ${it.save.relativePath}: ${it.detail}") }
}
