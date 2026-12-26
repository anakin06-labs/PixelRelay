package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** True when at least one emulator is picked. One that has not saved a game yet is found later, by looking again. */
fun anyEmulatorReady(engine: Engine): Boolean =
    Emulators.known.any { engine.chosen(it.id) }

/** A box, filled and ticked when its emulator is picked. */
@Composable
fun Pick(on: Boolean, some: Boolean = false) {
    Box(Modifier.size(30.dp).pixelPanel(if (on) Px.Accent else Px.Panel, shadow = false, corner = ChipCorner), contentAlignment = Alignment.Center) {
        if (on) PixelIcon(PxIcon.Check, 20.dp, Px.OnAccent)
        else if (some) Box(Modifier.size(12.dp).pixelPanel(Px.Ink, shadow = false, borderWidth = 0.dp))
    }
}

