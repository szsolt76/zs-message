package hu.zsmessage.sms

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import hu.zsmessage.MainActivity
import hu.zsmessage.R
import hu.zsmessage.data.ContactsRepository
import hu.zsmessage.data.SettingsStore

object MessageNotifications {
    private const val CH_MESSAGES = "messages"
    private const val CH_STATUS = "status"
    private const val ID_MMS = 900_001
    private const val ID_FAILED = 900_002

    const val ACTION_REPLY = "hu.zsmessage.REPLY"
    const val ACTION_MARK_READ = "hu.zsmessage.MARK_READ"
    const val EXTRA_THREAD_ID = "thread_id"
    const val EXTRA_ADDRESS = "address"
    const val KEY_REPLY = "reply"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MESSAGES, "Üzenetek", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Új üzenetek"
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Küldési állapot", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun notifId(threadId: Long) = (threadId % Int.MAX_VALUE).toInt()

    fun openIntent(ctx: Context, threadId: Long, address: String): PendingIntent =
        PendingIntent.getActivity(
            ctx, notifId(threadId),
            Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_THREAD_ID, threadId)
                .putExtra(EXTRA_ADDRESS, address)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    @SuppressLint("MissingPermission")
    fun showIncoming(ctx: Context, threadId: Long, address: String) {
        ensureChannels(ctx)
        if (!canPost(ctx)) return
        val preview = SettingsStore.state.value.notificationPreview
        val who = ContactsRepository.lookup(ctx, address)
        val sender = Person.Builder().setName(who.name ?: address).setKey(address).build()
        val me = Person.Builder().setName("Én").build()
        val unread = SmsRepository.unreadIncoming(ctx, threadId)

        val style = NotificationCompat.MessagingStyle(me)
        if (preview) {
            unread.ifEmpty { listOf(null) }.forEach { m ->
                val body = m?.body?.takeIf { it.isNotBlank() } ?: if (m?.images?.isNotEmpty() == true) "📷 Kép" else "Új üzenet"
                style.addMessage(body, m?.date ?: System.currentTimeMillis(), sender)
            }
        } else {
            style.addMessage("Új üzenet", System.currentTimeMillis(), sender)
        }

        val replyIntent = PendingIntent.getBroadcast(
            ctx, notifId(threadId),
            Intent(ctx, NotificationActionReceiver::class.java).setAction(ACTION_REPLY)
                .putExtra(EXTRA_THREAD_ID, threadId).putExtra(EXTRA_ADDRESS, address),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val replyAction = NotificationCompat.Action.Builder(0, "Válasz", replyIntent)
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Üzenet").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setAllowGeneratedReplies(true)
            .build()
        val readIntent = PendingIntent.getBroadcast(
            ctx, notifId(threadId) + 1,
            Intent(ctx, NotificationActionReceiver::class.java).setAction(ACTION_MARK_READ)
                .putExtra(EXTRA_THREAD_ID, threadId).putExtra(EXTRA_ADDRESS, address),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val readAction = NotificationCompat.Action.Builder(0, "Olvasott", readIntent)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        val n = NotificationCompat.Builder(ctx, CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent(ctx, threadId, address))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setNumber(unread.size)
            .addAction(replyAction)
            .addAction(readAction)
            .build()
        NotificationManagerCompat.from(ctx).notify(notifId(threadId), n)
    }

    @SuppressLint("MissingPermission")
    fun showFailed(ctx: Context, smsUri: Uri) {
        ensureChannels(ctx)
        if (!canPost(ctx)) return
        val threadId = SmsRepository.threadIdOf(ctx, smsUri) ?: -1
        val n = NotificationCompat.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("Az üzenet elküldése sikertelen")
            .setContentText("Koppints az újraküldéshez")
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, threadId, ""))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_FAILED, n)
    }

    @SuppressLint("MissingPermission")
    fun showMmsFailed(ctx: Context, text: String) {
        ensureChannels(ctx)
        if (!canPost(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("Képes üzenet (MMS)")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(ID_MMS, n)
    }

    fun cancel(ctx: Context, threadId: Long) = NotificationManagerCompat.from(ctx).cancel(notifId(threadId))
    fun cancelAll(ctx: Context) = NotificationManagerCompat.from(ctx).cancelAll()
}
