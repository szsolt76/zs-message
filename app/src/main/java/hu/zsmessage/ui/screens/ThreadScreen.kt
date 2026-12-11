package hu.zsmessage.ui.screens

import hu.zsmessage.ui.themedBackground
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.SolidColor
import hu.zsmessage.data.BubbleShape
import hu.zsmessage.ui.BgKind
import hu.zsmessage.ui.LocalBubbleStyle
import hu.zsmessage.ui.ScreenBackground
import hu.zsmessage.ui.TAIL_WIDTH
import hu.zsmessage.ui.bubbleBrush
import hu.zsmessage.ui.bubbleColor
import hu.zsmessage.ui.bubbleShape
import hu.zsmessage.ui.bubbleTextColor
import hu.zsmessage.ui.raised
import hu.zsmessage.ui.convexIfDepth
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import hu.zsmessage.sms.Message
import hu.zsmessage.ui.Avatar
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import hu.zsmessage.ui.LocalHazeState
import hu.zsmessage.ui.glass
import hu.zsmessage.ui.glassRim
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** A buborék-lista elemei: dátumelválasztó vagy üzenet. */
private sealed interface Row2 {
    data class Day(val label: String) : Row2
    data class Msg(val m: Message, val firstInGroup: Boolean, val lastInGroup: Boolean) : Row2
}

/** Üzenet egyedi kulcsa (SMS és MMS azonosítók külön számtérben vannak). */
fun Message.key(): String = (if (isMms) "mms_" else "sms_") + id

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
    attachments: List<String> = emptyList(),
    initialSelection: Set<String> = emptySet(),
    glass: Boolean = false,
    onBack: () -> Unit,
    onCall: (() -> Unit)?,
    onSend: (String) -> Unit,
    onAddAttachment: () -> Unit = {},
    onRemoveAttachment: (Int) -> Unit = {},
    onCopy: (List<Message>) -> Unit,
    onShare: (List<Message>) -> Unit = {},
    onForward: (Message) -> Unit,
    onDelete: (List<Message>) -> Unit,
    onRetry: (Message) -> Unit,
    onCustomize: (() -> Unit)? = null,
    /** Spam / tiltás menü (csak ismeretlen feladónál). */
    onSpam: (() -> Unit)? = null,
    /** Ha a beszélgetés a Spam mappában van: figyelmeztető sáv a fejléc alatt. */
    spamReasons: List<String> = emptyList(),
) {
    val clipboard = LocalClipboardManager.current
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialDraft, TextRange(initialDraft.length)))
    }
    var inputFocused by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(initialSelection) }
    var confirmDelete by remember { mutableStateOf(false) }
    var textSelectFor by remember { mutableStateOf<Message?>(null) }
    // az üzenetben megérintett telefonszám (másolás, hívás, megosztás)
    var numberMenu by remember { mutableStateOf<String?>(null) }
    var viewImage by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val selecting = selected.isNotEmpty()
    BackHandlerCompat(enabled = selecting) { selected = emptySet() }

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
    val selectedMessages = messages.filter { it.key() in selected }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }

    val chatStyle = LocalBubbleStyle.current
    val chatBg = chatStyle.bg.kind != BgKind.DEFAULT
    val pageBg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize()) {
    if (chatBg) ScreenBackground(chatStyle.bg, photoUri, SolidColor(pageBg))
    Column(Modifier.fillMaxSize().then(if (chatBg) Modifier else Modifier.background(pageBg)).imePadding()) {
        // ---- fejléc: normál vagy kijelölő mód ----
        if (selecting) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { selected = emptySet() }) {
                    Icon(Icons.Outlined.Close, "Kijelölés megszüntetése", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text("${selected.size} kijelölve", fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f))
                ToolIcon(Icons.Outlined.ContentCopy, "Másolás") { onCopy(selectedMessages); selected = emptySet() }
                if (selectedMessages.size == 1) {
                    val one = selectedMessages.first()
                    if (one.body.isNotBlank()) ToolIcon(Icons.Outlined.TextFields, "Szöveg kijelölése") { textSelectFor = one }
                    ToolIcon(Icons.AutoMirrored.Outlined.Forward, "Továbbítás") { onForward(one); selected = emptySet() }
                }
                ToolIcon(Icons.Outlined.Share, "Megosztás") { onShare(selectedMessages); selected = emptySet() }
                ToolIcon(Icons.Outlined.Delete, "Törlés") { confirmDelete = true }
            }
        } else {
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
                if (onSpam != null) {
                    IconButton(onClick = onSpam) {
                        Icon(Icons.Outlined.Shield, "Spam és tiltás",
                            tint = if (spamReasons.isNotEmpty()) hu.zsmessage.ui.SpamRed else MaterialTheme.colorScheme.onBackground)
                    }
                }
                // a beszélgetés saját megjelenése (névjegyenként)
                if (onCustomize != null) {
                    IconButton(onClick = onCustomize) {
                        Icon(Icons.Outlined.Palette, "Beszélgetés megjelenése", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
                if (onCall != null) {
                    IconButton(onClick = onCall) {
                        Icon(Icons.Outlined.Call, "Hívás", tint = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }
        if (spamReasons.isNotEmpty()) {
            Row(
                Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(hu.zsmessage.ui.SpamRed.copy(alpha = 0.1f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Shield, null, tint = hu.zsmessage.ui.SpamRed, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Gyanús üzenet: " + spamReasons.joinToString(", ").lowercase() + ". Ne nyiss meg benne linket, ne adj meg adatot.",
                    fontSize = 13.sp, color = hu.zsmessage.ui.SpamRed,
                )
            }
        }

        // ---- üzenetek: a beviteli sáv FÖLÖTTÜK lebeg, így üveg módban mögötte is az (elmosott) üzenetek látszanak ----
        val hazeState = remember { HazeState() }
        var bottomBarPx by remember { mutableIntStateOf(0) }
        val bottomBarDp = with(LocalDensity.current) { bottomBarPx.toDp() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(hazeState),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp + bottomBarDp),
        ) {
            items(rows, key = { r ->
                when (r) {
                    is Row2.Day -> "d_${r.label}"
                    is Row2.Msg -> r.m.key()
                }
            }) { r ->
                when (r) {
                    is Row2.Day -> Text(
                        r.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    )
                    is Row2.Msg -> {
                        val k = r.m.key()
                        val isSel = k in selected
                        Bubble(
                            r, bubbleTextSp, showDelivery, isSel, selecting,
                            onImageClick = { uri -> if (selecting) selected = toggle(selected, k) else viewImage = uri },
                            onNumber = { n -> if (selecting) selected = toggle(selected, k) else numberMenu = n },
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    when {
                                        selecting -> selected = toggle(selected, k)
                                        r.m.failed -> onRetry(r.m)
                                    }
                                },
                                onLongClick = { selected = toggle(selected, k) },
                            ),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalHazeState provides hazeState) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { bottomBarPx = it.height }
                .then(if (glass || chatBg) Modifier else Modifier.themedBackground()),
        ) {
        // ---- csatolt képek előnézete ----
        if (attachments.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 6.dp),
            ) {
                items(attachments.size) { i ->
                    Box {
                        AsyncImage(
                            model = attachments[i], contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)).clickable { onRemoveAttachment(i) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Outlined.Close, "Eltávolítás", tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
        }

        // ---- szerkesztő segédgombok (kivágás, másolás, beillesztés, mindet kijelöl) ----
        if (inputFocused) {
            val sel = draft.selection
            val hasText = draft.text.isNotEmpty()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .then(if (glass) Modifier.glass(RoundedCornerShape(18.dp)).padding(horizontal = 4.dp) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditChip(Icons.Outlined.ContentCut, "Kivágás", hasText) {
                    val r = if (sel.collapsed) TextRange(0, draft.text.length) else sel
                    clipboard.setText(AnnotatedString(draft.text.substring(r.min, r.max)))
                    draft = TextFieldValue(draft.text.removeRange(r.min, r.max), TextRange(r.min))
                }
                EditChip(Icons.Outlined.ContentCopy, "Másolás", hasText) {
                    val r = if (sel.collapsed) TextRange(0, draft.text.length) else sel
                    clipboard.setText(AnnotatedString(draft.text.substring(r.min, r.max)))
                }
                EditChip(Icons.Outlined.ContentPaste, "Beillesztés", true) {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotEmpty()) {
                        val t = draft.text.replaceRange(sel.min, sel.max, clip)
                        draft = TextFieldValue(t, TextRange(sel.min + clip.length))
                    }
                }
                EditChip(Icons.Outlined.SelectAll, "Mind", hasText) {
                    draft = draft.copy(selection = TextRange(0, draft.text.length))
                }
                Spacer(Modifier.weight(1f))
                val (parts, left) = segmentInfo(draft.text)
                if (draft.text.length > 100 && attachments.isEmpty()) {
                    Text("$left • $parts SMS", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (attachments.isNotEmpty()) {
                    Text("MMS", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // ---- beviteli sáv ----
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val canSend = draft.text.isNotBlank() || attachments.isNotEmpty()
            val send = {
                if (canSend) {
                    onSend(draft.text)
                    draft = TextFieldValue("")
                }
            }
            if (glass) {
                Box(
                    Modifier.padding(start = 4.dp, end = 6.dp, bottom = 2.dp).size(48.dp)
                        .glass(CircleShape).clickable(onClick = onAddAttachment),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.AddPhotoAlternate, "Kép csatolása", tint = MaterialTheme.colorScheme.primary) }
            } else {
                IconButton(onClick = onAddAttachment, modifier = Modifier.padding(bottom = 4.dp)) {
                    Icon(Icons.Outlined.AddPhotoAlternate, "Kép csatolása", tint = MaterialTheme.colorScheme.primary)
                }
            }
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
                    focusedContainerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f)
                    .then(if (glass) Modifier.glass(RoundedCornerShape(26.dp)) else Modifier.raised(26.dp, blur = 12.dp))
                    .onFocusChanged { inputFocused = it.isFocused },
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(52.dp)
                    .then(
                        when {
                            glass && canSend -> Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).glassRim(CircleShape)
                            glass -> Modifier.glass(CircleShape)
                            else -> Modifier
                                .raised(26.dp, if (canSend) MaterialTheme.colorScheme.primary else null)
                                .clip(CircleShape)
                                .background(if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .convexIfDepth(3f)
                        }
                    )
                    .then(if (canSend) Modifier.clickable { send() } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send, "Küldés",
                    tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        }
        }
        }
    }
    }

    // ---- párbeszédek ----
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (selected.size == 1) "Üzenet törlése" else "${selected.size} üzenet törlése") },
            text = { Text("A kijelölt üzenetek véglegesen törlődnek.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(selectedMessages); selected = emptySet()
                }) { Text("Törlés", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Mégse") } },
        )
    }
    numberMenu?.let { n ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        hu.zsmessage.ui.MenuPopup(
            title = n,
            items = listOf(
                hu.zsmessage.ui.MenuItem("Szám másolása") {
                    clipboard.setText(AnnotatedString(n))
                    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(ctx, "Szám másolva", android.widget.Toast.LENGTH_SHORT).show()
                },
                hu.zsmessage.ui.MenuItem("Hívás") {
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", n, null))) }
                },
                hu.zsmessage.ui.MenuItem("Üzenet erre a számra") {
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(n))).setPackage(ctx.packageName)) }
                },
                hu.zsmessage.ui.MenuItem("Megosztás") {
                    runCatching {
                        ctx.startActivity(android.content.Intent.createChooser(
                            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, n),
                            "Telefonszám megosztása"))
                    }
                },
                hu.zsmessage.ui.MenuItem("Mentés névjegyként") {
                    runCatching {
                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI)
                            .putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, n))
                    }
                },
            ),
            onDismiss = { numberMenu = null },
        )
    }
    textSelectFor?.let { m ->
        AlertDialog(
            onDismissRequest = { textSelectFor = null },
            title = { Text("Szöveg kijelölése") },
            text = {
                Column {
                    Text("Nyomd hosszan a szöveget, és húzd a jelölőket a kívánt részig.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    SelectionContainer { Text(m.body, fontSize = bubbleTextSp.sp, lineHeight = (bubbleTextSp + 6).sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(m.body)); textSelectFor = null; selected = emptySet()
                }) { Text("Mind másolása") }
            },
            dismissButton = { TextButton(onClick = { textSelectFor = null }) { Text("Kész") } },
        )
    }
    viewImage?.let { uri ->
        Dialog(onDismissRequest = { viewImage = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(
                Modifier.fillMaxSize().background(Color.Black).clickable { viewImage = null },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

private fun toggle(set: Set<String>, k: String) = if (k in set) set - k else set + k

@Composable
private fun BackHandlerCompat(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
private fun ToolIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = MaterialTheme.colorScheme.onBackground) }
}

@Composable
private fun EditChip(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.35f
    Row(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.primary.copy(alpha = alpha), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
    }
}

@Composable
private fun Bubble(
    r: Row2.Msg,
    textSp: Int,
    showDelivery: Boolean,
    isSelected: Boolean,
    selecting: Boolean,
    onImageClick: (String) -> Unit,
    onNumber: (String) -> Unit = {},
    modifier: Modifier,
) {
    val m = r.m
    val out = m.outgoing
    // forma és szín a buborék-beállítások (vagy a téma) szerint
    val bs = LocalBubbleStyle.current
    val shape = bubbleShape(bs, out, r.firstInGroup)
    val bg = if (m.failed) Color(0xFFE53935).copy(alpha = 0.14f) else bubbleColor(bs, out)
    val brush = if (m.failed) SolidColor(bg) else bubbleBrush(bs, out)
    val fg = if (m.failed) MaterialTheme.colorScheme.onSurface else bubbleTextColor(bs, out)
    val tail = bs.shape == BubbleShape.TAIL
    val outline = bs.shape == BubbleShape.OUTLINE && !out && !m.failed
    Row(
        Modifier
            .fillMaxWidth()
            // a kijelölés háttere lekerekített, de NEM vágja a buborékot (különben a sarkai és az árnyéka levágódik)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                RoundedCornerShape(14.dp),
            )
            .padding(top = if (r.firstInGroup) 6.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Icon(
                Icons.Filled.CheckCircle, null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(start = 2.dp, end = 6.dp).size(22.dp),
            )
        }
        Column(Modifier.weight(1f), horizontalAlignment = if (out) Alignment.End else Alignment.Start) {
            Column(
                modifier
                    .widthIn(max = 290.dp)
                    // 3D: a buborék lebeg (kimenő: színes árnyék) és domború
                    .then(if (!m.failed && !outline) Modifier.raised(18.dp, if (out) bg else null, blur = 9.dp, offsetY = 3.dp) else Modifier)
                    .clip(shape)
                    .background(brush)
                    .then(if (outline) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), shape) else Modifier)
                    .then(if (!outline) Modifier.convexIfDepth(if (out) 2.5f else 1f) else Modifier)
                    .padding(start = if (tail && !out) TAIL_WIDTH else 0.dp, end = if (tail && out) TAIL_WIDTH else 0.dp)
                    .padding(
                        horizontal = if (m.images.isNotEmpty() && m.body.isBlank()) 4.dp else 14.dp,
                        vertical = if (m.images.isNotEmpty() && m.body.isBlank()) 4.dp else 9.dp,
                    )
            ) {
                m.images.forEach { uri ->
                    AsyncImage(
                        model = uri, contentDescription = "Kép", contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .heightIn(min = 120.dp, max = 320.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onImageClick(uri) },
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (m.hasAttachment && m.images.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.AttachFile, null, tint = fg, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Melléklet (MMS)", color = fg, fontSize = (textSp - 2).sp)
                    }
                    if (m.body.isNotBlank()) Spacer(Modifier.height(4.dp))
                }
                if (m.body.isNotBlank()) {
                    // a telefonszámok aláhúzva, koppintásra menü (másolás, hívás, megosztás…)
                    val onNum by androidx.compose.runtime.rememberUpdatedState(onNumber)
                    val body = remember(m.body, fg) { withPhoneLinks(m.body, fg) { n -> onNum(n) } }
                    Text(
                        body, color = fg, fontSize = textSp.sp, lineHeight = (textSp + 5).sp,
                        modifier = if (m.images.isNotEmpty()) Modifier.padding(horizontal = 10.dp, vertical = 4.dp) else Modifier,
                    )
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
                        Text(
                            (if (m.isMms) "MMS · " else "") + status,
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}


/** Telefonszám-jelöltek: +36 30 123 4567, 06-30/123-4567, 06301234567, (06 1) 234 5678 … */
private val PHONE_IN_TEXT = Regex("""(?<![\w+])\+?\(?\d[\d \-/()]{5,}\d(?![\w])""")

/** A szövegben talált telefonszámokat kattintható, aláhúzott hivatkozássá alakítja. */
internal fun withPhoneLinks(text: String, color: Color, onNumber: (String) -> Unit): AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        PHONE_IN_TEXT.findAll(text).forEach { m ->
            val raw = m.value.trim()
            val digits = raw.count { it.isDigit() }
            if (digits !in 7..15) return@forEach
            val start = m.range.first + (m.value.length - m.value.trimStart().length)
            val end = start + raw.length
            addLink(
                androidx.compose.ui.text.LinkAnnotation.Clickable(
                    tag = "phone",
                    styles = androidx.compose.ui.text.TextLinkStyles(
                        androidx.compose.ui.text.SpanStyle(color = color, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                    ),
                ) { onNumber(raw) },
                start, end,
            )
        }
    }
