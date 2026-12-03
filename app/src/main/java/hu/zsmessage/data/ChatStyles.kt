package hu.zsmessage.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Beszélgetésenkénti (névjegyenkénti) egyedi megjelenés: buborékok és háttér.
 * Ahol nincs beállítva, a közös (Beállítások szerinti) stílus érvényes.
 */
object ChatStyles {
    private const val PREFS = "chat_styles"
    private val _state = MutableStateFlow<Map<String, BubbleStyle>>(emptyMap())
    val state: StateFlow<Map<String, BubbleStyle>> = _state

    /** Telefonszámnál az utolsó 9 számjegy (így +36… és 06… ugyanaz), egyébként a cím kisbetűsen. */
    fun key(address: String): String {
        val digits = address.filter { it.isDigit() }
        return if (digits.length >= 6) digits.takeLast(9) else address.trim().lowercase()
    }

    fun init(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = p.all.mapNotNull { (k, v) -> (v as? String)?.let { k to BubbleStyle.fromJson(it) } }.toMap()
    }

    fun set(context: Context, address: String, style: BubbleStyle?) {
        if (address.isBlank()) return
        val k = key(address)
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (style == null) p.remove(k) else p.putString(k, style.toJson())
        p.apply()
        _state.value = if (style == null) _state.value - k else _state.value + (k to style)
    }

    @Suppress("unused")
    private fun unused(o: JSONObject) = o
}
