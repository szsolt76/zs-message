package hu.zsmessage

import android.provider.Telephony
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import hu.zsmessage.data.AccentColor
import hu.zsmessage.data.AppSettings
import hu.zsmessage.data.Contact
import hu.zsmessage.sms.Message
import hu.zsmessage.ui.screens.ConversationListScreen
import hu.zsmessage.ui.screens.ConversationUi
import hu.zsmessage.ui.screens.NewMessageScreen
import hu.zsmessage.ui.screens.SettingsScreen
import hu.zsmessage.ui.screens.ThreadScreen
import hu.zsmessage.ui.theme.ZsPhoneTheme
import org.junit.Rule
import org.junit.Test

/** Képernyőképek mintaadatokkal. Futtatás: ./gradlew recordPaparazziDebug */
class ScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, theme = "android:Theme.Material.Light.NoActionBar")

    private val now = System.currentTimeMillis()
    private val min = 60_000L
    private val h = 60 * min

    private val conversations = listOf(
        ConversationUi(1, "+36301234567", "Anya", null, "Hazaérsz vacsorára? Csináltam rakott krumplit 😊", now - 4 * min, 2),
        ConversationUi(2, "+36205551234", "Bence", null, "Oké, akkor holnap 9-kor a kávézóban!", now - 2 * h, 0),
        ConversationUi(3, "1234", "1234", null, "A csomagod kézbesítés alatt. Várható érkezés: 14–16 óra között.", now - 5 * h, 1),
        ConversationUi(4, "+36301112222", "Gábor munka", null, "Átküldtem a szerződést, nézd meg légyszi.", now - 26 * h, 0),
        ConversationUi(5, "+36203334444", "Kati", null, "Köszi szépen! 🙏", now - 50 * h, 0),
        ConversationUi(6, "+36702223333", "Lili", null, "Képet küldtem a nyaralásról", now - 9 * 24 * h, 0),
    )

    private fun msg(id: Long, body: String, ago: Long, out: Boolean, box: Int? = null) = Message(
        id = id, threadId = 1, address = "+36301234567", body = body, date = now - ago,
        box = box ?: if (out) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX,
        read = true, status = if (out) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_NONE,
    )

    private val thread = listOf(
        msg(1, "Szia! Hogy vagy?", 26 * h, false),
        msg(2, "Szia Anya! Jól, csak sok a munka 😅", 26 * h - 3 * min, true),
        msg(3, "És te?", 26 * h - 2 * min, true),
        msg(4, "Megvagyunk. Apád kérdezi, jöttök-e vasárnap?", 25 * h, false),
        msg(5, "Persze, délre ott leszünk!", 24 * h, true),
        msg(6, "Hazaérsz vacsorára?", 6 * min, false),
        msg(7, "Csináltam rakott krumplit 😊", 4 * min, false),
        msg(8, "Igen, fél 7 körül ott vagyok! 😋", 1 * min, true, Telephony.Sms.MESSAGE_TYPE_OUTBOX),
    )

    private val contacts = listOf(
        Contact(1, "Anya", listOf("+36 30 123 4567")),
        Contact(2, "Bence", listOf("+36 20 555 1234")),
        Contact(3, "Dr. Kovács Éva", listOf("+36 1 234 5678")),
        Contact(4, "Gábor munka", listOf("+36 30 111 2222", "+36 1 999 0000")),
        Contact(5, "Kati", listOf("+36 20 333 4444")),
    )

    @Test fun conversations() = paparazzi.snapshot {
        ZsPhoneTheme {
            ConversationListScreen(conversations, true, {}, {}, {}, {}, {}, {}, {})
        }
    }

    @Test fun conversations_dark_pink() = paparazzi.snapshot {
        ZsPhoneTheme(dark = true, accent = AccentColor.PINK) {
            ConversationListScreen(conversations, true, {}, {}, {}, {}, {}, {}, {},
                composeStyle = hu.zsmessage.data.ComposeButtonStyle.FLOAT_ICON_TEXT_COLOR)
        }
    }

    @Test fun compose_float_icon() = paparazzi.snapshot {
        ZsPhoneTheme {
            ConversationListScreen(conversations, true, {}, {}, {}, {}, {}, {}, {},
                composeStyle = hu.zsmessage.data.ComposeButtonStyle.FLOAT_ICON)
        }
    }

    @Test fun compose_float_icon_text() = paparazzi.snapshot {
        ZsPhoneTheme {
            ConversationListScreen(conversations, true, {}, {}, {}, {}, {}, {}, {},
                composeStyle = hu.zsmessage.data.ComposeButtonStyle.FLOAT_ICON_TEXT)
        }
    }

    @Test fun compose_float_icon_color() = paparazzi.snapshot {
        ZsPhoneTheme {
            ConversationListScreen(conversations, true, {}, {}, {}, {}, {}, {}, {},
                composeStyle = hu.zsmessage.data.ComposeButtonStyle.FLOAT_ICON_COLOR)
        }
    }

    @Test fun thread() = paparazzi.snapshot {
        ZsPhoneTheme {
            ThreadScreen(
                title = "Anya", address = "+36 30 123 4567", photoUri = null, messages = thread,
                bubbleTextSp = 16, enterToSend = false, showDelivery = true,
                onBack = {}, onCall = {}, onSend = {}, onCopy = {}, onForward = {}, onDelete = {}, onRetry = {},
            )
        }
    }

    @Test fun thread_dark() = paparazzi.snapshot {
        ZsPhoneTheme(dark = true) {
            ThreadScreen(
                title = "Anya", address = "+36 30 123 4567", photoUri = null,
                messages = thread + msg(9, "Ez nem ment el…", 0, true, Telephony.Sms.MESSAGE_TYPE_FAILED),
                bubbleTextSp = 16, enterToSend = false, showDelivery = false,
                initialDraft = "Hozzak valamit a boltból?",
                onBack = {}, onCall = {}, onSend = {}, onCopy = {}, onForward = {}, onDelete = {}, onRetry = {},
            )
        }
    }

    @Test fun thread_selection() = paparazzi.snapshot {
        ZsPhoneTheme {
            ThreadScreen(
                title = "Anya", address = "+36 30 123 4567", photoUri = null, messages = thread,
                bubbleTextSp = 16, enterToSend = false, showDelivery = true,
                initialSelection = setOf("sms_6", "sms_7"),
                onBack = {}, onCall = {}, onSend = {}, onCopy = {}, onForward = {}, onDelete = {}, onRetry = {},
            )
        }
    }

    @Test fun conversations_glass_dark() = paparazzi.snapshot {
        ZsPhoneTheme(dark = true) {
            ConversationListScreen(conversations, true, {}, {}, {}, {}, {}, {}, {},
                composeStyle = hu.zsmessage.data.ComposeButtonStyle.GLASS)
        }
    }

    @Test fun thread_glass() = paparazzi.snapshot {
        ZsPhoneTheme {
            ThreadScreen(
                title = "Anya", address = "+36 30 123 4567", photoUri = null, messages = thread,
                bubbleTextSp = 16, enterToSend = false, showDelivery = true, glass = true,
                initialDraft = "Rendben, ott leszek",
                onBack = {}, onCall = {}, onSend = {}, onCopy = {}, onForward = {}, onDelete = {}, onRetry = {},
            )
        }
    }

    @Test fun new_message() = paparazzi.snapshot {
        ZsPhoneTheme { NewMessageScreen(contacts, onBack = {}, onPick = {}) }
    }

    @Test fun settings() = paparazzi.snapshot {
        ZsPhoneTheme {
            SettingsScreen(AppSettings(), isDefaultApp = true, versionName = "0.1.0",
                onChange = {}, onRequestDefault = {}, onBack = {})
        }
    }

    @Test fun settings_messages() = paparazzi.snapshot {
        ZsPhoneTheme {
            SettingsScreen(AppSettings(), isDefaultApp = true, versionName = "0.1.0",
                onChange = {}, onRequestDefault = {}, onBack = {}, initialPage = "MESSAGES")
        }
    }
}
