package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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

/** What a row is about: the first words on it. */
@Composable
internal fun RowName(text: String, modifier: Modifier = Modifier, color: Color = Px.Ink) = Words(text, Look.Line, modifier, color, bold = true)

/** How the button of a row looks. The highlight is on the row, and pressing the row presses it. */
@Composable
internal fun RowButton(word: String, modifier: Modifier = Modifier) {
    Box(
        modifier.pixelPanel(Px.Card, border = Px.Border, shadow = false, corner = Look.Button).defaultMinSize(minWidth = 78.dp, minHeight = 30.dp).padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(word, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Body, maxLines = 1, softWrap = false) }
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
