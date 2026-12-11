package hu.zsmessage.ui.screens

import hu.zsmessage.ui.themedBackground
import hu.zsmessage.ui.searchField3d
import hu.zsmessage.ui.searchContainer
import hu.zsmessage.ui.raised
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Keyboard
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.zsmessage.data.Contact
import hu.zsmessage.data.foldText
import hu.zsmessage.data.normalizeNumber
import hu.zsmessage.data.numberKey
import hu.zsmessage.ui.Avatar
import hu.zsmessage.ui.RowDivider
import hu.zsmessage.ui.SectionLabel
import hu.zsmessage.ui.groupedCard
import hu.zsmessage.ui.theme.OneUi

/** Új üzenet: címzett kiválasztása névjegyből vagy telefonszám beírásával. */
@Composable
fun NewMessageScreen(
    contacts: List<Contact>,
    onBack: () -> Unit,
    onPick: (address: String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var numeric by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // (név, szám, névjegy) sorok
    val results = remember(query, contacts) {
        val q = foldText(query.trim())
        val digits = numberKey(query)
        contacts.flatMap { c -> c.numbers.map { n -> c to n } }.filter { (c, n) ->
            q.isEmpty() || foldText(c.name).contains(q) || (digits.length >= 2 && n.filter { it.isDigit() }.contains(digits))
        }.take(200)
    }
    val typedNumber = normalizeNumber(query).takeIf { it.count { ch -> ch.isDigit() } >= 3 && query.none { it.isLetter() } }

    Column(Modifier.fillMaxSize().themedBackground().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text("Új üzenet", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Címzett: név vagy telefonszám", maxLines = 1) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, "Törlés")
                    }
                },
                singleLine = true,
                shape = OneUi.CardShape,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (numeric) KeyboardType.Phone else KeyboardType.Text,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { typedNumber?.let(onPick) }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = searchContainer(MaterialTheme.colorScheme.surface),
                    unfocusedContainerColor = searchContainer(MaterialTheme.colorScheme.surface),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).searchField3d().focusRequester(focus),
            )
            IconButton(onClick = { numeric = !numeric }) {
                Icon(if (numeric) Icons.Outlined.Keyboard else Icons.Outlined.Dialpad,
                    if (numeric) "Betűk" else "Számok", tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            if (typedNumber != null) {
                item {
                    Column(Modifier.groupedCard(0, 1)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(typedNumber) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(null, typedNumber, 44.dp)
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("Küldés ide", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                Text(typedNumber, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
            if (results.isNotEmpty()) item { SectionLabel("Névjegyek") }
            itemsIndexed(results, key = { _, p -> "${p.first.id}_${p.second}" }) { i, (c, n) ->
                Column(Modifier.groupedCard(i, results.size)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(n) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(c.name, c.id.toString(), 44.dp, c.photoUri)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(c.name, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text(n, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (i < results.size - 1) RowDivider()
                }
            }
        }
    }
}
