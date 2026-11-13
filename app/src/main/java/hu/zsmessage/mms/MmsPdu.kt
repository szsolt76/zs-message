package hu.zsmessage.mms

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Minimális MMS PDU (OMA MMS Encapsulation / WAP WSP) kódoló és dekódoló.
 * Ami kell: M-Notification.ind és M-Retrieve.conf olvasása, M-Send.req és M-NotifyResp.ind írása.
 */
object MmsPdu {

    // ---- Üzenettípusok (X-Mms-Message-Type) ----
    const val TYPE_SEND_REQ = 0x80
    const val TYPE_NOTIFICATION_IND = 0x82
    const val TYPE_NOTIFYRESP_IND = 0x83
    const val TYPE_RETRIEVE_CONF = 0x84

    // ---- MMS fejléc-kódok (felső bit beállítva) ----
    private const val H_CONTENT_LOCATION = 0x83
    private const val H_CONTENT_TYPE = 0x84
    private const val H_DATE = 0x85
    private const val H_FROM = 0x89
    private const val H_MESSAGE_TYPE = 0x8C
    private const val H_MMS_VERSION = 0x8D
    private const val H_MESSAGE_SIZE = 0x8E
    private const val H_STATUS = 0x95
    private const val H_SUBJECT = 0x96
    private const val H_TO = 0x97
    private const val H_TRANSACTION_ID = 0x98

    // ---- WSP rész-fejlécek ----
    private const val PH_CONTENT_LOCATION = 0x8E
    private const val PH_CONTENT_ID = 0xC0

    const val CHARSET_UTF8 = 106

    /** WSP jól ismert tartalomtípusok (0x00–0x3E). */
    private val WELL_KNOWN = arrayOf(
        "*/*", "text/*", "text/html", "text/plain", "text/x-hdml", "text/x-ttml", "text/x-vCalendar",
        "text/x-vCard", "text/vnd.wap.wml", "text/vnd.wap.wmlscript", "text/vnd.wap.wta-event", "multipart/*",
        "multipart/mixed", "multipart/form-data", "multipart/byterantes", "multipart/alternative",
        "application/*", "application/java-vm", "application/x-www-form-urlencoded", "application/x-hdmlc",
        "application/vnd.wap.wmlc", "application/vnd.wap.wmlscriptc", "application/vnd.wap.wta-eventc",
        "application/vnd.wap.uaprof", "application/vnd.wap.wtls-ca-certificate",
        "application/vnd.wap.wtls-user-certificate", "application/x-x509-ca-cert", "application/x-x509-user-cert",
        "image/*", "image/gif", "image/jpeg", "image/tiff", "image/png", "image/vnd.wap.wbmp",
        "application/vnd.wap.multipart.*", "application/vnd.wap.multipart.mixed",
        "application/vnd.wap.multipart.form-data", "application/vnd.wap.multipart.byteranges",
        "application/vnd.wap.multipart.alternative", "application/xml", "text/xml", "application/vnd.wap.wbxml",
        "application/x-x968-cross-cert", "application/x-x968-ca-cert", "application/x-x968-user-cert",
        "text/vnd.wap.si", "application/vnd.wap.sic", "text/vnd.wap.sl", "application/vnd.wap.slc",
        "text/vnd.wap.co", "application/vnd.wap.coc", "application/vnd.wap.multipart.related",
        "application/vnd.wap.sia", "text/vnd.wap.connectivity-xml", "application/vnd.wap.connectivity-wbxml",
        "application/pkcs7-mime", "application/vnd.wap.hashed-certificate", "application/vnd.wap.signed-certificate",
        "application/vnd.wap.cert-response", "application/xhtml+xml", "application/wml+xml", "text/css",
        "application/vnd.wap.mms-message",
    )

    data class Part(val contentType: String, val name: String?, val charset: Int?, val data: ByteArray) {
        val isText get() = contentType.startsWith("text/plain", ignoreCase = true)
        val isSmil get() = contentType.contains("smil", ignoreCase = true)
        fun text(): String = String(data, charsetOf(charset))
    }

    data class Notification(
        val messageType: Int,
        val transactionId: String?,
        val contentLocation: String?,
        val from: String?,
        val size: Long?,
    )

    data class Retrieved(
        val messageType: Int,
        val transactionId: String?,
        val from: String?,
        val to: List<String>,
        val subject: String?,
        val dateSeconds: Long?,
        val parts: List<Part>,
    )

    fun charsetOf(cs: Int?): Charset = when (cs) {
        3 -> Charsets.US_ASCII
        4 -> Charsets.ISO_8859_1
        1000, 1015 -> Charsets.UTF_16
        1013 -> Charsets.UTF_16BE
        1014 -> Charsets.UTF_16LE
        else -> Charsets.UTF_8
    }

    // ======================= Olvasás =======================

    private class Reader(val b: ByteArray) {
        var i = 0
        fun eof() = i >= b.size
        fun peek() = b[i].toInt() and 0xFF
        fun next() = b[i++].toInt() and 0xFF

        fun uintvar(): Long {
            var v = 0L
            while (true) {
                val x = next()
                v = (v shl 7) or (x and 0x7F).toLong()
                if (x and 0x80 == 0) return v
            }
        }

        /** Value-length: 0–30 közvetlenül, 31 után uintvar. */
        fun valueLength(): Int {
            val x = next()
            return if (x < 31) x else uintvar().toInt()
        }

        fun text(cs: Charset = Charsets.UTF_8): String {
            if (!eof() && (peek() == 0x7F || peek() == 0x22)) i++ // quote / quoted-string jel
            val start = i
            while (!eof() && b[i].toInt() != 0) i++
            val s = String(b, start, i - start, cs)
            if (!eof()) i++ // lezáró 0
            return s
        }

        fun longInteger(): Long {
            val first = peek()
            if (first >= 0x80) { i++; return (first and 0x7F).toLong() } // short-integer
            val len = next()
            var v = 0L
            repeat(len) { v = (v shl 8) or next().toLong() }
            return v
        }

        fun integer(): Long = longInteger()

        /** Encoded-string-value: Text-string VAGY Value-length Char-set Text-string. */
        fun encodedString(): String {
            val x = peek()
            if (x < 0x20) {
                val len = valueLength()
                val end = i + len
                val cs = integer().toInt()
                val s = text(charsetOf(cs))
                i = end
                return s
            }
            return text()
        }

        /** Általános mezőérték átugrása (WSP szabály). */
        fun skipValue() {
            val x = peek()
            when {
                x < 31 -> { i++; i += x }
                x == 31 -> { i++; val len = uintvar().toInt(); i += len }
                x < 0x80 -> text()
                else -> i++
            }
        }

        /** Content-type-value → (mime, charset, name). */
        fun contentType(): Triple<String, Int?, String?> {
            val x = peek()
            if (x >= 0x80) { i++; return Triple(WELL_KNOWN.getOrElse(x and 0x7F) { "application/octet-stream" }, null, null) }
            if (x >= 0x20) return Triple(text(), null, null)
            val len = valueLength()
            val end = i + len
            val mt = peek()
            val mime = when {
                mt >= 0x80 -> { i++; WELL_KNOWN.getOrElse(mt and 0x7F) { "application/octet-stream" } }
                mt >= 0x20 -> text()
                else -> { val v = longInteger().toInt(); WELL_KNOWN.getOrElse(v) { "application/octet-stream" } }
            }
            var charset: Int? = null
            var name: String? = null
            while (i < end) {
                val p = peek()
                if (p < 0x80) { // nem jól ismert paraméter: név + érték szövegként
                    text(); if (i < end) skipValue(); continue
                }
                i++
                when (p) {
                    0x81 -> charset = integer().toInt()          // Charset
                    0x85, 0x97 -> name = text()                  // Name
                    0x86, 0x98 -> { if (name == null) name = text() else text() } // Filename
                    else -> if (i < end) skipValue()
                }
            }
            i = end
            return Triple(mime, charset, name)
        }
    }

    /** M-Notification.ind (WAP push „data” extra) feldolgozása. */
    fun parseNotification(pdu: ByteArray): Notification? = runCatching {
        val r = Reader(pdu)
        var type = -1; var tx: String? = null; var loc: String? = null; var from: String? = null; var size: Long? = null
        while (!r.eof()) {
            val f = r.next()
            if (f < 0x80) { r.i--; r.text(); if (!r.eof()) r.skipValue(); continue }
            when (f) {
                H_MESSAGE_TYPE -> type = r.next()
                H_TRANSACTION_ID -> tx = r.text()
                H_CONTENT_LOCATION -> loc = r.text()
                H_FROM -> from = readFrom(r)
                H_MESSAGE_SIZE -> size = r.longInteger()
                else -> r.skipValue()
            }
        }
        Notification(type, tx, loc, from?.let(::cleanAddress), size)
    }.getOrNull()

    /** M-Retrieve.conf (letöltött MMS) feldolgozása. */
    fun parseRetrieveConf(pdu: ByteArray): Retrieved? = runCatching {
        val r = Reader(pdu)
        var type = -1; var tx: String? = null; var from: String? = null; var subject: String? = null; var date: Long? = null
        val to = ArrayList<String>()
        var rootType = "application/vnd.wap.multipart.mixed"
        var rootCharset: Int? = null
        while (!r.eof()) {
            val f = r.next()
            if (f < 0x80) { r.i--; r.text(); if (!r.eof()) r.skipValue(); continue }
            if (f == H_CONTENT_TYPE) {
                val (m, cs, _) = r.contentType()
                rootType = m; rootCharset = cs
                break // a Content-Type az utolsó fejléc, utána jön a törzs
            }
            when (f) {
                H_MESSAGE_TYPE -> type = r.next()
                H_TRANSACTION_ID -> tx = r.text()
                H_FROM -> from = readFrom(r)
                H_TO -> to += cleanAddress(r.encodedString())
                H_SUBJECT -> subject = r.encodedString()
                H_DATE -> date = r.longInteger()
                else -> r.skipValue()
            }
        }
        val parts = ArrayList<Part>()
        if (rootType.contains("multipart", ignoreCase = true)) {
            val count = r.uintvar().toInt()
            repeat(count) {
                val hLen = r.uintvar().toInt()
                val dLen = r.uintvar().toInt()
                val hStart = r.i
                val (mime, cs, nm) = r.contentType()
                var name = nm
                while (r.i < hStart + hLen) {
                    val h = r.next()
                    when (h) {
                        PH_CONTENT_LOCATION -> { val v = r.text(); if (name == null) name = v }
                        PH_CONTENT_ID -> { val v = r.text().trim('<', '>'); if (name == null) name = v }
                        else -> if (h >= 0x80) r.skipValue() else { r.i--; r.text(); if (r.i < hStart + hLen) r.skipValue() }
                    }
                }
                r.i = hStart + hLen
                val end = minOf(r.i + dLen, pdu.size)
                parts += Part(mime, name, cs, pdu.copyOfRange(r.i, end))
                r.i = end
            }
        } else if (!r.eof()) {
            parts += Part(rootType, null, rootCharset, pdu.copyOfRange(r.i, pdu.size))
        }
        Retrieved(type, tx, from?.let(::cleanAddress), to, subject, date, parts)
    }.getOrNull()

    private fun readFrom(r: Reader): String? {
        val len = r.valueLength()
        val end = r.i + len
        val token = r.next()
        val v = if (token == 0x80 && r.i < end) r.encodedString() else null // 0x81 = insert-address (nincs cím)
        r.i = end
        return v
    }

    /** „+36301234567/TYPE=PLMN” → „+36301234567”. */
    fun cleanAddress(a: String): String = a.substringBefore("/TYPE=").trim()

    // ======================= Írás =======================

    private class Writer {
        val out = ByteArrayOutputStream()
        fun byte(x: Int) = out.write(x and 0xFF)
        fun bytes(b: ByteArray) = out.write(b)
        fun uintvar(v: Long) {
            val tmp = ArrayList<Int>()
            var x = v
            tmp += (x and 0x7F).toInt(); x = x shr 7
            while (x > 0) { tmp += ((x and 0x7F) or 0x80).toInt(); x = x shr 7 }
            tmp.reversed().forEach { byte(it) }
        }
        fun valueLength(len: Int) { if (len < 31) byte(len) else { byte(31); uintvar(len.toLong()) } }
        fun text(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            if (b.isNotEmpty() && (b[0].toInt() and 0xFF) >= 0x80) byte(0x7F)
            bytes(b); byte(0)
        }
        /** UTF-8 kódolt szöveg karakterkészlet-jelöléssel (ékezetekhez). */
        fun encodedUtf8(s: String) {
            val inner = Writer().apply { byte(0x80 or CHARSET_UTF8); text(s) }.out.toByteArray()
            valueLength(inner.size); bytes(inner)
        }
        fun toByteArray(): ByteArray = out.toByteArray()
    }

    data class OutPart(val mime: String, val name: String, val data: ByteArray)

    private fun wellKnownCode(mime: String): Int? = WELL_KNOWN.indexOfFirst { it.equals(mime, true) }.takeIf { it >= 0 }

    /** M-Send.req összeállítása (multipart/mixed, SMIL nélkül – a legtöbb szolgáltató elfogadja). */
    fun composeSendReq(recipients: List<String>, subject: String?, parts: List<OutPart>): ByteArray {
        val w = Writer()
        w.byte(H_MESSAGE_TYPE); w.byte(TYPE_SEND_REQ)
        w.byte(H_TRANSACTION_ID); w.text("T" + System.currentTimeMillis().toString(16))
        w.byte(H_MMS_VERSION); w.byte(0x92) // 1.2
        w.byte(H_FROM); w.byte(1); w.byte(0x81) // insert-address-token: a hálózat tölti ki
        recipients.forEach { w.byte(H_TO); w.text(toMmsAddress(it)) }
        if (!subject.isNullOrBlank()) { w.byte(H_SUBJECT); w.encodedUtf8(subject) }
        w.byte(H_CONTENT_TYPE); w.byte(0x80 or 0x23) // application/vnd.wap.multipart.mixed

        w.uintvar(parts.size.toLong())
        parts.forEach { p ->
            val h = Writer()
            // Content-type-value: Value-length (media + paraméterek)
            val ct = Writer()
            val code = wellKnownCode(p.mime)
            if (code != null) ct.byte(0x80 or code) else ct.text(p.mime)
            if (p.mime.startsWith("text/")) { ct.byte(0x81); ct.byte(0x80 or CHARSET_UTF8) } // charset=utf-8
            ct.byte(0x85); ct.text(p.name)                                                     // name=
            val ctb = ct.toByteArray()
            h.valueLength(ctb.size); h.bytes(ctb)
            h.byte(PH_CONTENT_LOCATION); h.text(p.name)
            h.byte(PH_CONTENT_ID); h.byte(0x22); h.bytes("<${p.name}>".toByteArray()); h.byte(0)
            val hb = h.toByteArray()
            w.uintvar(hb.size.toLong()); w.uintvar(p.data.size.toLong()); w.bytes(hb); w.bytes(p.data)
        }
        return w.toByteArray()
    }

    /** M-NotifyResp.ind: visszaigazolás a szolgáltatónak, hogy letöltöttük az MMS-t. */
    fun composeNotifyResp(transactionId: String): ByteArray {
        val w = Writer()
        w.byte(H_MESSAGE_TYPE); w.byte(TYPE_NOTIFYRESP_IND)
        w.byte(H_TRANSACTION_ID); w.text(transactionId)
        w.byte(H_MMS_VERSION); w.byte(0x92)
        w.byte(H_STATUS); w.byte(0x81) // retrieved
        return w.toByteArray()
    }

    private fun toMmsAddress(a: String): String {
        val digits = a.filter { it.isDigit() || it == '+' }
        return if (a.contains('@')) a else "$digits/TYPE=PLMN"
    }
}
