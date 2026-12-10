package hu.zsmessage.sms

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.core.app.RemoteInput
import hu.zsmessage.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Bejövő SMS (csak az alapértelmezett SMS-app kapja meg: SMS_DELIVER). */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1)
        val pending = goAsync()
        receiverScope.launch {
            try {
                SettingsStore.init(context)
                // több részből álló üzenet összefűzése feladónként
                parts.filterNotNull().groupBy { it.displayOriginatingAddress.orEmpty() }.forEach { (address, msgs) ->
                    val body = msgs.joinToString("") { it.displayMessageBody.orEmpty() }
                    val sentAt = msgs.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
                    val uri = SmsRepository.insertIncoming(context, address, body, sentAt, subId) ?: return@forEach
                    val threadId = SmsRepository.threadIdOf(context, uri) ?: return@forEach
                    // spamszűrés: a gyanús üzenet a Spam mappába kerül, értesítés nélkül
                    val reasons = hu.zsmessage.data.SpamFilter.check(context, SettingsStore.state.value, address, body)
                    if (reasons.isNotEmpty()) hu.zsmessage.data.SpamFilter.mark(context, threadId, reasons)
                    if (reasons.isEmpty() && !hu.zsmessage.data.SpamFilter.isSpam(threadId)) {
                        MessageNotifications.showIncoming(context, threadId, address)
                    }
                }
                SmsEvents.bump()
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * MMS értesítés (WAP push): a PDU-ból kiolvassuk a letöltési címet, és elindítjuk a letöltést.
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pdu = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, intent.getIntExtra("subscription", -1))
        val pending = goAsync()
        receiverScope.launch {
            try {
                SettingsStore.init(context)
                hu.zsmessage.mms.MmsTransport.onWapPush(context, pdu, subId)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Értesítésből: válasz, olvasottnak jelölés. */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(MessageNotifications.EXTRA_THREAD_ID, -1)
        val address = intent.getStringExtra(MessageNotifications.EXTRA_ADDRESS).orEmpty()
        val pending = goAsync()
        receiverScope.launch {
            try {
                SettingsStore.init(context)
                when (intent.action) {
                    MessageNotifications.ACTION_REPLY -> {
                        val text = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(MessageNotifications.KEY_REPLY)?.toString().orEmpty()
                        if (text.isNotBlank() && address.isNotBlank()) {
                            launchMain { SmsSender.send(context, address, text) }
                            if (threadId >= 0) SmsRepository.markRead(context, threadId)
                        }
                    }
                    MessageNotifications.ACTION_MARK_READ -> if (threadId >= 0) SmsRepository.markRead(context, threadId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun launchMain(block: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).post(block)
    }
}

/** „Válasz üzenettel” – pl. bejövő hívás elutasításakor a rendszer ezen keresztül küld SMS-t. */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "android.intent.action.RESPOND_VIA_MESSAGE") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val address = intent.data?.schemeSpecificPart.orEmpty().substringBefore('?')
            if (text.isNotBlank() && address.isNotBlank()) {
                SettingsStore.init(this)
                address.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                    SmsSender.send(this, it, text)
                }
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
