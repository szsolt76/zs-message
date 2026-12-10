package hu.zsmessage.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * SMS-spamszűrés: a bejövő üzenet vizsgálata a szabályok szerint, és a spamnek ítélt
 * beszélgetések nyilvántartása (szál-azonosító → okok). A „Nem spam”-nek jelölt feladók
 * a jövőben nem kerülnek a spam közé.
 */
object SpamFilter {
    private const val PREFS = "spam_threads"
    private val _threads = MutableStateFlow<Map<Long, List<String>>>(emptyMap())
    /** Spam beszélgetések: szál → okok (címkék). */
    val threads: StateFlow<Map<Long, List<String>>> = _threads
    private var trusted: Set<String> = emptySet()
    private var loaded = false

    private val LINK = Regex(
        """(https?://|www\.)\S+|\b[a-z0-9-]{2,}\.(hu|com|net|org|info|xyz|top|shop|link|site|online|app|ly|io|co|me|cc|vip|live)\b(/\S*)?""",
        RegexOption.IGNORE_CASE,
    )

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        SpamCore.init(context)
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _threads.value = p.all.mapNotNull { (k, v) ->
            if (!k.startsWith("t_")) return@mapNotNull null
            val id = k.removePrefix("t_").toLongOrNull() ?: return@mapNotNull null
            id to (v as? String).orEmpty().split('\n').filter { it.isNotBlank() }
        }.toMap()
        trusted = p.getStringSet("trusted", emptySet()).orEmpty().toSet()
    }

    private fun fold(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    /** A bejövő üzenet spam-okai (üres lista = nem spam). */
    fun check(context: Context, st: AppSettings, address: String, body: String): List<String> {
        init(context)
        if (!st.spamFilter) return emptyList()
        if (SpamCore.inContacts(context, address)) return emptyList()
        if (SpamCore.key(address).let { it.isNotEmpty() && it in trusted } || address.lowercase() in trusted) return emptyList()
        val out = ArrayList<String>()
        if (SpamCore.isMarked(address)) out += "Spamnek jelölve"
        if (SpamCore.isPhoneNumber(address)) {
            if (SpamCore.matchPrefix(address, st.spamPrefixes) != null) out += "Tiltott előtag"
            if (st.spamForeign && SpamCore.isForeign(address)) out += "Külföldi szám"
        }
        if (st.spamLinks && LINK.containsMatchIn(body)) {
            val text = fold(body)
            val kw = st.spamKeywords.firstOrNull { k -> fold(k).let { it.isNotBlank() && text.contains(it) } }
            val phoneSender = SpamCore.isPhoneNumber(address)
            if (kw != null || phoneSender) {
                if (phoneSender) out += "Ismeretlen feladó"
                out += "Link"
                if (kw != null) out += "Kulcsszó: ${kw.lowercase()}"
            }
        }
        return out
    }

    fun isSpam(threadId: Long): Boolean = threadId in _threads.value

    @Synchronized
    fun mark(context: Context, threadId: Long, reasons: List<String>) {
        init(context)
        val merged = (_threads.value[threadId].orEmpty() + reasons).distinct()
        _threads.value = _threads.value + (threadId to merged)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("t_$threadId", merged.joinToString("\n")).apply()
    }

    /** Kivétel a spamből; a feladó megbízható lesz (a jövőben nem szűrjük). */
    @Synchronized
    fun notSpam(context: Context, threadId: Long, address: String) {
        init(context)
        _threads.value = _threads.value - threadId
        if (address.isNotBlank()) {
            trusted = trusted + (if (SpamCore.isPhoneNumber(address)) SpamCore.key(address) else address.lowercase())
            SpamCore.setMarked(context, address, false)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("t_$threadId").putStringSet("trusted", trusted).apply()
    }

    /** Törölt beszélgetés kivétele a nyilvántartásból. */
    @Synchronized
    fun forget(context: Context, threadId: Long) {
        init(context)
        _threads.value = _threads.value - threadId
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("t_$threadId").apply()
    }
}
