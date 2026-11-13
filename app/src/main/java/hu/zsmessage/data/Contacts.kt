package hu.zsmessage.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat

data class Contact(
    val id: Long,
    val name: String,
    val numbers: List<String>,
    val photoUri: String? = null,
)

/** Hívó/küldő adatai telefonszám alapján. */
data class Person(val name: String?, val photoUri: String?, val contactId: Long?)

fun normalizeNumber(n: String): String = n.filter { it.isDigit() || it == '+' }

/** Telefonszám-kulcs párosításhoz: az utolsó 9 számjegy (előtagtól függetlenül egyezik). */
fun numberKey(n: String): String = n.filter { it.isDigit() }.takeLast(9)

/** Ékezetek nélküli, kisbetűs alak a kereséshez („Kovács” → „kovacs”). */
fun foldText(s: String): String =
    java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()

object ContactsRepository {

    private fun Context.has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    fun load(context: Context): List<Contact> {
        if (!context.has(Manifest.permission.READ_CONTACTS)) return emptyList()
        val byId = LinkedHashMap<Long, Triple<String, String?, LinkedHashSet<String>>>()
        context.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.PHOTO_THUMBNAIL_URI),
            null, null, "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: continue
                val num = c.getString(2) ?: continue
                val e = byId.getOrPut(id) { Triple(name, c.getString(3), LinkedHashSet()) }
                if (e.third.none { normalizeNumber(it) == normalizeNumber(num) }) e.third += num
            }
        }
        return byId.map { (id, t) -> Contact(id, t.first, t.third.toList(), t.second) }
    }

    /** Gyors kereső: számkulcs → névjegy. */
    fun index(contacts: List<Contact>): Map<String, Contact> {
        val m = HashMap<String, Contact>()
        contacts.forEach { c -> c.numbers.forEach { n -> numberKey(n).takeIf { it.length >= 7 }?.let { m.putIfAbsent(it, c) } } }
        return m
    }

    fun lookup(context: Context, number: String): Person {
        if (number.isBlank() || !context.has(Manifest.permission.READ_CONTACTS)) return Person(null, null, null)
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                    ContactsContract.PhoneLookup._ID,
                ),
                null, null, null,
            )?.use { c -> if (c.moveToFirst()) Person(c.getString(0), c.getString(1), c.getLong(2)) else null }
        }.getOrNull() ?: Person(null, null, null)
    }
}
