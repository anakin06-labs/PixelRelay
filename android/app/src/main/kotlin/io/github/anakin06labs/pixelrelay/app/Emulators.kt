package io.github.anakin06labs.pixelrelay.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

/** How far this version of the app can go with an emulator's saves. */
enum class Support {
    /** Saves are found and synced. */
    SYNCED,
    /** Saves sit in a folder Android hides from other apps; reaching them needs the one-time pairing. */
    PROTECTED,
    /** The emulator is recognised, but its saves are not synced by this version. */
    LATER,
}

class KnownEmulator(
    val id: String, val name: String, val packages: List<String>, val support: Support, val systems: String,
    /** The systems whose games this emulator plays, by [io.github.anakin06labs.pixelrelay.core.Systems] id. Empty for one that plays many. */
    val plays: Set<String> = emptySet(),
)

class InstalledEmulator(val emulator: KnownEmulator, val packageName: String, val label: String, val icon: ImageBitmap?)

/** The emulators this app looks for. Adding one here and to the manifest's queries makes it show up. */
object Emulators {
    val known = listOf(
        KnownEmulator(Engine.RETROARCH, "RetroArch", Engine.RETROARCH_PACKAGES.toList(), Support.SYNCED, "Many systems"),
        KnownEmulator("armsx2", "ARMSX2", listOf("com.armsx2"), Support.PROTECTED, "PlayStation 2", setOf("ps2")),
        KnownEmulator("aethersx2", "AetherSX2", listOf("xyz.aethersx2.android"), Support.PROTECTED, "PlayStation 2", setOf("ps2")),
        KnownEmulator("ppsspp", "PPSSPP", listOf("org.ppsspp.ppsspp", "org.ppsspp.ppssppgold"), Support.LATER, "PSP", setOf("psp")),
        KnownEmulator("dolphin", "Dolphin", listOf("org.dolphinemu.dolphinemu"), Support.LATER, "GameCube and Wii", setOf("ngc", "wii")),
        KnownEmulator("azahar", "Azahar", listOf("org.azahar_emu.azahar", "io.github.lime3ds.android"), Support.LATER, "Nintendo 3DS", setOf("3ds")),
        KnownEmulator("eden", "Eden", listOf("dev.eden.eden_emulator"), Support.PROTECTED, "Nintendo Switch", setOf("switch")),
        KnownEmulator("duckstation", "DuckStation", listOf("com.github.stenzek.duckstation"), Support.LATER, "PlayStation", setOf("psx")),
        KnownEmulator("melonds", "melonDS", listOf("me.magnum.melonds"), Support.LATER, "Nintendo DS", setOf("nds")),
        KnownEmulator("pokedaisy", "PokeDaisy", listOf("com.pokedaisy.app"), Support.PROTECTED, "Game Boy Advance hacks"),
        KnownEmulator("mupen64", "Mupen64Plus FZ", listOf("org.mupen64plusae.v3.fzurita"), Support.LATER, "Nintendo 64", setOf("n64")),
        KnownEmulator("flycast", "Flycast", listOf("com.flycast.emulator"), Support.LATER, "Dreamcast", setOf("dc")),
    )

    /** The known emulators that are installed, synced ones first. */
    fun installed(context: Context): List<InstalledEmulator> {
        val packages = context.packageManager
        return known.mapNotNull { emulator ->
            emulator.packages.firstNotNullOfOrNull { name ->
                runCatching {
                    val info = packages.getApplicationInfo(name, 0)
                    InstalledEmulator(
                        emulator, name, packages.getApplicationLabel(info).toString(),
                        runCatching { packages.getApplicationIcon(info).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                    )
                }.getOrNull()
            }
        }.sortedBy { it.emulator.support.ordinal }
    }

    /** Brings an emulator to the front, for the user to finish its own first-run setup. */
    fun open(context: Context, packageName: String) {
        runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /**
     * Turns the folder a user picked in Android's folder picker into a plain path, for folders on
     * shared storage or an SD card. Returns null for anything else, such as another app's own files.
     */
    fun pathOf(tree: Uri): String? {
        if (tree.authority != "com.android.externalstorage.documents") return null
        val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
        val volume = id.substringBefore(':')
        val rest = id.substringAfter(':', "")
        val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
        return if (rest.isEmpty()) root else "$root/$rest"
    }
}

/** An emulator's tile: its own icon, its name, a state tag, and whatever the caller puts underneath. */
@Composable
fun EmulatorTile(
    installed: InstalledEmulator?,
    name: String,
    systems: String,
    tag: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    PixelCard(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon = installed?.icon
            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(40.dp))
            else Box(Modifier.size(40.dp).pixelPanel(Px.PanelHi, shadow = false), contentAlignment = Alignment.Center) {
                PixelIcon(PxIcon.Question, 20.dp, Px.Dim)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name.uppercase(), style = MaterialTheme.typography.titleMedium, color = Px.Ink)
                Text(systems, style = MaterialTheme.typography.bodySmall, color = Px.Dim)
            }
            tag()
        }
        content()
    }
}
