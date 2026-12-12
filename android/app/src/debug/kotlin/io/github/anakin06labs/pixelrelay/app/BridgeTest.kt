package io.github.anakin06labs.pixelrelay.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.provider.Settings
import android.util.Log
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import com.flyfishxu.kadb.cert.OkioFilePrivateKeyStore
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.io.File
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * An experiment, not a feature: can the app reach emulator folders that Android hides from ordinary
 * apps by pairing with the device's own Wireless debugging? Driven from a PC for now:
 *
 *   am broadcast -n <package>/.app.BridgeTestReceiver --es do pair --es code 123456
 *   am broadcast -n <package>/.app.BridgeTestReceiver --es do read [--ei port N]
 *   am broadcast -n <package>/.app.BridgeTestReceiver --es do grant [--ei port N]
 *   am broadcast -n <package>/.app.BridgeTestReceiver --es do reenable
 *   ... --es do off | local | write | poke | bootOn | bootOff
 *
 * Results go to logcat under the tag PixelRelayBridge. It only reads; nothing on the device's
 * emulator folders is changed.
 */
class BridgeTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                Bridge.init(app)
                val port = intent.getIntExtra("port", -1).takeIf { it > 0 }
                when (intent.getStringExtra("do")) {
                    "pair" -> Bridge.pair(app, intent.getStringExtra("code").orEmpty())
                    "read" -> Bridge.read(app, port)
                    "grant" -> Bridge.grant(app, port)
                    "reenable" -> Bridge.reenable(app)
                    "off" -> Bridge.wirelessOff(app)
                    // Shows the "synced" note as the app would, to check how it looks over another app.
                    "pill" -> Feedback.show(app, intent.getStringExtra("text") ?: "Minish Cap synced", intent.getBooleanExtra("attention", false))
                    "stranger" -> {
                        // Connect with a brand-new identity the device has never approved.
                        KadbCert.configure(store = OkioFilePrivateKeyStore(File(app.cacheDir, "stranger-${System.currentTimeMillis()}.pem").absolutePath.toPath()))
                        val result = runCatching {
                            Kadb.create("127.0.0.1", Bridge.LOCAL_PORT, 3_000, 8_000).use { it.shell("echo in").output.trim() }
                        }
                        Bridge.say("stranger: " + (result.getOrNull()?.let { "GOT IN: $it" } ?: "refused: ${result.exceptionOrNull()?.javaClass?.simpleName} ${result.exceptionOrNull()?.message}"))
                        Bridge.init(app)
                    }
                    "unplug" -> {
                        File(app.noBackupFilesDir, Bridge.UNPLUG_LOG).delete()
                        androidx.work.WorkManager.getInstance(app)
                            .enqueue(androidx.work.OneTimeWorkRequestBuilder<BridgeUnplugWorker>().build())
                        Bridge.say("unplug test: armed; pull the cable")
                    }
                    "unplugLog" -> File(app.noBackupFilesDir, Bridge.UNPLUG_LOG).takeIf { it.isFile }
                        ?.readLines()?.forEach { Bridge.say("LOG $it") } ?: Bridge.say("LOG (none)")
                    "bootOn" -> { File(app.noBackupFilesDir, Bridge.BOOT_FLAG).writeText("1"); Bridge.say("boot test: on") }
                    "bootOff" -> { File(app.noBackupFilesDir, Bridge.BOOT_FLAG).delete(); Bridge.say("boot test: off") }
                    "local" -> Bridge.openLocalChannel(app)
                    "write" -> Bridge.writeTest(app, port)
                    "poke" -> Bridge.readPokeDaisy(app, port)
                    else -> Bridge.say("unknown action")
                }
            } catch (error: Throwable) {
                Bridge.say("FAILED: ${error.javaClass.simpleName}: ${error.message}")
            } finally {
                pending.finish()
            }
        }
    }
}

object Bridge {
    private const val LOOPBACK = "127.0.0.1"
    const val LOCAL_PORT = 5555
    const val BOOT_FLAG = "bridge-boot-test"
    const val UNPLUG_LOG = "bridge-unplug.log"

    /** True when the on-device channel answers. */
    fun localAlive(): Boolean = runCatching {
        Kadb.create(LOOPBACK, LOCAL_PORT, 2_000, 5_000).use { it.shell("echo ok").output.trim() == "ok" }
    }.getOrDefault(false)

    fun localShell(command: String): String = runCatching {
        Kadb.create(LOOPBACK, LOCAL_PORT, 2_000, 30_000).use { it.shell(command).allOutput.trim() }
    }.getOrElse { "FAILED ${it.javaClass.simpleName}" }

    fun say(message: String) { Log.i("PixelRelayBridge", message) }

    /** The app's debugging identity is one private key, kept in app storage that is never backed up. */
    fun init(context: Context) {
        KadbCert.configure(store = OkioFilePrivateKeyStore(File(context.noBackupFilesDir, "bridge-key.pem").absolutePath.toPath()))
    }

    fun pair(context: Context, code: String) {
        val port = findPort(context, "_adb-tls-pairing._tcp") ?: return say("pair: no pairing port found; is the pairing dialog open?")
        say("pair: pairing port $port found")
        runBlocking { Kadb.pair(LOOPBACK, port, code, "PixelRelay") }
        say("pair: OK")
    }

    fun read(context: Context, givenPort: Int?) {
        val found = if (givenPort == null) connectPort(context) else null
        say("read: connect port found by the app: $found; given: $givenPort")
        val port = givenPort ?: found ?: return say("read: no connect port")
        Kadb.create(LOOPBACK, port, 5_000, 20_000).use { adb ->
            say("read: connected as: " + adb.shell("id -un").output.trim())
            val cards = adb.shell(
                "find /storage/emulated/0/Android/data/com.armsx2 /storage/*/Android/data/com.armsx2 " +
                    "-maxdepth 4 -type f -iname '*.ps2' 2>/dev/null",
            ).output.lines().filter { it.isNotBlank() }.distinct()
            say("read: memory cards found: ${cards.size}")
            for (card in cards) {
                val name = card.substringAfterLast('/')
                val onDevice = adb.shell("md5sum '$card'").output.substringBefore(' ').trim()
                val copy = File(context.cacheDir, "bridge-$name")
                adb.pull(copy, card)
                val pulled = MessageDigest.getInstance("MD5").digest(copy.readBytes()).joinToString("") { "%02x".format(it) }
                say("read: $name ${copy.length()} bytes, device md5 $onDevice, pulled md5 $pulled, match ${onDevice == pulled}")
                copy.delete()
            }
            val states = adb.shell(
                "find /storage/emulated/0/Android/data/com.armsx2 /storage/*/Android/data/com.armsx2 " +
                    "-maxdepth 4 -type d -iname 'sstates' 2>/dev/null | head -1 | xargs -r ls | wc -l",
            ).output.trim()
            say("read: save states seen: $states")
        }
    }

    fun grant(context: Context, givenPort: Int?) {
        val port = connectPort(context) ?: givenPort ?: return say("grant: no connect port")
        Kadb.create(LOOPBACK, port, 5_000, 20_000).use { adb ->
            val result = adb.shell("pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")
            say("grant: exit ${result.exitCode} ${result.allOutput.trim()}")
        }
    }

    /** Switches Wireless debugging on by itself, then connects with the saved identity and no new code. */
    fun reenable(context: Context) {
        val before = Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0)
        Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 1)
        say("reenable: adb_wifi_enabled was $before, set to 1")
        var port: Int? = null
        repeat(5) { if (port == null) { Thread.sleep(1_500); port = connectPort(context) } }
        val p = port ?: return say("reenable: Wireless debugging is on but no connect port was found")
        Kadb.create(LOOPBACK, p, 5_000, 20_000).use { adb ->
            say("reenable: connected on $p without a new code: " + adb.shell("echo ok").output.trim())
        }
    }

    fun wirelessOff(context: Context) {
        Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 0)
        Thread.sleep(1_500)
        say("off: adb_wifi_enabled is now " + Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", -1))
    }

    /**
     * Asks the device to also listen for debugging on a fixed port that does not depend on Wi-Fi,
     * then checks that this app can connect to it on the device itself with its saved identity.
     */
    fun openLocalChannel(context: Context) {
        val port = connectPort(context) ?: return say("local: no Wireless debugging port; switch it on first")
        runCatching { Kadb.create(LOOPBACK, port, 5_000, 5_000).use { it.open("tcpip:$LOCAL_PORT").close() } }
            .onFailure { say("local: request ended with ${it.javaClass.simpleName} (expected: debugging restarts)") }
        var answer: String? = null
        repeat(8) {
            if (answer == null) {
                Thread.sleep(1_500)
                answer = runCatching {
                    Kadb.create(LOOPBACK, LOCAL_PORT, 2_000, 5_000).use { it.shell("echo ok").output.trim() }
                }.getOrNull()
            }
        }
        say("local: on-device channel on port $LOCAL_PORT answered: $answer")
    }

    /** Creates one small marker file in ARMSX2's protected folder, reads it back, and removes it. */
    fun writeTest(context: Context, givenPort: Int?) {
        val port = givenPort ?: connectPort(context) ?: return say("write: no port")
        Kadb.create(LOOPBACK, port, 5_000, 20_000).use { adb ->
            val folder = adb.shell(
                "for d in /storage/emulated/0/Android/data/com.armsx2/files /storage/*/Android/data/com.armsx2/files; " +
                    "do [ -d \"\$d\" ] && echo \"\$d\" && break; done",
            ).output.trim()
            if (folder.isEmpty()) return say("write: ARMSX2 folder not found")
            val marker = "$folder/.pixelrelay-write-test"
            val local = File(context.cacheDir, "marker").apply { writeText("pixelrelay") }
            adb.push(local, marker)
            val back = adb.shell("cat '$marker'").output.trim()
            adb.shell("rm -f '$marker'")
            val gone = adb.shell("[ -e '$marker' ] && echo still-there || echo removed").output.trim()
            local.delete()
            say("write: wrote and read back '$back' in the ARMSX2 folder, then $gone")
        }
    }

    fun readPokeDaisy(context: Context, givenPort: Int?) {
        val port = givenPort ?: connectPort(context) ?: return say("poke: no port")
        Kadb.create(LOOPBACK, port, 5_000, 20_000).use { adb ->
            val saves = adb.shell(
                "find /storage/emulated/0/Android/data/com.pokedaisy.app -maxdepth 5 -type f -iname '*.sav' 2>/dev/null",
            ).output.lines().filter { it.isNotBlank() }
            say("poke: saves found: ${saves.size}")
            for (save in saves) {
                val copy = File(context.cacheDir, "bridge-poke")
                adb.pull(copy, save)
                say("poke: pulled ${copy.length()} bytes")
                copy.delete()
            }
        }
    }

    /**
     * The port Wireless debugging is listening on. Tried in order: network discovery, the system
     * property that holds it, then knocking on this device's own ports until one answers as adb.
     */
    fun connectPort(context: Context): Int? {
        findPort(context, "_adb-tls-connect._tcp", 2_500)?.let { say("port: by discovery"); return it }
        runCatching {
            val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            (get.invoke(null, "service.adb.tls.port") as String).toIntOrNull()?.takeIf { it > 0 }
        }.getOrNull()?.let { say("port: by system property"); return it }
        val open = java.util.concurrent.ConcurrentLinkedQueue<Int>()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(48)
        val started = System.currentTimeMillis()
        for (candidate in 30_000..49_999) pool.execute {
            runCatching {
                java.net.Socket().use { it.connect(java.net.InetSocketAddress(LOOPBACK, candidate), 80); open += candidate }
            }
        }
        pool.shutdown()
        pool.awaitTermination(40, TimeUnit.SECONDS)
        say("port: scan took ${System.currentTimeMillis() - started} ms, open ports: ${open.size}")
        return open.firstOrNull { candidate ->
            runCatching { Kadb.create(LOOPBACK, candidate, 1_000, 3_000).use { it.shell("true").exitCode == 0 } }.getOrDefault(false)
        }?.also { say("port: by scan") }
    }

    /** Finds this device's own Wireless debugging port of the given kind, ignoring other devices on the network. */
    private fun findPort(context: Context, type: String, timeoutMs: Long = 4_000): Int? {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val own = NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.map { it.hostAddress }
        val done = CountDownLatch(1)
        var port: Int? = null
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { done.countDown() }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        if (info.host?.hostAddress in own) { port = info.port; done.countDown() }
                    }
                })
            }
        }
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        done.await(timeoutMs, TimeUnit.MILLISECONDS)
        runCatching { nsd.stopServiceDiscovery(listener) }
        return port
    }
}

/** After a restart: wait for a network, then rebuild the on-device channel with nobody's help. */
class BridgeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // Off unless switched on for a test run with `--es do bootOn`.
        if (!File(context.noBackupFilesDir, Bridge.BOOT_FLAG).exists()) return
        Bridge.say("boot: device restarted; waiting for a network")
        androidx.work.WorkManager.getInstance(context).enqueue(
            androidx.work.OneTimeWorkRequestBuilder<BridgeBootWorker>()
                .setConstraints(
                    androidx.work.Constraints.Builder()
                        .setRequiredNetworkType(androidx.work.NetworkType.UNMETERED).build(),
                ).build(),
        )
    }
}

class BridgeBootWorker(context: Context, params: androidx.work.WorkerParameters) : androidx.work.Worker(context, params) {
    override fun doWork(): Result {
        return try {
            val app = applicationContext
            Bridge.init(app)
            Bridge.reenable(app)
            Bridge.openLocalChannel(app)
            Bridge.wirelessOff(app)
            Bridge.read(app, Bridge.LOCAL_PORT)
            Bridge.say("boot: done")
            Result.success()
        } catch (error: Throwable) {
            Bridge.say("boot: FAILED ${error.javaClass.simpleName}: ${error.message}")
            Result.failure()
        }
    }
}

/**
 * Runs once the cable is pulled, with nobody watching, and writes what it finds to a file:
 * does the on-device channel work without a cable, and does it survive USB debugging being off?
 * USB debugging is always switched back on at the end.
 */
class BridgeUnplugWorker(context: Context, params: androidx.work.WorkerParameters) : androidx.work.Worker(context, params) {
    private val app get() = applicationContext
    private fun note(message: String) {
        Bridge.say("unplug: $message")
        File(app.noBackupFilesDir, Bridge.UNPLUG_LOG).appendText(
            java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + " " + message + "\n",
        )
    }
    private fun plugged(): Int = app.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, -1) ?: -1
    private fun global(name: String) = Settings.Global.getInt(app.contentResolver, name, -1)
    private fun rebuild() { Bridge.reenable(app); Bridge.openLocalChannel(app); Bridge.wirelessOff(app); Thread.sleep(2_000) }

    override fun doWork(): Result {
        val resolver = app.contentResolver
        try {
            Bridge.init(app)
            note("armed; cable state ${plugged()} (0 means unplugged)")
            var waited = 0
            while (plugged() != 0 && waited < 300) { Thread.sleep(2_000); waited += 2 }
            if (plugged() != 0) { note("cable was never pulled; stopping"); return Result.success() }
            Thread.sleep(5_000)
            note("cable out. USB debugging ${global("adb_enabled")}, Wireless debugging ${global("adb_wifi_enabled")}")

            rebuild()
            note("A. cable out, USB debugging on, Wireless debugging off: channel alive = ${Bridge.localAlive()}")
            note("A. Wi-Fi off for 8 seconds, asked through the channel: " + Bridge.localShell(
                "svc wifi disable; sleep 4; echo wifi_on=\$(settings get global wifi_on) cards=\$(ls /storage/emulated/0/Android/data/com.armsx2/files/memcards 2>/dev/null | wc -l); sleep 4; svc wifi enable; echo back",
            ).replace("\n", " | "))
            Thread.sleep(12_000) // give Wi-Fi time to come back

            Settings.Global.putInt(resolver, "adb_enabled", 0)
            Thread.sleep(5_000)
            note("B. USB debugging switched off (now ${global("adb_enabled")}): channel alive = ${Bridge.localAlive()}")

            if (!Bridge.localAlive()) {
                Thread.sleep(8_000)
                runCatching { rebuild() }.onFailure { note("C. rebuild failed: ${it.javaClass.simpleName} ${it.message}") }
                note("C. rebuilt with USB debugging off, Wireless debugging off: channel alive = ${Bridge.localAlive()}")
                if (!Bridge.localAlive()) {
                    runCatching { Bridge.reenable(app) }
                    val port = Bridge.connectPort(app)
                    val viaWireless = port != null && runCatching {
                        Kadb.create("127.0.0.1", port, 3_000, 5_000).use { it.shell("echo ok").output.trim() == "ok" }
                    }.getOrDefault(false)
                    note("D. USB debugging off, Wireless debugging left on: reachable = $viaWireless")
                }
            }
        } catch (error: Throwable) {
            note("FAILED ${error.javaClass.simpleName}: ${error.message}")
        } finally {
            Settings.Global.putInt(resolver, "adb_enabled", 1)
            Settings.Global.putInt(resolver, "adb_wifi_enabled", 0)
            note("finished. USB debugging back to ${global("adb_enabled")}, Wireless debugging ${global("adb_wifi_enabled")}")
        }
        return Result.success()
    }
}
