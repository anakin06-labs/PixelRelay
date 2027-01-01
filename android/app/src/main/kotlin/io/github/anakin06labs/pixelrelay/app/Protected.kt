package io.github.anakin06labs.pixelrelay.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.IBinder
import android.provider.Settings
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import com.flyfishxu.kadb.cert.OkioFilePrivateKeyStore
import io.github.anakin06labs.pixelrelay.core.CardFile
import io.github.anakin06labs.pixelrelay.core.SyncRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import java.io.File
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Access to emulator folders that Android hides from ordinary apps (`Android/data/<emulator>`).
 *
 * The app pairs once with the device's own Wireless debugging, using the six-digit code Android
 * shows. From then on it can open a debugging connection to the device itself and read or write those
 * folders, with no cable, no computer and no other app.
 *
 * What the user is told, and what this does:
 * - Pairing gives this app the same reach as a computer with USB debugging. The app uses it to
 *   read and write emulator save folders and see when they are written, to close an emulator on Restart,
 *   to stay on where a launcher would stop it, and to keep the pairing from lapsing.
 * - After each restart, the first connection needs Wi-Fi for a few seconds. The app then opens a
 *   debugging port that works without Wi-Fi and switches Wireless debugging off again.
 * - That port only stays open while Android's "USB debugging" setting is on. If the user has it off,
 *   the app leaves it off and reaches protected saves over Wireless debugging only, which needs Wi-Fi.
 * - A device that has never been approved gets Android's "Allow USB debugging?" prompt, never access.
 */
/** The way to this device's own debugging service. Apart from [ProtectedAccess], so that a test can stand in for the device. */
internal interface DeviceWay {
    /** The port of Wireless debugging. Null when there is none, as with no Wi-Fi. */
    fun port(context: Context): Int?
    fun pairingPort(context: Context): Int?
    /** Opens a connection, runs one command and gives what it says. Throws when no connection opens. */
    fun shell(port: Int, command: String, connectMillis: Int, answerMillis: Int): String
    fun pair(port: Int, code: String)
    fun pause(millis: Long) = Thread.sleep(millis)
    /** Whether the device is in a Wi-Fi network: with none Android opens no port, however long it is waited for. That Wi-Fi is only switched on is not enough. */
    fun onWifi(context: Context): Boolean
    /** A clock that runs on while the device sleeps, and begins anew with it. */
    fun clock(): Long = android.os.SystemClock.elapsedRealtime()

    companion object {
        /**
         * Whether a connection was turned down because the device does not know this app's key (any more). Android says so in the
         * sign-in, as an alert about the certificate: during the handshake, or, as with TLS 1.3, in the first answer after it. A port
         * that has gone, one that closes the connection, one that does not answer and any other fault of the sign-in are none of that.
         */
        fun refused(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(10).any { one ->
            one is javax.net.ssl.SSLException && one.message.orEmpty().lowercase().let { said -> KEY_ALERTS.any { it in said } }
        }

        /**
         * Whether a pairing came to nothing because of the code. The two sides make a key of the code each, and exchange what they are
         * under it: with another code the device's answer is there and cannot be read, which is this one failure. A connection that
         * was refused, was cut or gave no answer never comes so far, and is none of that.
         */
        fun wrongCode(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(10).any { it is java.io.IOException && it.message == UNREAD }
        /** What the library says then. */
        internal const val UNREAD = "Could not exchange peer info."
        private val KEY_ALERTS = listOf("certificate_unknown", "certificate_required", "unknown_ca", "access_denied")
    }
}

object ProtectedAccess {
    private const val LOOPBACK = "127.0.0.1"
    private const val LOCAL_PORT = 5555
    private const val KEY_FILE = "bridge-key.pem"
    private val lock = Any()
    @Volatile private var configured = false

    private fun configure(context: Context) {
        if (configured) return
        KadbCert.configure(store = OkioFilePrivateKeyStore(File(context.noBackupFilesDir, KEY_FILE).absolutePath.toPath()))
        configured = true
    }

    /**
     * Debug builds only: the app behaves as if the device had never been unlocked, until it is restarted.
     * The unlock itself is not touched. For looking at what a locked device shows.
     */
    @Volatile var pretendLocked = false

    /** When this device was last unlocked while the app was running. Zero when it was not: the Saves page shows a fresh unlock. */
    @Volatile var unlockedAt = 0L

    /** True once the device has approved this app's key and the app can manage Wireless debugging by itself. */
    fun paired(context: Context): Boolean =
        !pretendLocked && File(context.noBackupFilesDir, KEY_FILE).isFile && canChangeSettings(context) && !refused(context) && !offered(context)

    /**
     * True once this device has turned the app's key down: the pairing was taken away in Android's settings, and Unlock has to be done
     * again (PR-SETUP-2). It is kept over a restart of the app, until a connection opens again.
     */
    private fun refused(context: Context) = flags(context).getBoolean(REFUSED, false)
    private const val REFUSED = "refused"
    private fun opens(context: Context) { shut = false; tries = 0; opensNow(context); if (refused(context) || offered(context)) flags(context).edit().remove(REFUSED).remove(OFFERED).commit() }

    /**
     * True once no connection has opened for minutes although Wi-Fi was there, whatever the reason was called (PR-SETUP-2.5): Unlock is offered
     * then, as it is the one way on. The key may still be good, so it is tried for [again], and a connection that opens ends it.
     */
    private fun offered(context: Context) = flags(context).getBoolean(OFFERED, false)
    private const val OFFERED = "offered"

    /**
     * What a wait may look like that is none for the player: every emulator of one look tries by itself, so tries are counted a minute APART. One try
     * waits some 20 seconds for Android to open its port, and Wi-Fi is back within a minute of a restart or of waking: the STRETCH is several
     * times that, with the TRIES the app makes in it every two minutes. Longer than UNBROKEN with no try, the device slept: counted anew.
     */
    private const val TRIES = 4
    private const val APART = 60_000L
    private const val STRETCH = 5 * 60_000L
    private const val UNBROKEN = 10 * 60_000L
    /** Once Unlock is offered: Android may ask the player about the network each time Wireless debugging is switched on. */
    private const val SELDOM = 15 * 60_000L

    private object Real : DeviceWay {
        override fun port(context: Context) = wirelessPort(context)
        override fun pairingPort(context: Context) = findPort(context, "_adb-tls-pairing._tcp")
        override fun shell(port: Int, command: String, connectMillis: Int, answerMillis: Int) =
            try { Kadb.create(LOOPBACK, port, connectMillis, answerMillis).use { it.shell(command).output } }
            // What the library makes of the same alerts when they come during the handshake.
            catch (error: com.flyfishxu.kadb.exception.AdbPairAuthException) { throw javax.net.ssl.SSLHandshakeException("certificate_unknown").apply { initCause(error) } }
        override fun onWifi(context: Context) = runCatching {
            val networks = context.getSystemService(android.net.ConnectivityManager::class.java)
            @Suppress("DEPRECATION") networks.allNetworks.any { networks.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
        }.getOrDefault(false)
        override fun pair(port: Int, code: String) { runBlocking { Kadb.pair(LOOPBACK, port, code, "PixelRelay") } }
    }
    /** Tests only: a stand-in for the device's debugging service. */
    @Volatile internal var wayForTest: DeviceWay? = null
        set(value) { field = value; tries = 0; triedAt = null }
    private val way: DeviceWay get() = wayForTest ?: Real

    /** Whether the device turns the app's key down at [port]. Once may be chance: it is asked a second time, after a pause and at the port of then. */
    private fun turnedDown(context: Context, port: Int): Boolean {
        fun once(at: Int) = runCatching { way.shell(at, "echo ok", 4_000, 5_000) }.exceptionOrNull()?.let(DeviceWay::refused) == true
        if (!once(port)) return false
        way.pause(2_000)
        return once(way.port(context) ?: return false)
    }

    // The tries that came to nothing since the last connection: how many were counted, and when the first and the last of them were.
    private var tries = 0
    private var firstAt = 0L
    private var lastAt = 0L
    /** When a connection was last tried for that did not stand already. */
    @Volatile private var triedAt: Long? = null

    /** No connection opened in a try: app storage is out of reach, and after enough of them Unlock is offered. */
    private fun failed(context: Context, why: String) {
        shut = true
        if (!way.onWifi(context)) { tries = 0; return }
        val now = way.clock(); val since = now - lastAt
        if (tries > 0 && since in 0 until APART) return
        if (tries == 0 || since !in 0..UNBROKEN) { tries = 0; firstAt = now }
        tries++; lastAt = now
        if (tries < TRIES || now - firstAt < STRETCH || offered(context)) return
        flags(context).edit().putBoolean(OFFERED, true).commit()
        Diag.note("No connection to this device in $tries tries on Wi-Fi ($why): Unlock is offered")
    }

    /** Whether app storage is out of reach although Unlock was done once: then it is tried for [again]. */
    fun outOfReach(context: Context): Boolean = shut || offered(context)

    /**
     * Tries for a connection where the last one did not open: for the service, every few minutes, and [now], as a network is back. Nothing without
     * Wi-Fi. True when something is to be shown in another way: app storage is within reach again, or Unlock is offered from now on.
     */
    fun again(context: Context, now: Boolean = false): Boolean {
        val was = paired(context)
        if (!outOfReach(context) || !way.onWifi(context)) return false
        if (!now && offered(context) && triedAt?.let { way.clock() - it in 0 until SELDOM } == true) return false
        return atPort(context, again = true) { true } == true || paired(context) != was
    }

    private fun canChangeSettings(context: Context) =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun global(context: Context, name: String) = Settings.Global.getInt(context.contentResolver, name, 0)

    fun developerOptionsOn(context: Context) = global(context, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) == 1
    fun wirelessDebuggingOn(context: Context) = global(context, "adb_wifi_enabled") == 1
    fun usbDebuggingOn(context: Context) = global(context, Settings.Global.ADB_ENABLED) == 1

    private fun alive(port: Int): Boolean = runCatching {
        way.shell(port, "echo ok", 1_500, 4_000).trim() == "ok"
    }.getOrDefault(false)

    /** Wireless debugging stays on between two questions, see [keep]. */
    @Volatile internal var kept = false
        private set
    @Volatile private var keptPort: Int? = null

    /**
     * True from the moment a connection to this device could not be opened although Unlock was done, until one opens again
     * (PR-SYNC-5): after a restart of the device there is none until Wi-Fi has been on once. While it is so, app storage
     * cannot be reached, and nothing in it is called reachable.
     */
    @Volatile var shut = false

    /** Which start of the handheld it is, as Android counts them; null where it does not say. */
    private fun start(context: Context): Int? = global(context, Settings.Global.BOOT_COUNT).takeIf { it > 0 }
    /** A connection has opened: kept with the start of the handheld it was in. */
    internal fun opensNow(context: Context) { val now = start(context) ?: return; if (flags(context).getInt(OPENED_IN, 0) != now) flags(context).edit().putInt(OPENED_IN, now).apply() }
    /** The handheld was started again since a connection last opened: only then is it a matter of the restart that none does. */
    internal fun restarted(context: Context): Boolean = flags(context).getInt(OPENED_IN, 0).let { then -> then > 0 && start(context).let { it != null && it != then } }
    private const val OPENED_IN = "openedIn"

    /** [work] at a port where a connection has just opened: app storage is within reach again. */
    private fun <T> reached(context: Context, port: Int, work: (Int) -> T): T { opened = true; opens(context); if (port == LOCAL_PORT) localOpened = true; return work(port) }
    private var opened = false
    /** A connection has opened without Wireless debugging since the app runs: this app's key is known there. */
    @Volatile private var localOpened = false

    /**
     * Whether the unlock can be used without switching anything on and without Android asking the player anything: for what the app looks at by
     * itself every few minutes. Where it cannot, that is left for the next time.
     */
    fun standing(context: Context): Boolean = paired(context) && localOpened && synchronized(lock) { alive(LOCAL_PORT) }

    /**
     * While an emulator is open its folder is asked about every few seconds (PR-SYNC-5). Where that needs Wireless debugging, it
     * stays on until the emulator is left, instead of going on and off each time.
     */
    fun keep(context: Context, on: Boolean) {
        kept = on
        if (!on) synchronized(lock) { if (!kept) { keptPort = null; tidy(context) } }
    }

    /**
     * Runs [work] with a debugging connection to this device, or returns null when none can be made
     * right now (not paired, or no Wi-Fi since the last restart). Wireless debugging is switched back
     * off afterward if this call switched it on.
     */
    fun <T> withDevice(context: Context, work: (Kadb) -> T): T? = atPort(context) { port -> Kadb.create(LOOPBACK, port, 3_000, 60_000).use(work) }

    /** [withDevice], with the port alone. */
    internal fun <T> atPort(context: Context, /** Also while Unlock is offered because none opened. */ again: Boolean = false, work: (Int) -> T): T? = synchronized(lock) {
        if (!paired(context) && !(again && offered(context) && !pretendLocked && !refused(context) && canChangeSettings(context))) return null
        if (wayForTest == null) configure(context)
        if (alive(LOCAL_PORT)) return reached(context, LOCAL_PORT, work)
        keptPort?.let { port -> if (alive(port)) return reached(context, port, work) else keptPort = null }
        // Whether a connection opened in this try: only when none did is app storage out of reach.
        opened = false
        triedAt = way.clock()
        val wasOn = wirelessDebuggingOn(context)
        try {
            if (!wasOn) {
                flags(context).edit().putBoolean("switchedOn", true).commit()
                Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 1)
            }
            var port: Int? = null
            repeat(6) { if (port == null) { way.pause(1_200); port = way.port(context) } }
            val found = port ?: run { failed(context, "no port"); return null }
            // The pairing is gone: not a matter of Wi-Fi, and nothing opens before Unlock is done again.
            if (turnedDown(context, found)) { flags(context).edit().putBoolean(REFUSED, true).commit(); keptPort = null; Diag.note("Android has turned down this app's key: Unlock has to be done again"); return null }
            // With USB debugging on, ask for a port that keeps working without Wi-Fi until the next restart.
            if (usbDebuggingOn(context)) {
                if (wayForTest == null) runCatching { Kadb.create(LOOPBACK, found, 4_000, 5_000).use { it.open("tcpip:$LOCAL_PORT").close() } }
                repeat(6) { if (!alive(LOCAL_PORT)) way.pause(1_200) }
                if (alive(LOCAL_PORT)) {
                    if (!wasOn) Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 0)
                    return reached(context, LOCAL_PORT, work)
                }
            }
            val again = way.port(context) ?: found
            // A connection is made with the first command: only one that answers is open.
            way.shell(again, "echo ok", 4_000, 10_000)
            if (kept) keptPort = again
            reached(context, again, work)
        } catch (error: Exception) {
            // No connection could be opened. Work that failed on an open one says nothing about the way there.
            if (!opened) failed(context, error.javaClass.simpleName)
            null
        } finally {
            if (!wasOn && !kept) {
                runCatching { Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 0) }
                flags(context).edit().remove("switchedOn").apply()
            }
        }
    }

    /** What a wrong code is answered with: it is asked for once more. */
    const val NOT_ACCEPTED = "Android did not accept that code"

    /** What is said of a code that was not the one Android showed. */
    const val WRONG_CODE = "Wrong code · Try again"
    /** Android shows no code at the moment. */
    const val NOT_OPEN = "Open the pairing code, then try again"

    /** Where Android last had its pairing code open: another place is another code. */
    @Volatile internal var pairingAt: Int? = null
    /** Where Android has its pairing code open now; null while it shows none. */
    internal fun pairingPort(context: Context): Int? = way.pairingPort(context)?.also { pairingAt = it }

    /** Pairs with the code Android is showing, then grants this app what it needs to manage the connection itself. */
    fun pair(context: Context, code: String): String? {
        if (wayForTest == null) configure(context)
        val pairingPort = pairingPort(context) ?: return NOT_OPEN
        try {
            way.pair(pairingPort, code)
        } catch (error: Exception) {
            // The code itself is written down nowhere.
            Diag.error("pairing", error)
            return if (DeviceWay.wrongCode(error)) WRONG_CODE else NOT_ACCEPTED
        }
        var port: Int? = null
        repeat(6) { if (port == null) { way.pause(1_000); port = way.port(context) } }
        val found = port ?: return "Not connected. Is Wireless debugging still on?"
        return try {
            way.shell(found, "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS", 4_000, 20_000)
            opens(context)
            if (!canChangeSettings(context)) return "Paired, but Android did not allow the app to manage the connection."
            // Android forgets a debugging approval that goes unused for a week unless this is set.
            runCatching { Settings.Global.putLong(context.contentResolver, "adb_allowed_connection_time", 0) }
            null
        } catch (error: Exception) {
            Diag.error("connecting after pairing", error)
            "Paired, but the connection failed. Try again"
        }
    }

    /**
     * Undoes what pairing set up: Android's own time limit on debugging approvals comes back, the
     * extra debugging port is closed, the app gives up its right to change system settings, and its
     * key is deleted. The entry under "Paired devices" in Wireless debugging is the user's to remove.
     */
    fun forget(context: Context): Boolean {
        runCatching { Settings.Global.putLong(context.contentResolver, "adb_allowed_connection_time", 7L * 24 * 60 * 60 * 1000) }
        runCatching { StayRunning.giveUp(context) }
        val switchedOn = !wirelessDebuggingOn(context)
        if (offered(context)) runCatching { again(context, now = true) }
        val reached = runCatching {
            withDevice(context) { adb ->
                // Everything in one command, because the first part takes away the right to do the rest
                // any other way: give up the settings permission, switch Wireless debugging off if this
                // app switched it on, and send the debugging service back to normal, which closes the port.
                val wifiOff = if (switchedOn || !usbDebuggingOn(context)) "settings put global adb_wifi_enabled 0; " else ""
                runCatching { adb.shell("pm revoke ${context.packageName} android.permission.WRITE_SECURE_SETTINGS; $wifiOff" + "true") }
                runCatching { adb.open("usb:").close() }
                true
            }
        }.getOrNull() == true
        // Out of reach (no Wi-Fi since a restart): keep the key so this can be tried again, and say so.
        // A key the device does not take any more undoes nothing, now or later: it goes.
        if (!reached && canChangeSettings(context) && !refused(context)) return false
        File(context.noBackupFilesDir, KEY_FILE).delete()
        configured = false
        flags(context).edit().remove("switchedOn").remove(REFUSED).remove(OFFERED).apply()
        return true
    }

    private fun flags(context: Context) = context.getSharedPreferences("protected", Context.MODE_PRIVATE)

    /**
     * If the app was stopped in the moment it had Wireless debugging switched on for itself, switch it
     * off again. Called when the app starts.
     */
    fun tidy(context: Context) {
        if (!flags(context).getBoolean("switchedOn", false)) return
        if (canChangeSettings(context)) runCatching { Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 0) }
        flags(context).edit().remove("switchedOn").apply()
    }

    /** Quotes a path for the device's shell, so no file or folder name can be read as a command. */
    /**
     * A file this app put in an emulator's folder belongs, on storage that keeps owners, to the unlock and not to the
     * emulator, which could then read its save but never write it again. It is opened to the emulator. Only
     * the file's owner may do this, so it changes nothing for a file that is the emulator's own.
     */
    fun handBack(adb: Kadb, file: String) { runCatching { adb.shell("chmod 666 ${quoted(file)} 2>/dev/null") } }

    fun quoted(text: String): String = "'" + text.replace("'", "'\\''") + "'"

    private fun wirelessPort(context: Context): Int? {
        findPort(context, "_adb-tls-connect._tcp", 2_000)?.let { return it }
        return runCatching {
            val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
            (get.invoke(null, "service.adb.tls.port") as String).toIntOrNull()?.takeIf { it > 0 }
        }.getOrNull()
    }

    /** Finds this device's own debugging port of the given kind, ignoring other devices on the network. */
    fun findPort(context: Context, type: String, timeoutMs: Long = 4_000): Int? {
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
        runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { return null }
        done.await(timeoutMs, TimeUnit.MILLISECONDS)
        runCatching { nsd.stopServiceDiscovery(listener) }
        return port
    }
}

/** A memory card as it goes between the app and a protected folder. */
internal object Packed {
    fun of(data: ByteArray): ByteArray = java.io.ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(data) } }.toByteArray()

    /** What is in it, when it is whole and [size] long; else null, and the card is read as it is. */
    fun open(packed: ByteArray, size: Int): ByteArray? = runCatching { java.util.zip.GZIPInputStream(packed.inputStream()).use { it.readBytes() } }.getOrNull()?.takeIf { it.size == size }
}

/** A memory card inside a protected emulator folder, reached through [ProtectedAccess]. */
class ProtectedCard(
    private val context: Context, private val packageName: String, override val path: String,
) : CardFile {
    private val undoFile = File(context.filesDir, "undo/$packageName-${path.substringAfterLast('/')}")

    private fun locate(adb: Kadb): String? = path

    /** What a folder of cards holds: the cards, what the emulator's settings say of its slots, and whether the storage it is on was read: a folder that is not there then is known not to be. */
    class InFolder(val cards: List<ProtectedCard>, val settings: String?, val there: Boolean)

    companion object {
        /** Where a packed card lies for the moment it is on its way: a place of the unlock's own, where no emulator looks. */
        private const val ON_THE_WAY = "/data/local/tmp/pixelrelay-card"

        /**
         * The memory cards in the folder the user pointed at for an emulator: every card file directly in it, by name, and what
         * the emulator's own settings beside that folder say of its slots, asked for in one go. No card when the folder holds
         * none yet; null when it cannot be reached right now.
         */
        fun inFolder(context: Context, packageName: String, folder: String): InFolder? = ProtectedAccess.withDevice(context) { adb ->
            val (said, cards) = adb.shell("[ -d ${ProtectedAccess.quoted(folder.substringBefore("/Android/data/") + "/Android/data")} ] && echo $THERE; find ${ProtectedAccess.quoted(folder)} -maxdepth 1 -type f -iname '*.ps2' 2>/dev/null | sort; grep -h '^ *Slot[12]_' ${ProtectedAccess.quoted(folder.trimEnd('/').substringBeforeLast('/'))}/PCSX2*.ini 2>/dev/null").output
                .lines().filter { it.isNotBlank() }.distinct().partition { !it.startsWith("/") }
            InFolder(cards.map { ProtectedCard(context, packageName, it) }, (said - THERE).joinToString("\n").ifEmpty { null }, THERE in said)
        }
        private const val THERE = "there"
    }

    override fun stat(): Pair<Long, Long>? = ProtectedAccess.withDevice(context) { adb ->
        val card = locate(adb) ?: return@withDevice null
        val parts = adb.shell("stat -c '%s %Y' ${ProtectedAccess.quoted(card)}").output.trim().split(' ')
        if (parts.size != 2) null else (parts[0].toLongOrNull() ?: return@withDevice null) to (parts[1].toLongOrNull() ?: return@withDevice null) * 1000
    }

    override fun read(): ByteArray = ProtectedAccess.withDevice(context) { adb ->
        val card = locate(adb) ?: error("the memory card cannot be found")
        val copy = File.createTempFile("card-read", ".tmp", context.cacheDir)
        try {
            packed(adb, card, copy) ?: run { adb.pull(copy, card); copy.readBytes() }
        } finally {
            copy.delete()
        }
    } ?: error("the emulator's folder cannot be reached right now")

    /** The card, packed on its way here: most of one is empty, and reading it whole takes seconds (PR-SYNC-2.1). Null when that did not work out. */
    private fun packed(adb: Kadb, card: String, copy: File): ByteArray? {
        val there = "$ON_THE_WAY-${java.util.UUID.randomUUID()}"
        return try {
            val size = adb.shell("gzip -1 -c ${ProtectedAccess.quoted(card)} > $there && stat -c '%s' ${ProtectedAccess.quoted(card)}").takeIf { it.exitCode == 0 }?.output?.trim()?.toIntOrNull() ?: return null
            adb.pull(copy, there)
            Packed.open(copy.readBytes(), size)
        } catch (error: Exception) {
            Diag.error("a card read packed", error); null
        } finally { runCatching { adb.shell("rm -f $there") } }
    }

    /** Puts the card's new contents at [staged], packed on the way. Whoever calls checks what arrived. False when that did not work out. */
    private fun pushedPacked(adb: Kadb, data: ByteArray, local: File, staged: String): Boolean {
        val there = "$ON_THE_WAY-${java.util.UUID.randomUUID()}"
        return try {
            local.writeBytes(Packed.of(data)); adb.push(local, there)
            adb.shell("gzip -dc < $there > ${ProtectedAccess.quoted(staged)}").exitCode == 0
        } catch (error: Exception) {
            Diag.error("a card written packed", error); false
        } finally { runCatching { adb.shell("rm -f $there") } }
    }

    override fun write(data: ByteArray) {
        ProtectedAccess.withDevice(context) { adb ->
            val card = locate(adb) ?: error("the memory card cannot be found")
            val staged = "$card.pixelrelay-new"
            val local = File(context.cacheDir, "card-write.tmp")
            try {
                // The cards folder itself may not be there yet, on an emulator that has never made a card.
                adb.shell("mkdir -p ${ProtectedAccess.quoted(card.substringBeforeLast('/'))}")
                if (!pushedPacked(adb, data, local, staged)) { local.writeBytes(data); adb.push(local, staged) }
                // The copy on the device is checked before it replaces the card.
                val size = adb.shell("stat -c '%s' ${ProtectedAccess.quoted(staged)}").output.trim().toLongOrNull()
                val sum = adb.shell("md5sum ${ProtectedAccess.quoted(staged)}").output.substringBefore(' ').trim()
                val expected = java.security.MessageDigest.getInstance("MD5").digest(data).joinToString("") { "%02x".format(it) }
                if (size != data.size.toLong() || sum != expected) {
                    adb.shell("rm -f ${ProtectedAccess.quoted(staged)}")
                    error("the copy of the card on the device did not match")
                }
                // Written through to storage, then swapped in one step.
                adb.shell("sync")
                check(adb.shell("mv ${ProtectedAccess.quoted(staged)} ${ProtectedAccess.quoted(card)}").exitCode == 0) { "the card could not be replaced" }
                ProtectedAccess.handBack(adb, card)
                adb.shell("sync")
            } finally {
                local.delete()
            }
        } ?: error("the emulator's folder cannot be reached right now")
    }

    override fun keepUndo(data: ByteArray) = SyncRunner.writeSafely(undoFile, data)

    override fun emulatorRunning(): Boolean =
        ProtectedAccess.withDevice(context) { adb -> Running.hasScreen(packageName, adb.shell(Running.command(packageName)).output) } ?: true
}

/** A memory card in an ordinary folder: one the user pointed at outside any app's own storage. */
class PlainCard(private val file: File, private val undoFile: File, private val running: () -> Boolean) : CardFile {
    override val path: String get() = file.path
    override fun stat(): Pair<Long, Long>? = if (file.isFile) file.length() to file.lastModified() else null
    override fun read(): ByteArray = file.readBytes()
    override fun write(data: ByteArray) = SyncRunner.writeSafely(file, data)
    override fun keepUndo(data: ByteArray) = SyncRunner.writeSafely(undoFile, data)
    override fun emulatorRunning(): Boolean = running()
}

/**
 * A folder inside an emulator's protected data, as a tree of save files, reached through [ProtectedAccess].
 * Only the folders named in [below] are looked at; nothing else in the emulator's data is read or touched.
 */
class ProtectedTree(private val context: Context, private val root: String, private val below: List<String>) : io.github.anakin06labs.pixelrelay.core.SaveTree {
    override val path: String get() = root

    private fun <T> device(work: (Kadb) -> T): T = ProtectedAccess.withDevice(context, work) ?: error("the emulator's folder cannot be reached right now")

    override fun files(): Map<String, Long> = device { adb ->
        val listing = adb.shell(
            "cd ${ProtectedAccess.quoted(root)} 2>/dev/null && for d in " + below.joinToString(" ") { ProtectedAccess.quoted(it) } +
                "; do [ -d \"\$d\" ] && find \"\$d\" -type f -exec stat -c '%Y|%n' {} +; done 2>/dev/null",
        ).output
        listing.lines().mapNotNull { line ->
            val at = line.indexOf('|').takeIf { it > 0 } ?: return@mapNotNull null
            val name = line.substring(at + 1).removePrefix("./")
            name.takeIf { it.isNotBlank() }?.let { it to (line.substring(0, at).toLongOrNull() ?: 0) * 1000 }
        }.toMap()
    }

    override fun read(path: String): ByteArray = device { adb ->
        val copy = File(context.cacheDir, "tree-read.tmp")
        try { adb.pull(copy, "$root/$path"); copy.readBytes() } finally { copy.delete() }
    }

    override fun write(path: String, data: ByteArray) = device { adb ->
        val target = "$root/$path"
        val local = File(context.cacheDir, "tree-write.tmp")
        try {
            local.writeBytes(data)
            // The copy is made beside the save and swapped in one step, so a save is never half written.
            val beside = runCatching {
                val staged = "$target.pixelrelay-new"
                adb.shell("mkdir -p ${ProtectedAccess.quoted(target.substringBeforeLast('/'))}")
                adb.push(local, staged)
                val size = adb.shell("stat -c '%s' ${ProtectedAccess.quoted(staged)}").output.trim().toLongOrNull()
                if (size != data.size.toLong()) { adb.shell("rm -f ${ProtectedAccess.quoted(staged)}"); error("the copy of the save on the device did not match") }
                check(adb.shell("mv ${ProtectedAccess.quoted(staged)} ${ProtectedAccess.quoted(target)}").exitCode == 0) { "the save could not be put in place" }
            }
            if (beside.isFailure) {
                // Some emulators let nothing new be made in their folder. A save that is already there can
                // still be written into: the copy is made elsewhere, checked, then poured into the save's own file.
                val staged = "/data/local/tmp/pixelrelay-write.new"
                adb.push(local, staged)
                val poured = adb.shell("[ -f ${ProtectedAccess.quoted(target)} ] && cat ${ProtectedAccess.quoted(staged)} > ${ProtectedAccess.quoted(target)}; echo \$?; rm -f ${ProtectedAccess.quoted(staged)}").output.trim().lines().firstOrNull()
                val size = adb.shell("stat -c '%s' ${ProtectedAccess.quoted(target)}").output.trim().toLongOrNull()
                if (poured != "0") throw io.github.anakin06labs.pixelrelay.core.MadeByEmulator()
                if (size != data.size.toLong()) error("the save could not be put in place")
            }
            ProtectedAccess.handBack(adb, target)
            io.github.anakin06labs.pixelrelay.core.OwnWrites.note(target)
        } finally { local.delete() }
        Unit
    }

    override fun delete(path: String) { device { adb -> adb.shell("rm -f ${ProtectedAccess.quoted("$root/$path")}") } }
}

/** A folder of save states inside an emulator's protected data. A state is read only when it is asked for. */
class ProtectedStateFolder(private val context: Context, private val root: String) : io.github.anakin06labs.pixelrelay.core.StateFolder {
    private val tree = ProtectedTree(context, root, listOf("."))

    private fun shell(command: String): String = (ProtectedAccess.withDevice(context) { adb -> adb.shell(command).output } ?: error("its folder cannot be reached right now"))

    override fun files(): Map<String, io.github.anakin06labs.pixelrelay.core.StateStamp> {
        // The last line says the folder was read to its end: one that could not be is never taken for an empty one.
        // One the emulator has not made yet is neither.
        val lines = shell("[ -d ${ProtectedAccess.quoted(root)} ] || echo '|none'; cd ${ProtectedAccess.quoted(root)} 2>/dev/null && { find . -maxdepth ${io.github.anakin06labs.pixelrelay.core.StateScanner.MAX_DEPTH + 1} -type f -exec stat -c '%s|%Y|%n' {} + 2>/dev/null; echo '|end'; }").lines()
        if (lines.any { it.trim() == "|none" }) throw NoFolderYet()
        check(lines.any { it.trim() == "|end" }) { "its folder cannot be reached right now" }
        return lines.mapNotNull { line ->
            val parts = line.split('|', limit = 3)
            val size = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val name = parts.getOrNull(2)?.removePrefix("./")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            name to io.github.anakin06labs.pixelrelay.core.StateStamp(size, (parts[1].toLongOrNull() ?: 0) * 1000)
        }.toMap()
    }

    override fun read(path: String): ByteArray = tree.read(path)

    override fun write(path: String, data: ByteArray, atMillis: Long): io.github.anakin06labs.pixelrelay.core.StateStamp {
        tree.write(path, data)
        val file = ProtectedAccess.quoted("$root/$path")
        val said = shell((if (atMillis > 0) "touch -d @${atMillis / 1000} $file 2>/dev/null; " else "") + "stat -c '%s|%Y' $file").trim().lines().last().split('|')
        return io.github.anakin06labs.pixelrelay.core.StateStamp(said[0].toLong(), said[1].toLong() * 1000)
    }
}

/**
 * Walks the one-time pairing through from a notification, because Android's pairing code is only
 * valid while its dialog stays on screen, and the user cannot be in two apps at once. The service
 * waits for the dialog to open, then asks for the code in a notification reply.
 */
class PairingService : Service() {
    sealed interface Stage {
        data object Idle : Stage
        data object WaitingForDialog : Stage
        /** [said]: what came of the code before, when it has to be typed once more. */
        data class CodeNeeded(val said: String? = null) : Stage
        data object Working : Stage
        data object Done : Stage
        data class Failed(val reason: String) : Stage
    }

    @Volatile private var running = false
    /** Under which number the notification stands. */
    @Volatile private var note = NOTIFICATION

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CODE -> {
                val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.filter(Char::isDigit)?.toString().orEmpty()
                submit(code)
            }
            ACTION_CANCEL -> finish(Stage.Idle)
            else -> begin()
        }
        return START_NOT_STICKY
    }

    private fun begin() {
        if (running) return
        running = true
        set(Stage.WaitingForDialog)
        startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        thread(name = "pixelrelay-pairing") {
            val deadline = System.currentTimeMillis() + 10 * 60_000
            while (running && stage.value == Stage.WaitingForDialog && System.currentTimeMillis() < deadline) {
                ProtectedAccess.findPort(this, "_adb-tls-pairing._tcp", 2_500)?.let { ProtectedAccess.pairingAt = it; set(Stage.CodeNeeded()) }
            }
            if (running && stage.value == Stage.WaitingForDialog) finish(Stage.Failed("The pairing code was not opened in time"))
        }
    }

    private fun submit(code: String) {
        // Of another length it cannot be the one Android shows.
        if (code.length != 6) return askAgain(ProtectedAccess.WRONG_CODE)
        val again = (stage.value as? Stage.CodeNeeded)?.said != null
        set(Stage.Working)
        thread(name = "pixelrelay-pairing-code") {
            val problem = ProtectedAccess.pair(this, code)
            if (problem == null) {
                ProtectedAccess.unlockedAt = System.currentTimeMillis()
                Engine.get(this).activity.add("App storage unlocked.")
                finish(Stage.Done)
                runCatching { StayRunning.ensure(this) }
                Engine.get(this).sync()
            } else if (problem == ProtectedAccess.WRONG_CODE) {
                askAgain(problem)
            } else if (problem == ProtectedAccess.NOT_ACCEPTED) {
                if (again) askAgain(null) else set(Stage.CodeNeeded())
            } else if (again && problem == ProtectedAccess.NOT_OPEN) {
                // Android closes its code after a wrong one: it is typed once a new one is open.
                askAgain(problem)
            } else {
                finish(Stage.Failed(problem))
            }
        }
    }

    /**
     * Asks for the code once more, as easily as at first: the notification with its field comes up by itself, now, and again when Android shows
     * another code. An update of the one that is there would stay in the shade, so it is a new one in its place.
     */
    private fun askAgain(said: String?) {
        val next = Stage.CodeNeeded(said); state.value = next
        if (!running) return
        fun comesUp() {
            val before = note; note = if (before == NOTIFICATION) AGAIN else NOTIFICATION
            startForeground(note, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            getSystemService(NotificationManager::class.java).cancel(before)
        }
        comesUp()
        thread(name = "pixelrelay-pairing-again") {
            val deadline = System.currentTimeMillis() + 10 * 60_000
            var was = ProtectedAccess.pairingAt
            while (running && stage.value === next && System.currentTimeMillis() < deadline) {
                val now = ProtectedAccess.pairingPort(this)
                if (now != null && now != was && running && stage.value === next) comesUp()
                was = now
                Thread.sleep(200)
            }
        }
    }

    private fun set(next: Stage) {
        state.value = next
        if (running) getSystemService(NotificationManager::class.java).notify(note, notification())
    }

    private fun finish(last: Stage) {
        state.value = last
        running = false
        getSystemService(NotificationManager::class.java).notify(note, notification())
        stopForeground(STOP_FOREGROUND_DETACH)
        if (last == Stage.Idle || last == Stage.Done) getSystemService(NotificationManager::class.java).cancel(note)
        stopSelf()
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Pairing", NotificationManager.IMPORTANCE_HIGH))
        val text = when (val now = state.value) {
            Stage.Idle, Stage.WaitingForDialog -> PAIR_HINT
            is Stage.CodeNeeded -> now.said ?: "Type the 6-digit code"
            Stage.Working -> "Pairing…"
            Stage.Done -> "Paired."
            is Stage.Failed -> now.reason
        }
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_pixelrelay)
            .setContentTitle("PixelRelay pairing")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(state.value !is Stage.Failed)
        if (state.value is Stage.CodeNeeded) {
            val reply = PendingIntent.getService(
                this, 1, Intent(this, PairingService::class.java).setAction(ACTION_CODE),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val input = RemoteInput.Builder(KEY_CODE).setLabel("Six-digit code").build()
            builder.addAction(Notification.Action.Builder(null, "Code", reply).addRemoteInput(input).build())
        }
        val cancel = PendingIntent.getService(this, 2, Intent(this, PairingService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE)
        if (state.value != Stage.Done) builder.addAction(Notification.Action.Builder(null, "Cancel", cancel).build())
        return builder.build()
    }

    companion object {
        /**
         * What to press in Android's settings to pair. Android opens them at the "Wireless debugging" line and no
         * further: the page behind it, where the pairing button is, cannot be opened from outside. So both presses
         * are named. The words of the line open the page; its switch would only turn Wireless debugging off.
         */
        const val PAIR_HINT = "Tap the words \"Wireless debugging\", then \"Pair device with pairing code\""
        /** The press on Android's page as the unlock page names it, before the app is left (PR-SETUP-2). */
        const val PAIR_STEP = "Enter the pairing code"
        const val PAIR_LINE = "Tap Wireless debugging, then \"Pair device with pairing code\", and type the code in the PixelRelay notification"
        private const val CHANNEL = "pairing"
        private const val NOTIFICATION = 2
        private const val AGAIN = 3
        private const val KEY_CODE = "code"
        private const val ACTION_CODE = "io.github.anakin06labs.pixelrelay.PAIR_CODE"
        private const val ACTION_CANCEL = "io.github.anakin06labs.pixelrelay.PAIR_CANCEL"

        private val state = MutableStateFlow<Stage>(Stage.Idle)
        val stage: StateFlow<Stage> get() = state

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PairingService::class.java))
        }

        fun cancel(context: Context) {
            runCatching { context.startService(Intent(context, PairingService::class.java).setAction(ACTION_CANCEL)) }
        }
    }
}
