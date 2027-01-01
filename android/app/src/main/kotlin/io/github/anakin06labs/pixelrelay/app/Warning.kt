package io.github.anakin06labs.pixelrelay.app

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The warning (PR-SCREEN-4, PR-SCREEN-7): the one pop-up the app has. It comes up only before something that cannot be
 * undone, names what will go, and offers Cancel and the act. Cancel is highlighted first, and B is Cancel. Nothing else
 * ever covers a page.
 */

/**
 * What a warning says: its heading, what will go, and the one or two words of the act. One whose act takes nothing away for
 * good ([mild]) has no red button. One with no act only says something, and is closed.
 */
data class Warning(val heading: String, val text: String, val act: String, val mild: Boolean = false) {
    companion object {
        const val CANCEL = "Cancel"
        const val CLOSE = "Close"

        /** Asked on the gray card of an emulator that is not installed: where its saves are, as far as it is known. Nothing is deleted. */
        fun hide(name: String, left: Engine.Left = Engine.Left.SERVER): Warning = Warning("Hide $name?", when (left) {
            Engine.Left.DEVICE -> "Its saves stay on this device."
            Engine.Left.SERVER -> "Its saves stay on your server."
            else -> "Some of its saves may not be on your server. Nothing is deleted."
        } + " Installed again, it is back by itself.", "Hide", mild = true)
        /** Said where something of such an emulator is pressed: no way leads to a page of it. */
        fun notInstalled(name: String, left: Engine.Left): Warning = Warning("$name is not installed", when (left) {
            Engine.Left.GOING -> "Its last saves are not on your server yet. They go up by themselves."
            Engine.Left.SERVER -> "Its saves are on your server. They come back when it is installed again."
            Engine.Left.DEVICE -> "Its saves are on this device. It goes on with them when it is installed again."
            Engine.Left.PART -> "Some of its saves may not be on your server. What is on this device stays there."
        }, "", mild = true)

        /** Before a game is deleted from this device (PR-GAME-6): the game's name, its size, and what stays. */
        fun delete(title: String, bytes: Long): Warning = Warning(
            "Delete $title?",
            listOf("Are you sure you want to delete this from your storage?", size(bytes).let { if (it.isEmpty()) "" else "$it." }, "Its save stays, and the game can be downloaded again.").filter { it.isNotEmpty() }.joinToString(" "),
            "Delete",
        )
    }
}

/** The warning that is up, with what its act does. One at a time; none for most of the app's life. */
object Warnings {
    class Asked(val warning: Warning, val act: () -> Unit)

    var up by mutableStateOf<Asked?>(null)
        private set

    /** Brings [warning] up. Nothing happens before the player presses its act. */
    fun ask(warning: Warning, act: () -> Unit) { up = Asked(warning, act) }

    /** Cancel, or B: the warning closes, and nothing is done. */
    fun cancel() { up = null }

    /** The act: the warning closes, and what it warned of is done. */
    fun confirm() { val asked = up ?: return; up = null; asked.act() }
}

/**
 * The warning, drawn over the page by the frame: the page is dimmed, and the highlight cannot leave the warning.
 * A tap beside it does nothing: it is closed by Cancel, or by B.
 */
@Composable
fun WarningHost() {
    val asked = Warnings.up ?: return
    androidx.activity.compose.BackHandler { Warnings.cancel() }
    // While it is up, no button of the controller does what it does on the page under it.
    for (key in listOf(PadKey.LB, PadKey.RB, PadKey.X, PadKey.Y, PadKey.SELECT, PadKey.START)) OnPad(key) { }
    androidx.compose.runtime.CompositionLocalProvider(LocalHighlightPage provides asked) { Box(
        Modifier.fillMaxSize().drawBehind { drawRect(Color(0x8C000000)) }.pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 421.5.dp).fillMaxWidth(0.62f).pixelPanel(Px.Card, corner = Look.Card)
                .focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
                .semantics { contentDescription = asked.warning.heading }.padding(horizontal = 16.5.dp, vertical = 13.5.dp),
            verticalArrangement = Arrangement.spacedBy(7.5.dp),
        ) {
            Words(asked.warning.heading, Look.Title, bold = true)
            Words(asked.warning.text, Look.Line, color = Px.Dim)
            Row(Modifier.fillMaxWidth().padding(top = 4.5.dp), horizontalArrangement = Arrangement.spacedBy(7.5.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                // Cancel is what the highlight stands on as the warning comes up.
                // And what it comes back to when the controller is used again after a finger.
                val touched = androidx.compose.ui.platform.LocalInputModeManager.current.inputMode == androidx.compose.ui.input.InputMode.Touch
                PixelButton(if (asked.warning.act.isEmpty()) Warning.CLOSE else Warning.CANCEL, { Warnings.cancel() }, primary = false, autoFocus = asked to touched, key = PadKey.B)
                if (asked.warning.act.isEmpty()) Unit
                else if (asked.warning.mild) PixelButton(asked.warning.act, { Warnings.confirm() })
                else DangerButton(asked.warning.act) { Warnings.confirm() }
            }
        }
    } }
}

/** The act of a warning: the one red button of the app, for what cannot be undone. */
@Composable
private fun DangerButton(word: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        Modifier.defaultMinSize(minWidth = 50.dp, minHeight = 34.dp).highlight(focused, ChipCorner, onAccent = true).pixelPanel(Sign.NEEDS.tone.colors(dark = true).first, border = Color.Transparent, shadow = false, corner = ChipCorner)
            .semantics { contentDescription = word }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(word, color = Color.White, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Body, maxLines = 1) }
}
