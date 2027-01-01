package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.anakin06labs.pixelrelay.core.PairingStart
import kotlin.math.round

/** The words of the page that shows the code to approve (PR-SETUP-1.18). */
object ApprovalWords {
    const val HOW = "Sign in to RomM and approve"
    const val SCAN = "Scan with your phone"
    /** What a phone needs to reach an address inside the home network. */
    const val REACH = "Same Wi-Fi · VPN off"
    val WAITING = Strip("Waiting for approval", bar = true)
}

/**
 * The code to approve (PR-SETUP-1.18), with the two ways to approve it, which lead to the same address: scanned with a phone
 * that is signed in to RomM, or opened on this handheld with [open]. The highlight is on the button.
 */
@Composable
internal fun ApprovalCard(code: PairingStart, open: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pixelPanel(Px.Card, shadow = false, corner = Look.RowCorner).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(ServerStep.APPROVE, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = Look.Line, lineHeight = 17.sp)
            Text(code.userCode, color = Px.Accent, fontFamily = AppFont, fontWeight = FontWeight.Bold, fontSize = if (LocalTight.current) 21.sp else 27.sp, letterSpacing = 2.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(vertical = 3.dp))
            Text(ApprovalWords.HOW, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Body, lineHeight = 16.sp)
            // The outline of the highlight stands a little outside the button.
            FootButton(ServerStep.OPEN, open, Modifier.padding(start = 3.dp, top = 12.dp, bottom = 3.dp), focus = code.deviceCode)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QrCode(code.approvalUrl, 108.dp)
            Text(ApprovalWords.SCAN, color = Px.Ink, fontFamily = AppFont, fontWeight = FontWeight.SemiBold, fontSize = Look.Small, lineHeight = 16.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 5.dp))
            Text(ApprovalWords.REACH, color = Px.Dim, fontFamily = AppFont, fontSize = Look.Small, lineHeight = 15.sp, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * A QR code for [text], drawn by the app itself: nothing is sent anywhere to make it. Black on white with a white margin of
 * four of its squares in either theme, so that a phone reads it from the screen.
 */
@Composable
internal fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val squares = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 4)) }
    Canvas(modifier.size(size).semantics { contentDescription = "QR code" }) {
        drawRoundRect(Color.White, cornerRadius = CornerRadius(6.dp.toPx()))
        // Every edge lies on a whole pixel: no square is blurred, and there is no seam between two.
        fun edge(at: Int) = round(at * this.size.width / squares.width)
        for (y in 0 until squares.height) for (x in 0 until squares.width) if (squares[x, y]) drawRect(Color.Black, Offset(edge(x), edge(y)), Size(edge(x + 1) - edge(x), edge(y + 1) - edge(y)))
    }
}
