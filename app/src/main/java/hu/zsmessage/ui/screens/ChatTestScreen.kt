package hu.zsmessage.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.zsmessage.data.BubbleShape
import hu.zsmessage.data.BubbleStyle
import hu.zsmessage.ui.BgKind
import hu.zsmessage.ui.ScreenBackground
import hu.zsmessage.ui.TAIL_WIDTH
import hu.zsmessage.ui.bubbleBrush
import hu.zsmessage.ui.bubbleColor
import hu.zsmessage.ui.bubbleShape
import hu.zsmessage.ui.bubbleTextColor
import hu.zsmessage.ui.convexIfDepth
import hu.zsmessage.ui.raised
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val REPLIES = listOf(
    "Rendben! 🙂", "Szuper, köszi!", "Mindjárt ott vagyok.", "Hívj, ha ráérsz.",
    "Ez nagyon jól néz ki!", "Oké, megbeszéltük.", "Haha 😄", "Holnap is jó?",
)

/**
 * Teszt-beszélgetés a beállított buborékokkal és háttérrel: írhatsz, küldhetsz,
 * és rövid idő múlva „válasz” is érkezik – semmi nem megy ki valójában.
 */
@Composable
fun ChatTestScreen(style: BubbleStyle, onClose: () -> Unit) {
    val messages = remember {
        mutableStateListOf(
            false to "Szia! Ez egy tesztbeszélgetés.",
            false to "Írj valamit, és nézd meg, hogyan néz ki!",
        )
    }
    var draft by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    var replyIndex by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex) }

    fun send() {
        val t = draft.trim()
        if (t.isEmpty()) return
        messages += true to t
        draft = ""
        scope.launch {
            delay(700); typing = true
            delay(1100); typing = false
            messages += false to REPLIES[replyIndex % REPLIES.size]
            replyIndex++
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onClose)
        val pageBg = MaterialTheme.colorScheme.background
        Box(Modifier.fillMaxSize().background(pageBg)) {
            if (style.bg.kind != BgKind.DEFAULT) ScreenBackground(style.bg, null, SolidColor(pageBg))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                // fejléc
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Bezárás", tint = MaterialTheme.colorScheme.onBackground) }
                    Column(Modifier.weight(1f)) {
                        Text("Minta Péter", fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
                        Text(if (typing) "ír…" else "Tesztbeszélgetés", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "TESZT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFA000),
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(messages) { i, (out, text) ->
                        val first = i == 0 || messages[i - 1].first != out
                        TestBubble(style, out, text, first)
                    }
                }
                // beviteli sor
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Üzenet") },
                        shape = RoundedCornerShape(26.dp),
                        maxLines = 4,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f).raised(26.dp, blur = 12.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    val primary = bubbleColor(style, true)
                    Box(
                        Modifier
                            .size(52.dp)
                            .raised(26.dp, primary)
                            .clip(CircleShape)
                            .background(bubbleBrush(style, true))
                            .convexIfDepth(3f)
                            .clickable { send() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Filled.Send, "Küldés", tint = bubbleTextColor(style, true), modifier = Modifier.size(22.dp)) }
                }
            }
        }
    }
}

@Composable
private fun TestBubble(style: BubbleStyle, out: Boolean, text: String, first: Boolean) {
    val shape = bubbleShape(style, out, first)
    val tail = style.shape == BubbleShape.TAIL
    val outline = style.shape == BubbleShape.OUTLINE && !out
    Box(Modifier.fillMaxWidth().padding(top = if (first) 6.dp else 0.dp), contentAlignment = if (out) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            text, color = bubbleTextColor(style, out), fontSize = 16.sp,
            modifier = Modifier
                .widthIn(max = 290.dp)
                .then(if (!outline) Modifier.raised(18.dp, if (out) bubbleColor(style, true) else null, blur = 9.dp, offsetY = 3.dp) else Modifier)
                .clip(shape)
                .background(bubbleBrush(style, out))
                .then(if (outline) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), shape) else Modifier)
                .then(if (!outline) Modifier.convexIfDepth(if (out) 2.5f else 1f) else Modifier)
                .padding(start = if (tail && !out) TAIL_WIDTH else 0.dp, end = if (tail && out) TAIL_WIDTH else 0.dp)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}
