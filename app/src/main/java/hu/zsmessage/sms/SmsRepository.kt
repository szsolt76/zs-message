package hu.zsmessage.sms

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Conversation(
    val threadId: Long,
    val addresses: List<String>,
    val snippet: String,
    val date: Long,
    val unread: Int,
)

data class Message(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    /** Telephony.Sms.MESSAGE_TYPE_* (INBOX, SENT, OUTBOX, FAILED, QUEUED) */
    val box: Int,
    val read: Boolean,
    /** Telephony.Sms.STATUS_* (kézbesítési jelentés) */
    val status: Int = Telephony.Sms.STATUS_NONE,
    val isMms: Boolean = false,
    val hasAttachment: Boolean = false,
    /** MMS képek: content://mms/part/<id> URI-k */
    val images: List<String> = emptyList(),
) {
    val outgoing: Boolean get() = box != Telephony.Sms.MESSAGE_TYPE_INBOX
    val failed: Boolean get() = box == Telephony.Sms.MESSAGE_TYPE_FAILED
    val pending: Boolean get() = box == Telephony.Sms.MESSAGE_TYPE_OUTBOX || box == Telephony.Sms.MESSAGE_TYPE_QUEUED
    val delivered: Boolean get() = status == Telephony.Sms.STATUS_COMPLETE
}

/** Változásjelző: küldés, fogadás, állapotváltozás után nő → a felület újratölt. */
object SmsEvents {
    private val _tick = MutableStateFlow(0)
    val tick: StateFlow<Int> = _tick.asStateFlow()
    fun bump() { _tick.value++ }
}

object SmsRepository {

    private val CONVERSATIONS: Uri = Uri.parse("content://mms-sms/conversations?simple=true")
    private val CANONICAL: Uri = Uri.parse("content://mms-sms/canonical-addresses")

    private fun Context.canRead() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    /** Beszélgetések listája, legfrissebb elöl. */
    fun conversations(context: Context): List<Conversation> {
        if (!context.canRead()) return emptyList()
        val cr = context.contentResolver

        // kanonikus címek: id → telefonszám
        val addr = HashMap<Long, String>()
        runCatching {
            cr.query(CANONICAL, arrayOf("_id", "address"), null, null, null)?.use { c ->
                while (c.moveToNext()) addr[c.getLong(0)] = c.getString(1).orEmpty()
            }
        }

        // olvasatlanok szálanként (SMS + MMS)
        val unread = HashMap<Long, Int>()
        runCatching {
            cr.query(
                Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID),
                "${Telephony.Sms.READ}=0 AND ${Telephony.Sms.TYPE}=${Telephony.Sms.MESSAGE_TYPE_INBOX}", null, null,
            )?.use { c -> while (c.moveToNext()) unread.merge(c.getLong(0), 1, Int::plus) }
        }
        runCatching {
            cr.query(
                Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms.THREAD_ID),
                "${Telephony.Mms.READ}=0 AND ${Telephony.Mms.MESSAGE_BOX}=${Telephony.Mms.MESSAGE_BOX_INBOX}", null, null,
            )?.use { c -> while (c.moveToNext()) unread.merge(c.getLong(0), 1, Int::plus) }
        }

        val out = ArrayList<Conversation>()
        runCatching {
            cr.query(
                CONVERSATIONS,
                arrayOf("_id", "date", "snippet", "recipient_ids", "message_count"),
                null, null, "date DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    if (c.getInt(4) == 0) continue // üres szál
                    val id = c.getLong(0)
                    val recipients = c.getString(3).orEmpty().split(' ')
                        .mapNotNull { it.toLongOrNull()?.let { r -> addr[r] } }
                        .filter { it.isNotBlank() }
                    out += Conversation(
                        threadId = id,
                        addresses = recipients,
                        snippet = c.getString(2).orEmpty(),
                        date = c.getLong(1),
                        unread = unread[id] ?: 0,
                    )
                }
            }
        }
        return out
    }

    /** Egy beszélgetés üzenetei időrendben (legrégebbi elöl). */
    fun messages(context: Context, threadId: Long): List<Message> {
        if (!context.canRead()) return emptyList()
        val cr = context.contentResolver
        val out = ArrayList<Message>()
        cr.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(
                Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE,
                Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.STATUS,
            ),
            "${Telephony.Sms.THREAD_ID}=?", arrayOf(threadId.toString()), "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                out += Message(
                    id = c.getLong(0), threadId = threadId,
                    address = c.getString(1).orEmpty(), body = c.getString(2).orEmpty(),
                    date = c.getLong(3), box = c.getInt(4), read = c.getInt(5) == 1, status = c.getInt(6),
                )
            }
        }
        // MMS: csak megjelenítés (szöveg + „melléklet” jelzés)
        runCatching {
            cr.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.READ),
                "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.MESSAGE_TYPE}!=${0x82}", arrayOf(threadId.toString()), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    var text = ""
                    var attach = false
                    val images = ArrayList<String>()
                    cr.query(
                        Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"),
                        "mid=?", arrayOf(id.toString()), null,
                    )?.use { p ->
                        while (p.moveToNext()) {
                            val ct = p.getString(1).orEmpty()
                            when {
                                ct.startsWith("text/plain") -> text += p.getString(2).orEmpty()
                                ct.startsWith("image/") -> images += "content://mms/part/${p.getLong(0)}"
                                ct != "application/smil" -> attach = true
                            }
                        }
                    }
                    val box = c.getInt(2)
                    out += Message(
                        id = id, threadId = threadId, address = "",
                        body = text,
                        date = c.getLong(1) * 1000L, // MMS dátum másodpercben
                        box = when (box) {
                            Telephony.Mms.MESSAGE_BOX_INBOX -> Telephony.Sms.MESSAGE_TYPE_INBOX
                            Telephony.Mms.MESSAGE_BOX_OUTBOX -> Telephony.Sms.MESSAGE_TYPE_OUTBOX
                            Telephony.Mms.MESSAGE_BOX_FAILED -> Telephony.Sms.MESSAGE_TYPE_FAILED
                            else -> Telephony.Sms.MESSAGE_TYPE_SENT
                        },
                        read = c.getInt(3) == 1, isMms = true, hasAttachment = attach, images = images,
                    )
                }
            }
        }
        out.sortBy { it.date }
        return out
    }

    fun threadIdFor(context: Context, address: String): Long =
        Telephony.Threads.getOrCreateThreadId(context, address)

    fun markRead(context: Context, threadId: Long) {
        val values = ContentValues().apply { put("read", 1); put("seen", 1) }
        runCatching {
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI, values,
                "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.READ}=0", arrayOf(threadId.toString()),
            )
        }
        runCatching {
            context.contentResolver.update(
                Telephony.Mms.CONTENT_URI, values,
                "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.READ}=0", arrayOf(threadId.toString()),
            )
        }
        MessageNotifications.cancel(context, threadId)
        SmsEvents.bump()
    }

    fun markAllRead(context: Context) {
        val values = ContentValues().apply { put("read", 1); put("seen", 1) }
        runCatching { context.contentResolver.update(Telephony.Sms.CONTENT_URI, values, "${Telephony.Sms.READ}=0", null) }
        runCatching { context.contentResolver.update(Telephony.Mms.CONTENT_URI, values, "${Telephony.Mms.READ}=0", null) }
        MessageNotifications.cancelAll(context)
        SmsEvents.bump()
    }

    fun deleteThread(context: Context, threadId: Long) {
        runCatching {
            context.contentResolver.delete(
                ContentUris.withAppendedId(Telephony.Threads.CONTENT_URI, threadId), null, null,
            )
        }
        MessageNotifications.cancel(context, threadId)
        SmsEvents.bump()
    }

    fun deleteMessage(context: Context, m: Message) {
        val base = if (m.isMms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI
        runCatching { context.contentResolver.delete(ContentUris.withAppendedId(base, m.id), null, null) }
        SmsEvents.bump()
    }

    /** Beérkező SMS mentése a rendszer adatbázisába (alapértelmezett SMS-appként ez a mi feladatunk). */
    fun insertIncoming(context: Context, address: String, body: String, sentAt: Long, subId: Int?): Uri? {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, sentAt)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (subId != null && subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
        }
        return runCatching { context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values) }.getOrNull()
    }

    fun threadIdOf(context: Context, smsUri: Uri): Long? = runCatching {
        context.contentResolver.query(smsUri, arrayOf(Telephony.Sms.THREAD_ID), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
    }.getOrNull()

    /** Egy szál olvasatlan bejövő üzenetei (értesítéshez). */
    fun unreadIncoming(context: Context, threadId: Long, limit: Int = 8): List<Message> =
        messages(context, threadId).filter { !it.outgoing && !it.read }.takeLast(limit)
}
