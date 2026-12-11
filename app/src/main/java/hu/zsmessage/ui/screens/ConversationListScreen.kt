package hu.zsmessage.ui.screens

import hu.zsmessage.ui.themedBackground
import hu.zsmessage.ui.searchField3d
import hu.zsmessage.ui.searchContainer
import hu.zsmessage.ui.convexIfDepth
import hu.zsmessage.ui.LocalDepth
import hu.zsmessage.ui.raised
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.zsmessage.data.ComposeButtonStyle
import hu.zsmessage.data.foldText
import hu.zsmessage.data.numberKey
import hu.zsmessage.ui.Avatar
import hu.zsmessage.ui.LocalHazeState
import hu.zsmessage.ui.glass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.CompositionLocalProvider
import hu.zsmessage.ui.LargeTitle
import hu.zsmessage.ui.RowDivider
import hu.zsmessage.ui.SwipeActions
import hu.zsmessage.ui.groupedCard
import hu.zsmessage.ui.theme.OneUi
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** A listában megjelenő beszélgetés (névvel, képpel feloldva). */
data class ConversationUi(
    val threadId: Long,
    val address: String,
    val title: String,
    val photoUri: String?,
    val snippet: String,
    val date: Long,
    val unread: Int,
    val isGroup: Boolean = false,
)

/** One UI-szerű időbélyeg: ma → óra:perc, idén → hónap nap, régebben → év. */
fun shortTime(millis: Long): String {
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    val hu = Locale("hu")
    return when {
        now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR) ->
            SimpleDateFormat("HH:mm", hu).format(millis)
        now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR) == 1 -> "Tegnap"
        now.get(Calendar.YEAR) == c.get(Calendar.YEAR) -> SimpleDateFormat("MMM d.", hu).format(millis)
        else -> SimpleDateFormat("yyyy. MM. dd.", hu).format(millis)
    }
}

private enum class ListFilter(val label: String) { ALL("Összes"), UNREAD("Olvasatlan") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationListScreen(
    conversations: List<ConversationUi>,
    swipeEnabled: Boolean,
    onOpen: (ConversationUi) -> Unit,
    onCall: (ConversationUi) -> Unit,
    onDelete: (ConversationUi) -> Unit,
    onMarkRead: (ConversationUi) -> Unit,
    onMarkAllRead: () -> Unit,
    onCompose: () -> Unit,
    onSettings: () -> Unit,
    composeStyle: ComposeButtonStyle = ComposeButtonStyle.DEFAULT,
    spamCount: Int = 0,
    onOpenSpam: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(ListFilter.ALL.name) }
    val filter = ListFilter.valueOf(filterName)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<ConversationUi?>(null) }
    var longPressed by remember { mutableStateOf<Long?>(null) }

    val totalUnread = conversations.sumOf { it.unread }
    val shown = remember(conversations, query, filter) {
        val q = foldText(query.trim())
        val digits = numberKey(query)
        conversations.filter { c ->
            (filter == ListFilter.ALL || c.unread > 0) && (
                q.isEmpty() || foldText(c.title).contains(q) || foldText(c.snippet).contains(q) ||
                    (digits.length >= 3 && numberKey(c.address).contains(digits))
                )
        }
    }

    val hazeState = remember { HazeState() }
    Box(Modifier.fillMaxSize().themedBackground()) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(hazeState),
            contentPadding = PaddingValues(bottom = 110.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth().height(48.dp)) {
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, "Továbbiak", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        hu.zsmessage.ui.FlowMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            glass = composeStyle == ComposeButtonStyle.GLASS,
                        ) {
                            if (totalUnread > 0) {
                                hu.zsmessage.ui.FlowMenuItem("Mind olvasott") { menuOpen = false; onMarkAllRead() }
                            }
                            hu.zsmessage.ui.FlowMenuItem("Beállítások") { menuOpen = false; onSettings() }
                        }
                    }
                }
            }
            item {
                LargeTitle("Üzenetek", if (totalUnread > 0) "$totalUnread olvasatlan üzenet" else null)
            }
            item {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Keresés", maxLines = 1) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Törlés") }
                    },
                    singleLine = true,
                    shape = OneUi.CardShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = searchContainer(MaterialTheme.colorScheme.surface),
                        unfocusedContainerColor = searchContainer(MaterialTheme.colorScheme.surface),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).searchField3d(),
                )
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(ListFilter.entries.size) { i ->
                        val f = ListFilter.entries[i]
                        Pill(f.label, filter == f, if (f == ListFilter.UNREAD && totalUnread > 0) totalUnread else null) {
                            filterName = f.name
                        }
                    }
                }
            }
            if (spamCount > 0 && query.isBlank()) {
                item(key = "spam_folder") {
                    Row(
                        Modifier
                            .animateItem()
                            .padding(bottom = 8.dp)
                            .fillMaxWidth()
                            .groupedCard(0, 1)
                            .clickable(onClick = onOpenSpam)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        hu.zsmessage.ui.SpamAvatar(40.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Spam és tiltott", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                            Text("$spamCount kiszűrt beszélgetés · nincs értesítés", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(spamCount.toString(), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = hu.zsmessage.ui.SpamRed)
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (conversations.isEmpty()) "Még nincsenek üzenetek" else "Nincs találat",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(40.dp),
                    )
                }
            }
            itemsIndexed(shown, key = { _, c -> c.threadId }) { i, c ->
                Column(Modifier.animateItem().groupedCard(i, shown.size)) {
                    SwipeActions(
                        enabled = swipeEnabled && !c.isGroup,
                        onCall = { onCall(c) },
                        onMessage = { confirmDelete = c },
                        leftLabel = "Törlés",
                        leftIcon = Icons.Filled.Delete,
                        leftColor = Color(0xFFE53935),
                    ) {
                        Box {
                            ConversationRow(
                                c,
                                Modifier.combinedClickable(
                                    onClick = { onOpen(c) },
                                    onLongClick = { longPressed = c.threadId },
                                ),
                            )
                            DropdownMenu(expanded = longPressed == c.threadId, onDismissRequest = { longPressed = null }) {
                                if (c.unread > 0) DropdownMenuItem(text = { Text("Olvasottnak jelöl") }, onClick = { longPressed = null; onMarkRead(c) })
                                if (!c.isGroup) DropdownMenuItem(text = { Text("Hívás") }, onClick = { longPressed = null; onCall(c) })
                                DropdownMenuItem(text = { Text("Törlés") }, onClick = { longPressed = null; confirmDelete = c })
                            }
                        }
                    }
                    if (i < shown.size - 1) RowDivider()
                }
            }
        }

        CompositionLocalProvider(LocalHazeState provides hazeState) {
        ComposeButton(composeStyle, onCompose, Modifier.align(
            if (composeStyle == ComposeButtonStyle.DEFAULT) Alignment.BottomEnd else Alignment.BottomCenter
        ))
        }
    }

    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Beszélgetés törlése") },
            text = { Text("Törlöd a teljes beszélgetést ezzel: ${c.title}?") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; onDelete(c) }) { Text("Törlés", color = Color(0xFFE53935)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Mégse") } },
        )
    }
}

@Composable
private fun ConversationRow(c: ConversationUi, modifier: Modifier) {
    val unread = c.unread > 0
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(c.title, c.address.ifBlank { c.title }, 50.dp, c.photoUri)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.title, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (unread) FontWeight.Medium else FontWeight.Light,
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    shortTime(c.date), fontSize = 12.sp,
                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.snippet.ifBlank { "Melléklet" }, fontSize = 14.sp, maxLines = 2, lineHeight = 18.sp,
                    overflow = TextOverflow.Ellipsis,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(c.unread.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
}

@Composable
private fun Pill(label: String, selected: Boolean, badge: Int?, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .raised(20.dp, if (selected) bg else null, blur = 8.dp, offsetY = 3.dp)
            .clip(CircleShape)
            .background(bg)
            .convexIfDepth(if (selected) 2f else 1f)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = fg, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Normal else FontWeight.Light)
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) { Text(badge.toString(), color = Color.White, fontSize = 11.sp) }
        }
    }
}

/** „Új üzenet” gomb a beállított stílusban. */
@Composable
private fun ComposeButton(style: ComposeButtonStyle, onClick: () -> Unit, modifier: Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    if (style == ComposeButtonStyle.DEFAULT) {
        // Eredeti: kerek, színes gomb a jobb alsó sarokban
        Box(
            modifier
                .padding(end = 22.dp, bottom = 26.dp)
                .size(60.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(primary)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Edit, "Új üzenet", tint = Color.White, modifier = Modifier.size(26.dp)) }
        return
    }
    if (style == ComposeButtonStyle.GLASS) {
        // Üveg (Liquid Glass): a lista elmosva látszik mögötte, ikon + szöveg kiemelőszínnel
        Row(
            modifier
                .padding(bottom = 16.dp)
                .glass(CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Edit, "Új üzenet", tint = primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Új üzenet", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Normal)
        }
        return
    }
    val colored = style == ComposeButtonStyle.FLOAT_ICON_COLOR || style == ComposeButtonStyle.FLOAT_ICON_TEXT_COLOR
    val withText = style == ComposeButtonStyle.FLOAT_ICON_TEXT || style == ComposeButtonStyle.FLOAT_ICON_TEXT_COLOR
    val fg = if (colored) Color.White else primary
    // Lebegő, áttetsző „pirula” (a FlowPhone lebegő sávjának mintájára)
    Box(
        modifier
            .padding(bottom = 16.dp)
            .raised(30.dp, blur = 14.dp, offsetY = 6.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (LocalDepth.current) 0.96f else 0.78f))
            .convexIfDepth()
            .border(0.7.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f), CircleShape)
            .padding(5.dp),
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(if (colored) primary else Color.Transparent)
                .then(if (colored) Modifier.convexIfDepth(2.5f) else Modifier)
                .clickable(onClick = onClick)
                .padding(horizontal = if (withText) 22.dp else 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Edit, "Új üzenet", tint = fg, modifier = Modifier.size(if (withText) 20.dp else 24.dp))
            if (withText) {
                Spacer(Modifier.width(10.dp))
                Text("Új üzenet", color = fg, fontSize = 15.sp, fontWeight = FontWeight.Normal)
            }
        }
    }
}
