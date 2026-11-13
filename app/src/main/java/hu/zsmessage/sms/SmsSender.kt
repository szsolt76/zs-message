package hu.zsmessage.sms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.widget.Toast
import hu.zsmessage.data.SettingsStore

object SmsSender {
    const val ACTION_SENT = "hu.zsmessage.SMS_SENT"
    const val ACTION_DELIVERED = "hu.zsmessage.SMS_DELIVERED"
    private const val EXTRA_LAST = "last"

    private fun smsManager(context: Context): SmsManager =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()

    /** SMS küldése: mentés a „Kimenő” mappába, majd küldés; az eredmény a [SmsStatusReceiver]-be érkezik. */
    fun send(context: Context, address: String, body: String): Boolean {
        val text = body.trim()
        if (address.isBlank() || text.isEmpty()) return false
        val threadId = runCatching { SmsRepository.threadIdFor(context, address) }.getOrNull()
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, text)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            if (threadId != null) put(Telephony.Sms.THREAD_ID, threadId)
        }
        val uri = runCatching { context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values) }.getOrNull()
        SmsEvents.bump()

        return runCatching {
            val sm = smsManager(context)
            val parts = sm.divideMessage(text)
            val base = (uri?.lastPathSegment?.toIntOrNull() ?: (System.currentTimeMillis() % 100000).toInt()) * 16
            val sent = ArrayList<PendingIntent>()
            val delivered = ArrayList<PendingIntent>()
            val wantReport = SettingsStore.state.value.deliveryReports
            parts.forEachIndexed { i, _ ->
                val last = i == parts.size - 1
                sent += PendingIntent.getBroadcast(
                    context, base + i,
                    Intent(context, SmsStatusReceiver::class.java).setAction(ACTION_SENT)
                        .setData(uri ?: Uri.EMPTY).putExtra(EXTRA_LAST, last),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                if (wantReport) {
                    delivered += PendingIntent.getBroadcast(
                        context, base + 8 + i,
                        Intent(context, SmsStatusReceiver::class.java).setAction(ACTION_DELIVERED)
                            .setData(uri ?: Uri.EMPTY).putExtra(EXTRA_LAST, last),
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                }
            }
            sm.sendMultipartTextMessage(address, null, parts, sent, if (wantReport) delivered else null)
            true
        }.getOrElse {
            uri?.let { u -> setBox(context, u, Telephony.Sms.MESSAGE_TYPE_FAILED) }
            Toast.makeText(context, "Küldés sikertelen: ${it.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    /** Sikertelen üzenet újraküldése: a régit töröljük, újként küldjük. */
    fun resend(context: Context, m: Message) {
        SmsRepository.deleteMessage(context, m)
        send(context, m.address, m.body)
    }

    internal fun setBox(context: Context, uri: Uri, box: Int) {
        runCatching {
            context.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.TYPE, box) }, null, null)
        }
        SmsEvents.bump()
    }
}

/** Küldési és kézbesítési visszajelzések. */
class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data?.takeIf { it != Uri.EMPTY } ?: return
        when (intent.action) {
            SmsSender.ACTION_SENT -> {
                if (resultCode == Activity.RESULT_OK) {
                    if (intent.getBooleanExtra("last", true)) SmsSender.setBox(context, uri, Telephony.Sms.MESSAGE_TYPE_SENT)
                } else {
                    SmsSender.setBox(context, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
                    MessageNotifications.showFailed(context, uri)
                }
            }
            SmsSender.ACTION_DELIVERED -> {
                val pdu = intent.getByteArrayExtra("pdu") ?: return
                val format = intent.getStringExtra("format")
                val status = runCatching { SmsMessage.createFromPdu(pdu, format).status }.getOrDefault(0)
                // GSM: 0 = kézbesítve; 32–63 átmeneti; 64+ hiba
                val value = when {
                    status == 0 -> Telephony.Sms.STATUS_COMPLETE
                    status >= 64 -> Telephony.Sms.STATUS_FAILED
                    else -> Telephony.Sms.STATUS_PENDING
                }
                runCatching {
                    context.contentResolver.update(uri, ContentValues().apply { put(Telephony.Sms.STATUS, value) }, null, null)
                }
                SmsEvents.bump()
            }
        }
    }
}
