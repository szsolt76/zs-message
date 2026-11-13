package hu.zsmessage.mms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.widget.Toast
import androidx.core.content.FileProvider
import hu.zsmessage.sms.MessageNotifications
import hu.zsmessage.sms.SmsEvents
import hu.zsmessage.sms.SmsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

private val mmsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** MMS küldés, letöltés és tárolás a rendszer üzenet-adatbázisában (content://mms). */
object MmsTransport {
    const val ACTION_MMS_SENT = "hu.zsmessage.MMS_SENT"
    const val ACTION_MMS_DOWNLOADED = "hu.zsmessage.MMS_DOWNLOADED"
    private const val EXTRA_FILE = "file"
    private const val EXTRA_MMS_ID = "mms_id"
    private const val EXTRA_TX = "tx"
    private const val EXTRA_LOCATION = "location"
    private const val EXTRA_SUB = "sub"

    private const val ADDR_FROM = 137
    private const val ADDR_TO = 151
    private const val MAX_IMAGE_BYTES = 280_000

    private fun dir(ctx: Context) = File(ctx.cacheDir, "mms").apply { mkdirs() }
    private fun authority(ctx: Context) = "${ctx.packageName}.mmsfiles"
    private fun fileUri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, authority(ctx), f)

    private fun smsManager(ctx: Context, subId: Int): SmsManager {
        val base = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java)
        else @Suppress("DEPRECATION") SmsManager.getDefault()
        return if (subId >= 0) {
            if (Build.VERSION.SDK_INT >= 31) base.createForSubscriptionId(subId)
            else @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subId)
        } else base
    }

    /** A telefon szolgáltatásának hozzáférés a PDU-fájlhoz (biztonsági tartalék). */
    private fun grantToPhone(ctx: Context, uri: Uri) {
        listOf("com.android.phone", "com.android.mms.service").forEach {
            runCatching {
                ctx.grantUriPermission(it, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
        }
    }

    // ======================= Fogadás =======================

    /** WAP push értesítésből letöltés indítása. */
    fun onWapPush(ctx: Context, pdu: ByteArray, subId: Int) {
        val n = MmsPdu.parseNotification(pdu) ?: return
        if (n.messageType != MmsPdu.TYPE_NOTIFICATION_IND || n.contentLocation.isNullOrBlank()) return
        download(ctx, n.contentLocation, n.transactionId.orEmpty(), subId)
    }

    fun download(ctx: Context, location: String, tx: String, subId: Int) {
        val f = File(dir(ctx), "dl_${System.currentTimeMillis()}.pdu").apply { createNewFile() }
        val uri = fileUri(ctx, f)
        grantToPhone(ctx, uri)
        val pi = PendingIntent.getBroadcast(
            ctx, f.name.hashCode(),
            Intent(ctx, MmsResultReceiver::class.java).setAction(ACTION_MMS_DOWNLOADED)
                .putExtra(EXTRA_FILE, f.absolutePath).putExtra(EXTRA_TX, tx)
                .putExtra(EXTRA_LOCATION, location).putExtra(EXTRA_SUB, subId),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching { smsManager(ctx, subId).downloadMultimediaMessage(ctx, location, uri, null, pi) }
            .onFailure { MessageNotifications.showMmsFailed(ctx, "Az MMS letöltése nem indult el: ${it.message}") }
    }

    internal fun onDownloaded(ctx: Context, ok: Boolean, file: File, tx: String, subId: Int) {
        try {
            val bytes = if (file.exists()) file.readBytes() else ByteArray(0)
            val conf = if (ok && bytes.isNotEmpty()) MmsPdu.parseRetrieveConf(bytes) else null
            if (conf == null) {
                MessageNotifications.showMmsFailed(ctx, "Nem sikerült letölteni a képes üzenetet (MMS). Ellenőrizd a mobilnet-kapcsolatot.")
                return
            }
            val from = conf.from.orEmpty().ifBlank { "Ismeretlen" }
            val threadId = saveIncoming(ctx, from, conf, tx, subId)
            if (threadId != null) MessageNotifications.showIncoming(ctx, threadId, from)
            if (tx.isNotBlank()) sendNotifyResp(ctx, tx, subId)
            SmsEvents.bump()
        } finally {
            file.delete()
        }
    }

    private fun saveIncoming(ctx: Context, from: String, m: MmsPdu.Retrieved, tx: String, subId: Int): Long? = runCatching {
        val cr = ctx.contentResolver
        val threadId = SmsRepository.threadIdFor(ctx, from)
        val textOnly = m.parts.all { it.isText || it.isSmil }
        val values = ContentValues().apply {
            put(Telephony.Mms.THREAD_ID, threadId)
            put(Telephony.Mms.DATE, System.currentTimeMillis() / 1000)
            put(Telephony.Mms.DATE_SENT, m.dateSeconds ?: (System.currentTimeMillis() / 1000))
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
            put(Telephony.Mms.READ, 0)
            put(Telephony.Mms.SEEN, 0)
            put(Telephony.Mms.MESSAGE_TYPE, MmsPdu.TYPE_RETRIEVE_CONF)
            put(Telephony.Mms.MMS_VERSION, 0x12)
            put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
            put(Telephony.Mms.TEXT_ONLY, if (textOnly) 1 else 0)
            if (tx.isNotBlank()) put(Telephony.Mms.TRANSACTION_ID, tx)
            if (!m.subject.isNullOrBlank()) { put(Telephony.Mms.SUBJECT, m.subject); put(Telephony.Mms.SUBJECT_CHARSET, MmsPdu.CHARSET_UTF8) }
            if (subId >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, subId)
        }
        val uri = cr.insert(Telephony.Mms.CONTENT_URI, values) ?: return null
        val id = uri.lastPathSegment ?: return null
        insertAddr(ctx, id, from, ADDR_FROM)
        m.to.forEach { insertAddr(ctx, id, it, ADDR_TO) }
        m.parts.filterNot { it.isSmil }.forEachIndexed { i, p -> insertPart(ctx, id, p.contentType, p.name ?: "part$i", p) }
        threadId
    }.getOrNull()

    private fun insertAddr(ctx: Context, mmsId: String, address: String, type: Int) {
        runCatching {
            ctx.contentResolver.insert(
                Uri.parse("content://mms/$mmsId/addr"),
                ContentValues().apply {
                    put(Telephony.Mms.Addr.ADDRESS, address)
                    put(Telephony.Mms.Addr.TYPE, type)
                    put(Telephony.Mms.Addr.CHARSET, MmsPdu.CHARSET_UTF8)
                },
            )
        }
    }

    private fun insertPart(ctx: Context, mmsId: String, mime: String, name: String, p: MmsPdu.Part?, data: ByteArray? = null) {
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(Telephony.Mms.Part.CONTENT_TYPE, mime)
            put(Telephony.Mms.Part.NAME, name)
            put(Telephony.Mms.Part.CONTENT_LOCATION, name)
            put(Telephony.Mms.Part.CONTENT_ID, "<$name>")
            if (mime.startsWith("text/plain")) {
                put(Telephony.Mms.Part.CHARSET, MmsPdu.CHARSET_UTF8)
                put(Telephony.Mms.Part.TEXT, p?.text() ?: String(data ?: ByteArray(0), Charsets.UTF_8))
            }
        }
        val partUri = runCatching { cr.insert(Uri.parse("content://mms/$mmsId/part"), values) }.getOrNull() ?: return
        if (!mime.startsWith("text/plain")) {
            runCatching { cr.openOutputStream(partUri)?.use { it.write(p?.data ?: data ?: ByteArray(0)) } }
        }
    }

    private fun sendNotifyResp(ctx: Context, tx: String, subId: Int) {
        runCatching {
            val f = File(dir(ctx), "nr_${System.currentTimeMillis()}.pdu").apply { writeBytes(MmsPdu.composeNotifyResp(tx)) }
            val uri = fileUri(ctx, f)
            grantToPhone(ctx, uri)
            smsManager(ctx, subId).sendMultimediaMessage(ctx, uri, null, null, null)
        }
    }

    // ======================= Küldés =======================

    /** MMS küldése szöveggel és képekkel. A képeket méretre tömöríti (szolgáltatói korlát). */
    fun send(ctx: Context, address: String, text: String, images: List<Uri>) {
        mmsScope.launch {
            val parts = ArrayList<MmsPdu.OutPart>()
            images.forEachIndexed { i, u ->
                compressImage(ctx, u)?.let { parts += MmsPdu.OutPart("image/jpeg", "image$i.jpg", it) }
            }
            if (text.isNotBlank()) parts += MmsPdu.OutPart("text/plain", "text.txt", text.trim().toByteArray(Charsets.UTF_8))
            if (parts.isEmpty()) return@launch
            val mmsId = saveOutgoing(ctx, address, parts)
            transmit(ctx, address, parts, mmsId)
        }
    }

    /** Sikertelen MMS újraküldése a tárolt részekből. */
    fun resend(ctx: Context, mmsId: Long, address: String) {
        mmsScope.launch {
            val parts = loadParts(ctx, mmsId)
            if (parts.isEmpty()) return@launch
            setBox(ctx, mmsId, Telephony.Mms.MESSAGE_BOX_OUTBOX)
            transmit(ctx, address, parts, mmsId)
        }
    }

    private fun transmit(ctx: Context, address: String, parts: List<MmsPdu.OutPart>, mmsId: Long?) {
        runCatching {
            val pdu = MmsPdu.composeSendReq(listOf(address), null, parts)
            val f = File(dir(ctx), "send_${System.currentTimeMillis()}.pdu").apply { writeBytes(pdu) }
            val uri = fileUri(ctx, f)
            grantToPhone(ctx, uri)
            val pi = PendingIntent.getBroadcast(
                ctx, f.name.hashCode(),
                Intent(ctx, MmsResultReceiver::class.java).setAction(ACTION_MMS_SENT)
                    .putExtra(EXTRA_FILE, f.absolutePath).putExtra(EXTRA_MMS_ID, mmsId ?: -1L),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            smsManager(ctx, -1).sendMultimediaMessage(ctx, uri, null, null, pi)
        }.onFailure {
            mmsId?.let { id -> setBox(ctx, id, Telephony.Mms.MESSAGE_BOX_FAILED) }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(ctx, "MMS küldése sikertelen: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveOutgoing(ctx: Context, address: String, parts: List<MmsPdu.OutPart>): Long? = runCatching {
        val cr = ctx.contentResolver
        val threadId = SmsRepository.threadIdFor(ctx, address)
        val values = ContentValues().apply {
            put(Telephony.Mms.THREAD_ID, threadId)
            put(Telephony.Mms.DATE, System.currentTimeMillis() / 1000)
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_OUTBOX)
            put(Telephony.Mms.READ, 1)
            put(Telephony.Mms.SEEN, 1)
            put(Telephony.Mms.MESSAGE_TYPE, MmsPdu.TYPE_SEND_REQ)
            put(Telephony.Mms.MMS_VERSION, 0x12)
            put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.mixed")
            put(Telephony.Mms.TEXT_ONLY, if (parts.all { it.mime.startsWith("text/") }) 1 else 0)
        }
        val uri = cr.insert(Telephony.Mms.CONTENT_URI, values) ?: return null
        val id = uri.lastPathSegment ?: return null
        insertAddr(ctx, id, "insert-address-token", ADDR_FROM)
        insertAddr(ctx, id, address, ADDR_TO)
        parts.forEach { p -> insertPart(ctx, id, p.mime, p.name, null, p.data) }
        SmsEvents.bump()
        id.toLong()
    }.getOrNull()

    private fun loadParts(ctx: Context, mmsId: Long): List<MmsPdu.OutPart> {
        val out = ArrayList<MmsPdu.OutPart>()
        runCatching {
            ctx.contentResolver.query(
                Uri.parse("content://mms/part"), arrayOf("_id", "ct", "name", "text"),
                "mid=?", arrayOf(mmsId.toString()), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val ct = c.getString(1).orEmpty()
                    val name = c.getString(2) ?: "part${c.position}"
                    if (ct.startsWith("text/plain")) {
                        out += MmsPdu.OutPart(ct, name, c.getString(3).orEmpty().toByteArray())
                    } else if (!ct.contains("smil")) {
                        val bytes = ctx.contentResolver.openInputStream(Uri.parse("content://mms/part/${c.getLong(0)}"))?.use { it.readBytes() }
                        if (bytes != null) out += MmsPdu.OutPart(ct, name, bytes)
                    }
                }
            }
        }
        return out
    }

    internal fun setBox(ctx: Context, mmsId: Long, box: Int) {
        runCatching {
            ctx.contentResolver.update(
                Uri.parse("content://mms/$mmsId"),
                ContentValues().apply { put(Telephony.Mms.MESSAGE_BOX, box) }, null, null,
            )
        }
        SmsEvents.bump()
    }

    /** Kép kicsinyítése és JPEG-tömörítése, amíg a mérete a szolgáltatói korlát alá nem kerül. */
    private fun compressImage(ctx: Context, uri: Uri): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
        var bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        var quality = 85
        while (true) {
            val bytes = ByteArrayOutputStream().use { o -> bmp.compress(Bitmap.CompressFormat.JPEG, quality, o); o.toByteArray() }
            if (bytes.size <= MAX_IMAGE_BYTES || (quality <= 40 && maxOf(bmp.width, bmp.height) <= 480)) return bytes
            if (quality > 50) quality -= 10
            else bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * 0.75f).toInt(), (bmp.height * 0.75f).toInt(), true)
        }
        @Suppress("UNREACHABLE_CODE") null
    }.getOrNull()
}

/** Letöltési és küldési visszajelzések az MMS szolgáltatástól. */
class MmsResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ok = resultCode == Activity.RESULT_OK
        val file = intent.getStringExtra("file")?.let { File(it) }
        val pending = goAsync()
        mmsScope.launch {
            try {
                when (intent.action) {
                    MmsTransport.ACTION_MMS_DOWNLOADED -> if (file != null) {
                        MmsTransport.onDownloaded(context, ok, file, intent.getStringExtra("tx").orEmpty(), intent.getIntExtra("sub", -1))
                    }
                    MmsTransport.ACTION_MMS_SENT -> {
                        file?.delete()
                        val id = intent.getLongExtra("mms_id", -1)
                        if (id >= 0) {
                            MmsTransport.setBox(
                                context, id,
                                if (ok) Telephony.Mms.MESSAGE_BOX_SENT else Telephony.Mms.MESSAGE_BOX_FAILED,
                            )
                        }
                        if (!ok) MessageNotifications.showMmsFailed(context, "A képes üzenet (MMS) elküldése sikertelen. Ellenőrizd a mobilnetet.")
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
