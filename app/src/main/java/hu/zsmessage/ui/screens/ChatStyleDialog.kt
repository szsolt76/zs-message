package hu.zsmessage.ui.screens

import hu.zsmessage.ui.themedBackground
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.zsmessage.data.BubbleStyle
import hu.zsmessage.ui.SettingsSection
import hu.zsmessage.ui.SettingsSwitchRow

/**
 * Egy beszélgetés (névjegy) saját megjelenése: témák, buborékok, háttér.
 * [own] = null → a közös megjelenés érvényes.
 */
@Composable
fun ChatStyleDialog(
    name: String,
    imageKey: String,
    own: BubbleStyle?,
    global: BubbleStyle,
    onSet: (BubbleStyle?) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(onBack = onClose)
        Column(Modifier.fillMaxSize().themedBackground()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza", tint = MaterialTheme.colorScheme.onBackground)
                }
                Column(Modifier.weight(1f)) {
                    Text("Beszélgetés megjelenése", fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
                    Text(name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                SettingsSection("Egyedi megjelenés") {
                    SettingsSwitchRow(
                        "Egyedi megjelenés ehhez a beszélgetéshez",
                        if (own == null) "Most a közös megjelenést használja (Beállítások → Témák, Üzenetbuborékok)"
                        else "Csak ebben a beszélgetésben érvényes",
                        own != null,
                    ) { on -> onSet(if (on) global.copy(themeId = global.themeId) else null) }
                }
                if (own != null) {
                    Spacer(Modifier.height(8.dp))
                    MessageThemesContent(own) { onSet(it) }
                    BubbleEditor(own, imageTag = "c$imageKey") { onSet(it) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
