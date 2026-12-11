package hu.zsmessage

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hu.zsmessage.data.SettingsStore
import hu.zsmessage.ui.FlowTheme
import hu.zsmessage.ui.ThemeSync

/** A másik Flow app témaváltása: ugyanazt a témát itt is beállítja. */
class ThemeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ThemeSync.ACTION) return
        val theme = FlowTheme.of(intent.getStringExtra(ThemeSync.EXTRA))
        SettingsStore.init(context.applicationContext)
        if (SettingsStore.state.value.flowTheme != theme.name) {
            SettingsStore.update { it.copy(flowTheme = theme.name) }
        }
    }
}
