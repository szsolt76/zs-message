package hu.zsmessage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

val SpamRed = Color(0xFFE24040)

/** Spam-jelölésű „profilkép”: halvány piros kör pajzzsal. */
@Composable
fun SpamAvatar(size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(SpamRed.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Shield, null, tint = SpamRed, modifier = Modifier.size(size * 0.5f)) }
}

/** Kis piros címke (pl. „Link”, „Tiltott előtag”). */
@Composable
fun SpamTag(text: String) {
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = SpamRed,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SpamRed.copy(alpha = 0.1f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/**
 * Szerkeszthető lista felugró ablakban (tiltott számok, tiltott előtagok, kulcsszavak):
 * új elem felvétele fent, törlés a sor végi X-szel.
 */
@Composable
fun EditableListDialog(
    title: String,
    subtitle: String?,
    items: List<String>,
    hint: String,
    numeric: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(vertical = 18.dp),
        ) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 24.dp))
            if (subtitle != null) {
                Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp))
            }
            Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(hint, maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Phone else KeyboardType.Text),
                    shape = RoundedCornerShape(20.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (input.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = input.isNotBlank()) { onAdd(input.trim()); input = "" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, "Hozzáadás", tint = if (input.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                if (items.isEmpty()) {
                    Text("A lista üres", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
                }
                items.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onRemove(item) }) {
                            Icon(Icons.Outlined.Close, "Törlés", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(end = 12.dp, top = 6.dp), horizontalArrangement = Arrangement.End) {
                Text(
                    "Kész", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Egyszerű menü felugró kártyán (pl. „Spamnek jelölés”, „Szám tiltása”). */
data class MenuItem(val label: String, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
fun MenuPopup(title: String?, items: List<MenuItem>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(vertical = 12.dp),
        ) {
            if (title != null) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
            items.forEach { m ->
                Text(
                    m.label, fontSize = 16.sp,
                    color = if (m.danger) SpamRed else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDismiss(); m.onClick() }
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }
        }
    }
}
