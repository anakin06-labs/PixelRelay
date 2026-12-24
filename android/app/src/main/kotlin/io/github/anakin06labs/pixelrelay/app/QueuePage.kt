package io.github.anakin06labs.pixelrelay.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What the queue says of one game: where it stands, and whether that wants the user. */
internal fun wordsOf(item: QueueItem): String = when (item.how) {
    Going.FAILED -> (if (item.upload) "Not uploaded" else "Not downloaded") + (item.why?.let { ": $it" } ?: "")
    Going.MOVING -> (if (item.upload) "Uploading" else "Downloading") + " · ${item.percent}%"
    Going.CHECKING -> "Checking"
    Going.WAITING -> "Waiting"
    Going.LATER -> "When charging, on Wi-Fi"
}

/** Every game on its way, waiting, put off or failed, each with what can be done about it (R110). */
@Composable
fun QueueScreen(engine: Engine, back: () -> Unit) {
    val library by engine.library.flow.collectAsState()
    val entries = rememberEntries(engine)
    // The games put off are kept in a file, which nothing announces: it is read again after a press, and now and then.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3_000); tick++ } }
    val going by produceState<List<QueueItem>?>(null, library, tick) { value = withContext(Dispatchers.IO) { engine.library.going(library) } }
    val byKey = remember(entries) { entries.filter { it.game != null }.flatMap { one -> listOf(one.game!!.copy(local = null).key to one, one.key to one) }.toMap() }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        PageBar("Queue", back, note = going?.size?.takeIf { it > 0 }?.toString().orEmpty())
        val list = going ?: return@Column
        if (list.isEmpty()) Empty("QUEUE IS EMPTY")
        else LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list, key = { it.key }) { item ->
                Row(
                    Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 2.dp).pixelPanel(Px.Card).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp)) { byKey[item.key]?.let { FileArt(engine, it) } }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PixelIcon(if (item.upload) PxIcon.Upload else PxIcon.Download, 14.dp, Px.Dim)
                            Text(shortTitle(item.title), color = Px.Ink, fontFamily = BodyFont, fontSize = 22.sp, lineHeight = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            listOf(wordsOf(item), size(item.sizeBytes)).filter { it.isNotEmpty() }.joinToString(" · "),
                            color = if (item.how == Going.FAILED) Px.Need else Px.Dim, fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (item.how == Going.MOVING) PixelBar(item.percent / 100f, Modifier.fillMaxWidth())
                        if (item.how == Going.CHECKING) WorkingBar()
                    }
                    if (item.how == Going.FAILED) PixelButton("Retry", { engine.library.goNow(item.key); tick++ }, icon = PxIcon.Sync, compact = true)
                    if (item.how == Going.LATER) PixelButton("Start", { engine.library.goNow(item.key); tick++ }, primary = false, compact = true)
                    // The server has all of it and is taking it in: that can no longer be called back.
                    if (item.how != Going.CHECKING) PixelButton("Cancel", { engine.library.cancel(item.key); tick++ }, primary = false, compact = true)
                }
            }
        }
    }
}
