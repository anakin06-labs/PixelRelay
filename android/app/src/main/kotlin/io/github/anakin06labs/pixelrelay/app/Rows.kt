package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/*
 * The one row (PR-SCREEN-6): Settings, an emulator's settings, the folder browser, Activity, setup and Unlock are pages of
 * rows, and every row is put together from these pieces.
 */

/** The card a row stands on, with the highlight round it while the controller is on it. */
@Composable
internal fun Modifier.rowCard(focused: Boolean, quiet: Boolean = false): Modifier =
    highlight(focused, Look.RowCorner).pixelPanel(if (quiet) Px.PanelLow else Px.Card, shadow = false, corner = Look.RowCorner)

/**
 * What pressing a row does. The highlight stands on every row; only one that does something is told as pressable, and one
 * with a switch, which is [on] or not, as a switch.
 */
@Composable
internal fun Modifier.rowPress(source: MutableInteractionSource, pressable: Boolean, press: () -> Unit, on: Boolean? = null): Modifier = this then when {
    on != null -> Modifier.toggleable(on, source, null, role = Role.Switch) { press() }
    pressable -> Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = press)
    else -> Modifier.focusable(interactionSource = source)
}

/** What a row is about: the first words on it. */
@Composable
internal fun RowName(text: String, modifier: Modifier = Modifier, color: Color = Px.Ink) = Words(text, Look.Line, modifier, color, bold = true)

/** How the button of a row looks. The highlight is on the row, and pressing the row presses it. */
@Composable
internal fun RowButton(word: String, modifier: Modifier = Modifier, red: Boolean = false, /** It is what comes next on its page: it has the accent. */ next: Boolean = false) {
    Box(
        modifier.pixelPanel(if (next) Px.Accent else Px.Card, border = if (next) Color.Transparent else Px.Border, shadow = false, corner = Look.Button).defaultMinSize(minWidth = 78.dp, minHeight = 30.dp).padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(word, color = if (next) Px.OnAccent else if (red) Px.Need else Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Body, maxLines = 1, softWrap = false) }
}

/** The switch of a row, as it stands: the knob is on the side it is switched to. */
@Composable
internal fun RowSwitch(on: Boolean) {
    val track = if (on) Px.Accent else Px.PanelHi
    val knob = if (on) Px.OnAccent else Px.Dim
    Box(Modifier.size(width = 36.dp, height = 20.dp).drawBehind {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
        drawCircle(knob, size.height / 2 - 2.5.dp.toPx(), Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
    })
}

/** One of the eight colors, in the middle of the place a finger needs; the thin rim shows a white one too, and the ring the chosen one. */
internal fun Modifier.swatch(color: Color, on: Boolean): Modifier = size(27.dp, 44.dp).drawBehind {
    val r = 10.5.dp.toPx()
    drawCircle(color, radius = r - if (on) 3.dp.toPx() else 0f)
    drawCircle(if (on) Px.Ink else Px.Border, radius = r - (if (on) 1.dp else Hairline / 2).toPx(), style = Stroke((if (on) 2.dp else Hairline).toPx()))
}

/** One of the choices that stand side by side in one control: the chosen one is filled. */
@Composable
internal fun Segment(word: String, on: Boolean, modifier: Modifier = Modifier) {
    Box(
        Modifier.widthIn(min = 57.dp).drawBehind { if (on) drawRoundRect(Px.Accent, cornerRadius = CornerRadius(size.height / 2)) }
            .semantics { contentDescription = word; selected = on }.then(modifier).padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(word, color = if (on) Px.OnAccent else Px.Dim, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Small, maxLines = 1) }
}

/** What the choices stand in. */
@Composable
internal fun Segments(content: @Composable RowScope.() -> Unit) = Row(Modifier.pixelPanel(Px.PanelHi, shadow = false, corner = PillCorner).padding(2.5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), content = content)
