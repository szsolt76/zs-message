package hu.zsmessage.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.ContactsContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Közös spam-alapok (FlowPhone és FlowMessage): számok egységes alakja, előtag-egyezés,
 * a rendszer tiltólistája (BlockedNumberContract – a két app közösen használja),
 * és a felhasználó által spamnek jelölt számok.
 */
object SpamCore {

    /**
     * Egységes belföldi alak: „+36 30 123 4567”, „0036301234567”, „36301234567” → „06301234567”.
     * Külföldi szám: „00…” előtaggal („+44 7700…” → „00447700…”).
     */
    fun canon(n: String): String {
        val t = n.trim()
        var d = t.filter { it.isDigit() }
        if (t.startsWith("+")) d = "00$d"
        if (d.startsWith("0036")) d = "06" + d.drop(4)
        else if (d.startsWith("36") && d.length == 11) d = "06" + d.drop(2)
        return d
    }

    /** Az első tiltott előtag, amellyel a szám kezdődik (vagy null). */
    fun matchPrefix(number: String, prefixes: List<String>): String? {
        val c = canon(number)
        if (c.isEmpty()) return null
        return prefixes.firstOrNull { p -> canon(p).let { it.isNotEmpty() && c.startsWith(it) } }
    }

    fun isForeign(number: String): Boolean = canon(number).startsWith("00")

    /** Valódi telefonszám-e (nem betűs feladónév, nem rövid szám). */
    fun isPhoneNumber(sender: String): Boolean =
        sender.none { it.isLetter() } && sender.count { it.isDigit() } >= 7

    /** Párosítási kulcs: az utolsó 9 számjegy. */
    fun key(n: String): String = n.filter { it.isDigit() }.takeLast(9)

    // ---------------- névjegyek ----------------

    fun inContacts(context: Context, number: String): Boolean {
        if (number.isBlank()) return false
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { it.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    // ---------------- rendszer tiltólista (közös) ----------------

    data class Blocked(val id: Long, val number: String)

    fun canBlock(context: Context): Boolean =
        runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(context) }.getOrDefault(false)

    fun isBlocked(context: Context, number: String): Boolean =
        number.isNotBlank() && runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)

    fun block(context: Context, number: String): Boolean = runCatching {
        if (number.isBlank() || isBlocked(context, number)) return@runCatching true
        val v = ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
        context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v) != null
    }.getOrDefault(false)

    fun unblock(context: Context, number: String): Boolean =
        runCatching { BlockedNumberContract.unblock(context, number) > 0 }.getOrDefault(false)

    fun blockedList(context: Context): List<Blocked> = runCatching {
        val out = ArrayList<Blocked>()
        context.contentResolver.query(
            BlockedNumberContract.BlockedNumbers.CONTENT_URI,
            arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ID, BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) out += Blocked(c.getLong(0), c.getString(1).orEmpty())
        }
        out
    }.getOrDefault(emptyList())

    // ---------------- spamnek jelölt számok (appon belül) ----------------

    private const val MARKS = "spam_marks"
    private val _marked = MutableStateFlow<Set<String>>(emptySet())
    val marked: StateFlow<Set<String>> = _marked
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        loaded = true
        _marked.value = context.getSharedPreferences(MARKS, Context.MODE_PRIVATE)
            .getStringSet("keys", emptySet()).orEmpty().toSet()
    }

    fun isMarked(number: String): Boolean = key(number).let { it.length >= 6 && it in _marked.value }

    fun setMarked(context: Context, number: String, spam: Boolean) {
        init(context)
        val k = key(number)
        if (k.length < 6) return
        val next = if (spam) _marked.value + k else _marked.value - k
        _marked.value = next
        context.getSharedPreferences(MARKS, Context.MODE_PRIVATE).edit().putStringSet("keys", next).apply()
    }
}
