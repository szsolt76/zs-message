package hu.zsmessage.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Színséma (kiemelőszín) – világos és sötét változat. DYNAMIC = háttérkép alapján (Android 12+). */
enum class AccentColor(val light: Long, val dark: Long, val label: String) {
    BLUE(0xFF0A7CFF, 0xFF3E91FF, "Kék"),
    GREEN(0xFF15965A, 0xFF3CC57A, "Zöld"),
    PURPLE(0xFF7C5CFF, 0xFF9D85FF, "Lila"),
    PINK(0xFFE0457B, 0xFFFF6E9C, "Rózsa"),
    ORANGE(0xFFE86F00, 0xFFFF9A3C, "Narancs"),
    TEAL(0xFF00897B, 0xFF2EC4B6, "Türkiz"),
    GRAPHITE(0xFF4A5568, 0xFFA7B3C6, "Grafit"),
    DYNAMIC(0xFF0A7CFF, 0xFF3E91FF, "Háttérkép"),
}

/** Kép nélküli névjegyek megjelenése. */
enum class AvatarStyle { INITIAL, ICON, CUSTOM }

/** Az „Új üzenet” gomb megjelenése. */
enum class ComposeButtonStyle(val label: String) {
    DEFAULT("Alapértelmezett"),
    FLOAT_ICON("Lebegő ikon"),
    FLOAT_ICON_TEXT("Lebegő ikon és szöveg"),
    FLOAT_ICON_COLOR("Lebegő ikon, színes"),
    FLOAT_ICON_TEXT_COLOR("Lebegő ikon és szöveg, színes"),
    GLASS("Üveg (Liquid Glass)"),
}

/** Buborékok mérete / betűmérete. */
enum class BubbleSize(val sp: Int, val label: String) { SMALL(14, "Kicsi"), MEDIUM(16, "Közepes"), LARGE(19, "Nagy") }

data class AppSettings(
    /** Közös téma a három appban („CUSTOM” = egyedi beállítások). */
    val flowTheme: String = "CUSTOM",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentColor = AccentColor.BLUE,
    val avatarStyle: AvatarStyle = AvatarStyle.INITIAL,
    val customAvatarPath: String? = null,
    val swipeActions: Boolean = true,
    val notificationPreview: Boolean = true,
    val enterToSend: Boolean = false,
    val bubbleSize: BubbleSize = BubbleSize.MEDIUM,
    val deliveryReports: Boolean = false,
    val highRefreshRate: Boolean = true,
    val composeButton: ComposeButtonStyle = ComposeButtonStyle.DEFAULT,
    /** Üveg (Liquid Glass) beviteli sáv és gombok a beszélgetésben. */
    val glassInput: Boolean = false,
    /** Üveg-elmosás erőssége 0–100. */
    val glassBlur: Int = 60,
    /** Térhatású (3D) megjelenés: lebegő mezők, domború ikonok. */
    val depth: Boolean = true,
    /** Buborékok formája, színe és a beszélgetés háttere. */
    val bubbleStyle: BubbleStyle = BubbleStyle(),
    /** Spamszűrés főkapcsoló. */
    val spamFilter: Boolean = true,
    /** Ismeretlen feladó linkes üzenete gyanús (telefonszámról, vagy kulcsszóval). */
    val spamLinks: Boolean = true,
    /** Külföldi (nem +36) számokról érkező üzenetek szűrése. */
    val spamForeign: Boolean = false,
    /** Tiltott előtagok (pl. „06 90”, „+44 70”). */
    val spamPrefixes: List<String> = emptyList(),
    /** Gyanús kulcsszavak (ékezet nélkül, kisbetűvel is egyeznek). */
    val spamKeywords: List<String> = DEFAULT_SPAM_KEYWORDS,
)

val DEFAULT_SPAM_KEYWORDS = listOf(
    "csomag", "vámkezelés", "vám", "kézbesítés", "futár", "bankkártya", "kártya", "zárol", "azonosít",
    "jelszó", "nyeremény", "nyertél", "nyert", "ajándék", "sorsolás", "befizet", "tartozás", "ügyfélkapu",
    "package", "delivery", "verify", "prize", "winner", "account",
)

/** SharedPreferences-alapú beállítástároló, StateFlow-val a felület felé. */
object SettingsStore {
    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        _state.value = AppSettings(
            themeMode = p.enum("theme", ThemeMode.SYSTEM),
            accent = p.enum("accent", AccentColor.BLUE),
            avatarStyle = p.enum("avatar_style", AvatarStyle.INITIAL),
            customAvatarPath = p.getString("avatar_path", null),
            swipeActions = p.getBoolean("swipe", true),
            flowTheme = p.getString("flow_theme", "CUSTOM") ?: "CUSTOM",
            notificationPreview = p.getBoolean("notif_preview", true),
            enterToSend = p.getBoolean("enter_send", false),
            bubbleSize = p.enum("bubble", BubbleSize.MEDIUM),
            deliveryReports = p.getBoolean("delivery", false),
            highRefreshRate = p.getBoolean("high_refresh", true),
            composeButton = p.enum("compose_btn", ComposeButtonStyle.DEFAULT),
            glassInput = p.getBoolean("glass_input", false),
            glassBlur = p.getInt("glass_blur", 60),
            depth = p.getBoolean("depth", true),
            bubbleStyle = BubbleStyle.fromJson(p.getString("bubble_style", null)),
            spamFilter = p.getBoolean("spam_filter", true),
            spamLinks = p.getBoolean("spam_links", true),
            spamForeign = p.getBoolean("spam_foreign", false),
            spamPrefixes = p.getString("spam_prefixes", "").orEmpty().split('\n').filter { it.isNotBlank() },
            spamKeywords = p.getString("spam_keywords", null)?.split('\n')?.filter { it.isNotBlank() } ?: DEFAULT_SPAM_KEYWORDS,
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_state.value)
        if (s == _state.value) return
        _state.value = s
        prefs?.edit()
            ?.putString("theme", s.themeMode.name)
            ?.putString("accent", s.accent.name)
            ?.putString("avatar_style", s.avatarStyle.name)
            ?.putString("avatar_path", s.customAvatarPath)
            ?.putBoolean("swipe", s.swipeActions)
            ?.putString("flow_theme", s.flowTheme)
            ?.putBoolean("notif_preview", s.notificationPreview)
            ?.putBoolean("enter_send", s.enterToSend)
            ?.putString("bubble", s.bubbleSize.name)
            ?.putBoolean("delivery", s.deliveryReports)
            ?.putBoolean("high_refresh", s.highRefreshRate)
            ?.putString("compose_btn", s.composeButton.name)
            ?.putBoolean("glass_input", s.glassInput)
            ?.putInt("glass_blur", s.glassBlur)
            ?.putBoolean("depth", s.depth)
            ?.putString("bubble_style", s.bubbleStyle.toJson())
            ?.putBoolean("spam_filter", s.spamFilter)
            ?.putBoolean("spam_links", s.spamLinks)
            ?.putBoolean("spam_foreign", s.spamForeign)
            ?.putString("spam_prefixes", s.spamPrefixes.joinToString("\n"))
            ?.putString("spam_keywords", s.spamKeywords.joinToString("\n"))
            ?.apply()
    }

    private inline fun <reified E : Enum<E>> SharedPreferences.enum(key: String, def: E): E =
        getString(key, null)?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: def
}
