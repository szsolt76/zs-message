package hu.zsmessage.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.zsmessage.ui.LargeTitle
import hu.zsmessage.ui.MenuItem
import hu.zsmessage.ui.MenuPopup
import hu.zsmessage.ui.RowDivider
import hu.zsmessage.ui.SpamAvatar
import hu.zsmessage.ui.SpamRed
import hu.zsmessage.ui.SpamTag
import hu.zsmessage.ui.groupedCard
import hu.zsmessage.ui.surfaceCard

/**
 * „Spam és tiltott” mappa: a kiszűrt beszélgetések, mindegyiknél a kiszűrés oka.
 * Koppintás: megnyitás; hosszú nyomás: Nem spam / Feladó tiltása / Törlés.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SpamFolderScreen(
    conversations: List<ConversationUi>,
    reasons: Map<Long, List<String>>,
    onBack: () -> Unit,
    onOpen: (ConversationUi) -> Unit,
    onNotSpam: (ConversationUi) -> Unit,
    onBlock: (ConversationUi) -> Unit,
    onDelete: (ConversationUi) -> Unit,
    onDeleteAll: () -> Unit,
) {
    var menuFor by remember { mutableStateOf<ConversationUi?>(null) }
    var confirmAll by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza", tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            item { LargeTitle("Spam és tiltott", "Ezekről nem kapsz értesítést") }
            if (conversations.isEmpty()) {
                item {
                    Text(
                        "Nincs kiszűrt üzenet", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(40.dp),
                    )
                }
            }
            itemsIndexed(conversations, key = { _, c -> c.threadId }) { i, c ->
                Column(Modifier.animateItem().groupedCard(i, conversations.size)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(onClick = { onOpen(c) }, onLongClick = { menuFor = c })
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        SpamAvatar(46.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    c.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(shortTime(c.date), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                c.snippet.ifBlank { "Melléklet" }, fontSize = 13.sp, maxLines = 2, lineHeight = 17.sp,
                                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val tags = reasons[c.threadId].orEmpty()
                            if (tags.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    tags.forEach { SpamTag(it) }
                                }
                            }
                        }
                    }
                    if (i < conversations.size - 1) RowDivider()
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
        if (conversations.isNotEmpty()) {
            Row(
                Modifier
                    .padding(12.dp)
                    .fillMaxWidth()
                    .surfaceCard(28.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    "Mind törlése", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = SpamRed,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { confirmAll = true }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }

    menuFor?.let { c ->
        MenuPopup(
            title = c.title,
            items = listOf(
                MenuItem("Nem spam") { onNotSpam(c) },
                MenuItem("Feladó tiltása", danger = true) { onBlock(c) },
                MenuItem("Törlés", danger = true) { onDelete(c) },
            ),
            onDismiss = { menuFor = null },
        )
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Spam törlése") },
            text = { Text("Törlöd mind a(z) ${conversations.size} kiszűrt beszélgetést?") },
            confirmButton = { TextButton(onClick = { confirmAll = false; onDeleteAll() }) { Text("Törlés", color = SpamRed) } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Mégse") } },
        )
    }
}
