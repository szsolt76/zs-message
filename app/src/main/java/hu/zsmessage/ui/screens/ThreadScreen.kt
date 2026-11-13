package hu.zsmessage.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.zsmessage.sms.Message
import hu.zsmessage.ui.Avatar
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** A buborék-lista elemei: dátumelválasztó vagy üzenet. */
private sealed interface Row2 {
    data class Day(val label: String) : Row2
    data class Msg(val m: Message, val firstInGroup: Boolean, val lastInGroup: Boolean) : Row2
}

private fun dayLabel(millis: Long): String {
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    val hu = Locale("hu")
    val sameYear = now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
    val diff = now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && diff == 0 -> "Ma"
        sameYear && diff == 1 -> "Tegnap"
        sameYear -> SimpleDateFormat("MMMM d., EEEE", hu).format(millis)
        else -> SimpleDateFormat("yyyy. MMMM d.", hu).format(millis)
    }
}

private val timeFmt = SimpleDateFormat("HH:mm", Locale("hu"))

/** SMS-szegmensek becslése (GSM 7 bit: 160/153, Unicode: 70/67 karakter). */
private fun segmentInfo(text: String): Pair<Int, Int> {
    val gsm = text.all { it.code < 128 && it != '`' }
    val single = if (gsm) 160 else 70
    val multi = if (gsm) 153 else 67
    val n = text.length
    val parts = if (n <= single) 1 else (n + multi - 1) / multi
    val left = if (n <= single) single - n else parts * multi - n
    return parts to left
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThreadScreen(
    title: String,
    address: String,
    photoUri: String?,
    messages: List<Message>,
    bubbleTextSp: Int,
    enterToSend: Boolean,
    showDelivery: Boolean,
    initialDraft: String = "",
    onBack: () -> Unit,
    onCall: (() -> Unit)?,
    onSend: (String) -> Unit,
    onCopy: (Message) -> Unit,
    onForward: (Message) -> Unit,
    onDelete: (Message) -> Unit,
    onRetry: (Message) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(initialDraft) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()

    // a legújabb elöl (reverseLayout), dátum-elválasztókkal és csoportosítással
    val rows = remember(messages) {
        val out = ArrayList<Row2>()
        messages.forEachIndexed { i, m ->
            val prev = messages.getOrNull(i - 1)
            val next = messages.getOrNull(i + 1)
            val newDay = prev == null || dayLabel(prev.date) != dayLabel(m.date)
            if (newDay) out += Row2.Day(dayLabel(m.date))
            val sameAsPrev = !newDay && prev != null && prev.outgoing == m.outgoing && m.date - prev.date < 5 * 60_000
            val sameAsNext = next != null && next.outgoing == m.outgoing && next.date - m.date < 5 * 60_000 &&
                dayLabel(next.date) == dayLabel(m.date)
            out += Row2.Msg(m, firstInGroup = !sameAsPrev, lastInGroup = !sameAsNext)
        }
        out.reversed()
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        // ---- fejléc ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza", tint = MaterialTheme.colorScheme.onBackground)
            }
            Avatar(title, address.ifBlank { title }, 40.dp, photoUri)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground)
                if (address.isNotBlank() && address != title) {
                    Text(address, fontSize = 13.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (onCall != null) {
                IconButton(onClick = onCall) {
                    Icon(Icons.Outlined.Call, "Hívás", tint = MaterialTheme.colorScheme.onBackground)
                }
            }
        }

        // ---- üzenetek ----
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            items(rows, key = { r ->
                when (r) {
                    is Row2.Day -> "d_${r.label}"
                    is Row2.Msg -> "${if (r.m.isMms) "mms" else "sms"}_${r.m.id}"
                }
            }) { r ->
                when (r) {
                    is Row2.Day -> Text(
                        r.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    )
                    is Row2.Msg -> Box {
                        Bubble(
                            r, bubbleTextSp, showDelivery,
                            Modifier.combinedClickable(
                                onClick = { if (r.m.failed) onRetry(r.m) },
                                onLongClick = { menuFor = r.m.id },
                            ),
                        )
                        DropdownMenu(expanded = menuFor == r.m.id, onDismissRequest = { menuFor = null }) {
                            DropdownMenuItem(text = { Text("Másolás") }, onClick = { menuFor = null; onCopy(r.m) })
                            DropdownMenuItem(text = { Text("Továbbítás") }, onClick = { menuFor = null; onForward(r.m) })
                            if (r.m.failed) DropdownMenuItem(text = { Text("Újraküldés") }, onClick = { menuFor = null; onRetry(r.m) })
                            DropdownMenuItem(text = { Text("Törlés") }, onClick = { menuFor = null; onDelete(r.m) })
                        }
                    }
                }
            }
        }

        // ---- beviteli sáv ----
        val (parts, left) = segmentInfo(draft)
        if (draft.length > 100) {
            Text(
                "$left • $parts SMS", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(end = 84.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val send = { if (draft.isNotBlank()) { onSend(draft); draft = "" } }
            TextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Üzenet") },
                maxLines = 6,
                shape = RoundedCornerShape(26.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = if (enterToSend) ImeAction.Send else ImeAction.Default,
                ),
                keyboardActions = KeyboardActions(onSend = { send() }),
                singleLine = false,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            val enabled = draft.isNotBlank()
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .then(if (enabled) Modifier.combinedClickable(onClick = { send() }) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send, "Küldés",
                    tint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun Bubble(r: Row2.Msg, textSp: Int, showDelivery: Boolean, modifier: Modifier) {
    val m = r.m
    val out = m.outgoing
    val big = 20.dp
    val small = 6.dp
    val shape = if (out) RoundedCornerShape(
        topStart = big, bottomStart = big,
        topEnd = if (r.firstInGroup) big else small,
        bottomEnd = if (r.lastInGroup) small else small,
    ) else RoundedCornerShape(
        topEnd = big, bottomEnd = big,
        topStart = if (r.firstInGroup) big else small,
        bottomStart = small,
    )
    val bg = when {
        m.failed -> Color(0xFFE53935).copy(alpha = 0.14f)
        out -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        m.failed -> MaterialTheme.colorScheme.onSurface
        out -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        Modifier.fillMaxWidth().padding(top = if (r.firstInGroup) 6.dp else 2.dp),
        horizontalAlignment = if (out) Alignment.End else Alignment.Start,
    ) {
        Column(
            modifier
                .widthIn(max = 290.dp)
                .clip(shape)
                .background(bg)
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            if (m.hasAttachment) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AttachFile, null, tint = fg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Melléklet (MMS)", color = fg, fontSize = (textSp - 2).sp)
                }
                if (m.body.isNotBlank()) Spacer(Modifier.height(4.dp))
            }
            if (m.body.isNotBlank()) {
                Text(m.body, color = fg, fontSize = textSp.sp, lineHeight = (textSp + 5).sp)
            }
        }
        if (r.lastInGroup || m.failed || m.pending) {
            Row(
                Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (m.failed) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = Color(0xFFE53935), modifier = Modifier.size(14.dp))
                    Text("Nem sikerült elküldeni – koppints az újraküldéshez", fontSize = 11.sp, color = Color(0xFFE53935))
                } else {
                    val status = when {
                        m.pending -> "Küldés…"
                        out && showDelivery && m.delivered -> "Kézbesítve · ${timeFmt.format(m.date)}"
                        else -> timeFmt.format(m.date)
                    }
                    Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
