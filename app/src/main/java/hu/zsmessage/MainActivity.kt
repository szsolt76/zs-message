package hu.zsmessage

import hu.zsmessage.data.bubbleStyle
import hu.zsmessage.ui.themedBackground
import hu.zsmessage.ui.surfaceCard
import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.zsmessage.data.Contact
import hu.zsmessage.data.ContactsRepository
import hu.zsmessage.data.SettingsStore
import hu.zsmessage.data.ThemeMode
import hu.zsmessage.data.AvatarStyle
import hu.zsmessage.data.numberKey
import hu.zsmessage.mms.MmsTransport
import hu.zsmessage.sms.Conversation
import hu.zsmessage.sms.Message
import hu.zsmessage.sms.MessageNotifications
import hu.zsmessage.sms.SmsEvents
import hu.zsmessage.sms.SmsRepository
import hu.zsmessage.sms.SmsSender
import hu.zsmessage.ui.AvatarDefault
import hu.zsmessage.ui.LocalAvatarDefault
import hu.zsmessage.ui.screens.ConversationListScreen
import hu.zsmessage.ui.screens.ConversationUi
import hu.zsmessage.ui.screens.NewMessageScreen
import hu.zsmessage.ui.screens.SettingsScreen
import hu.zsmessage.ui.screens.ThreadScreen
import hu.zsmessage.ui.theme.OneUi
import hu.zsmessage.ui.theme.ZsPhoneTheme
import hu.zsmessage.util.applyRefreshRate
import hu.zsmessage.util.readSquarePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Navigációs célok (veremszerűen, animálva). */
sealed interface Route {
    data class Thread(val threadId: Long?, val address: String, val draft: String = "") : Route
    data class New(val draft: String = "") : Route
    data object Settings : Route
    data object Spam : Route
}

class MainActivity : ComponentActivity() {

    private var openRequest by mutableStateOf<Route?>(null)
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        SettingsStore.init(this)
        hu.zsmessage.data.ChatStyles.init(this)
        hu.zsmessage.data.SpamFilter.init(this)
        MessageNotifications.ensureChannels(this)
        hu.zsmessage.data.QuickShortcuts.init(this, MainActivity::class.java)
        handleIntent(intent)
        setContent {
            val settings by SettingsStore.state.collectAsStateWithLifecycle()
            val sysDark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // közös téma: a téma dönti el a sötét/világos módot (Pixel: a rendszer szerint)
            val flowTheme = hu.zsmessage.ui.FlowTheme.of(settings.flowTheme)
            val dark = flowTheme.spec?.let { sp -> if (sp.dynamic) sysDark else sp.dark } ?: sysDark
            LaunchedEffect(settings.highRefreshRate) { applyRefreshRate(settings.highRefreshRate) }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            ZsPhoneTheme(dark = dark, accent = settings.accent, flow = flowTheme) {
                CompositionLocalProvider(
                    LocalAvatarDefault provides AvatarDefault(settings.avatarStyle, settings.customAvatarPath),
                    hu.zsmessage.ui.LocalDepth provides (settings.depth && flowTheme == hu.zsmessage.ui.FlowTheme.CUSTOM),
                    hu.zsmessage.ui.LocalBubbleStyle provides (flowTheme.spec?.bubbleStyle() ?: settings.bubbleStyle),
                    hu.zsmessage.ui.LocalGlassBlur provides settings.glassBlur / 100f,
                ) {
                    MessagesApp(openRequest, resumeTick, onRequestConsumed = { openRequest = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        // Ikon hosszú nyomására megjelenő névjegy-gyorsfunkció → beszélgetés megnyitása
        if (i.action == hu.zsmessage.data.QuickShortcuts.ACTION) {
            val number = i.getStringExtra(hu.zsmessage.data.QuickShortcuts.EXTRA_NUMBER).orEmpty()
            if (number.isNotBlank()) openRequest = Route.Thread(null, number)
            i.setAction(null)
            return
        }
        val threadId = i.getLongExtra(MessageNotifications.EXTRA_THREAD_ID, -1)
        if (threadId >= 0) {
            openRequest = Route.Thread(threadId, i.getStringExtra(MessageNotifications.EXTRA_ADDRESS).orEmpty())
            return
        }
        val data = i.data
        val body = i.getStringExtra("sms_body") ?: i.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (data != null && data.scheme in setOf("sms", "smsto", "mms", "mmsto")) {
            val address = Uri.decode(data.schemeSpecificPart.orEmpty().substringBefore('?')).trim()
            openRequest = if (address.isNotBlank()) Route.Thread(null, address.split(',', ';').first().trim(), body)
            else Route.New(body)
        } else if (i.action == Intent.ACTION_SEND && body.isNotBlank()) {
            openRequest = Route.New(body)
        }
    }
}

@Composable
private fun MessagesApp(openRequest: Route?, resumeTick: Int, onRequestConsumed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by SettingsStore.state.collectAsStateWithLifecycle()
    val smsTick by SmsEvents.tick.collectAsStateWithLifecycle()

    var isDefault by remember { mutableStateOf(isDefaultSmsApp(context)) }
    var permTick by remember { mutableIntStateOf(0) }
    var contacts by remember { mutableStateOf(emptyList<Contact>()) }
    var conversations by remember { mutableStateOf(emptyList<Conversation>()) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.READ_SMS)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++ }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = isDefaultSmsApp(context)
        permLauncher.launch(permissions)
    }
    val requestRole = {
        val rm = context.getSystemService(RoleManager::class.java)
        roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
    }
    LaunchedEffect(Unit) { if (!isDefault) requestRole() else permLauncher.launch(permissions) }

    // Rendszerszintű változások (más app, szinkron) figyelése
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = SmsEvents.bump()
        }
        runCatching { context.contentResolver.registerContentObserver(Telephony.MmsSms.CONTENT_URI, true, observer) }
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    LaunchedEffect(resumeTick, permTick) {
        isDefault = isDefaultSmsApp(context)
        contacts = withContext(Dispatchers.IO) { ContactsRepository.load(context) }
    }
    LaunchedEffect(resumeTick, permTick, smsTick) {
        conversations = withContext(Dispatchers.IO) { SmsRepository.conversations(context) }
    }
    val index = remember(contacts) { ContactsRepository.index(contacts) }
    val convUi = remember(conversations, index) {
        conversations.map { c ->
            val people = c.addresses.map { a -> a to index[numberKey(a)] }
            val title = people.joinToString(", ") { (a, ct) -> ct?.name ?: a }.ifBlank { "Ismeretlen" }
            ConversationUi(
                threadId = c.threadId,
                address = c.addresses.firstOrNull().orEmpty(),
                title = title,
                photoUri = if (people.size == 1) people.first().second?.photoUri else null,
                snippet = c.snippet,
                date = c.date,
                unread = c.unread,
                isGroup = c.addresses.size > 1,
            )
        }
    }

    // ---- spam: a kiszűrt beszélgetések külön mappában ----
    val spamThreads by hu.zsmessage.data.SpamFilter.threads.collectAsStateWithLifecycle()
    val inboxConv = remember(convUi, spamThreads) { convUi.filter { it.threadId !in spamThreads } }
    val spamConv = remember(convUi, spamThreads) { convUi.filter { it.threadId in spamThreads } }

    // ---- navigációs verem ----
    val routes = remember { mutableStateListOf<Route>() }
    LaunchedEffect(openRequest) {
        openRequest?.let {
            routes.clear(); routes += it
            onRequestConsumed()
        }
    }
    BackHandler(enabled = routes.isNotEmpty()) { routes.removeAt(routes.lastIndex) }
    val pop: () -> Unit = { if (routes.isNotEmpty()) routes.removeAt(routes.lastIndex) }

    // saját alapértelmezett névjegykép
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bytes = readSquarePhoto(context, uri) ?: return@withContext null
                context.filesDir.listFiles { f -> f.name.startsWith("default_avatar_") }?.forEach { it.delete() }
                val f = java.io.File(context.filesDir, "default_avatar_${System.currentTimeMillis()}.jpg")
                f.writeBytes(bytes); f.absolutePath
            }
            if (path != null) SettingsStore.update { it.copy(avatarStyle = AvatarStyle.CUSTOM, customAvatarPath = path) }
        }
    }

    Box(Modifier.fillMaxSize().themedBackground()) {
        // ---- beszélgetéslista (mindig komponálva, így a görgetés megmarad) ----
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (!isDefault) DefaultBanner(requestRole)
            Box(Modifier.weight(1f)) {
                ConversationListScreen(
                    conversations = inboxConv,
                    spamCount = spamConv.size,
                    onOpenSpam = { routes += Route.Spam },
                    swipeEnabled = settings.swipeActions,
                    onOpen = { c -> routes += Route.Thread(c.threadId, c.address) },
                    onCall = { c -> dial(context, c.address) },
                    onDelete = { c -> scope.launch(Dispatchers.IO) { SmsRepository.deleteThread(context, c.threadId) } },
                    onMarkRead = { c -> scope.launch(Dispatchers.IO) { SmsRepository.markRead(context, c.threadId) } },
                    onMarkAllRead = { scope.launch(Dispatchers.IO) { SmsRepository.markAllRead(context) } },
                    onCompose = { routes += Route.New() },
                    onSettings = { routes += Route.Settings },
                    composeStyle = settings.composeButton,
                )
            }
        }

        // ---- rétegek: beszélgetés, új üzenet, beállítások ----
        AnimatedContent(
            targetState = routes.size to routes.lastOrNull(),
            transitionSpec = {
                val push = targetState.first >= initialState.first
                val t = if (push) {
                    (slideInHorizontally(tween(300)) { it } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(300)) { -it / 5 } + fadeOut(tween(250)))
                } else {
                    (slideInHorizontally(tween(300)) { -it / 5 } + fadeIn(tween(250))) togetherWith
                        (slideOutHorizontally(tween(280)) { it } + fadeOut(tween(220)))
                }
                t.targetContentZIndex = if (push) 1f else 0f
                t
            },
            contentKey = { it.second },
            label = "routes",
            modifier = Modifier.fillMaxSize(),
        ) { (_, r) ->
            when (r) {
                null -> Box(Modifier.fillMaxSize())
                is Route.Thread -> OverlayPage {
                    ThreadRoute(r, index, smsTick, onBack = pop, onForward = { m -> routes += Route.New(m.body) })
                }
                is Route.New -> OverlayPage {
                    NewMessageScreen(
                        contacts = contacts,
                        onBack = pop,
                        onPick = { address ->
                            if (routes.isNotEmpty()) routes.removeAt(routes.lastIndex)
                            routes += Route.Thread(null, address, r.draft)
                        },
                    )
                }
                Route.Spam -> OverlayPage {
                    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
                    hu.zsmessage.ui.screens.SpamFolderScreen(
                        conversations = spamConv,
                        reasons = spamThreads,
                        onBack = pop,
                        onOpen = { c -> routes += Route.Thread(c.threadId, c.address) },
                        onNotSpam = { c ->
                            hu.zsmessage.data.SpamFilter.notSpam(context, c.threadId, c.address)
                            toast("Visszakerült a beszélgetések közé")
                        },
                        onBlock = { c ->
                            val ok = hu.zsmessage.data.SpamCore.block(context, c.address)
                            toast(if (ok) "Feladó tiltva (SMS és hívás)" else "A tiltás nem sikerült")
                        },
                        onDelete = { c ->
                            hu.zsmessage.data.SpamFilter.forget(context, c.threadId)
                            scope.launch(Dispatchers.IO) { SmsRepository.deleteThread(context, c.threadId) }
                        },
                        onDeleteAll = {
                            val ids = spamConv.map { it.threadId }
                            ids.forEach { hu.zsmessage.data.SpamFilter.forget(context, it) }
                            scope.launch(Dispatchers.IO) { ids.forEach { SmsRepository.deleteThread(context, it) } }
                            pop()
                        },
                    )
                }
                Route.Settings -> OverlayPage {
                    SettingsScreen(
                        settings = settings,
                        isDefaultApp = isDefault,
                        versionName = BuildConfig.VERSION_NAME,
                        onChange = { SettingsStore.update(it) },
                        onRequestDefault = requestRole,
                        onBack = pop,
                        onPickDefaultAvatar = {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onOpenNotificationSettings = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Egy beszélgetés betöltése és megjelenítése. */
@Composable
private fun ThreadRoute(
    r: Route.Thread,
    index: Map<String, Contact>,
    smsTick: Int,
    onBack: () -> Unit,
    onForward: (Message) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val settings by SettingsStore.state.collectAsStateWithLifecycle()
    var threadId by remember { mutableStateOf(r.threadId) }
    var messages by remember { mutableStateOf(emptyList<Message>()) }
    val attachments = remember { mutableStateListOf<Uri>() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        attachments += uris.filter { it !in attachments }.take(5 - attachments.size)
    }

    LaunchedEffect(r) {
        if (threadId == null && r.address.isNotBlank()) {
            threadId = withContext(Dispatchers.IO) { runCatching { SmsRepository.threadIdFor(context, r.address) }.getOrNull() }
        }
    }
    LaunchedEffect(threadId, smsTick) {
        val id = threadId ?: return@LaunchedEffect
        messages = withContext(Dispatchers.IO) { SmsRepository.messages(context, id) }
        if (messages.any { !it.read && !it.outgoing }) withContext(Dispatchers.IO) { SmsRepository.markRead(context, id) }
        else MessageNotifications.cancel(context, id)
    }
    val address = r.address.ifBlank { messages.firstOrNull { it.address.isNotBlank() }?.address.orEmpty() }
    val contact = index[numberKey(address)]
    // névjegyenkénti egyedi beszélgetés-megjelenés (ha nincs, a közös)
    val chatStyles by hu.zsmessage.data.ChatStyles.state.collectAsStateWithLifecycle()
    val ownStyle = if (address.isBlank()) null else chatStyles[hu.zsmessage.data.ChatStyles.key(address)]
    var customizing by remember { mutableStateOf(false) }
    // spam: csak ismeretlen, egyéni feladónál
    val spamThreads by hu.zsmessage.data.SpamFilter.threads.collectAsStateWithLifecycle()
    val spamReasons = threadId?.let { spamThreads[it] }.orEmpty()
    var spamMenu by remember { mutableStateOf(false) }

    CompositionLocalProvider(hu.zsmessage.ui.LocalBubbleStyle provides (ownStyle ?: hu.zsmessage.ui.FlowTheme.of(settings.flowTheme).spec?.bubbleStyle() ?: settings.bubbleStyle)) {
    ThreadScreen(
        onSpam = if (address.isBlank() || contact != null || address.contains(',')) null else ({ spamMenu = true }),
        spamReasons = spamReasons,
        onCustomize = if (address.isBlank()) null else ({ customizing = true }),
        title = contact?.name ?: address.ifBlank { "Új beszélgetés" },
        address = address,
        photoUri = contact?.photoUri,
        messages = messages,
        bubbleTextSp = settings.bubbleSize.sp,
        enterToSend = settings.enterToSend,
        showDelivery = settings.deliveryReports,
        initialDraft = r.draft,
        glass = settings.glassInput,
        attachments = attachments.map { it.toString() },
        onBack = onBack,
        onCall = if (address.isNotBlank()) ({ dial(context, address) }) else null,
        onSend = { text ->
            when {
                address.isBlank() -> Toast.makeText(context, "Nincs címzett", Toast.LENGTH_SHORT).show()
                attachments.isNotEmpty() -> {
                    MmsTransport.send(context, address, text, attachments.toList())
                    attachments.clear()
                }
                else -> SmsSender.send(context, address, text)
            }
        },
        onAddAttachment = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemoveAttachment = { i -> if (i in attachments.indices) attachments.removeAt(i) },
        onCopy = { list ->
            clipboard.setText(AnnotatedString(list.joinToString("\n") { it.body }))
            Toast.makeText(context, if (list.size > 1) "${list.size} üzenet másolva" else "Másolva", Toast.LENGTH_SHORT).show()
        },
        onShare = { list ->
            runCatching {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, list.joinToString("\n") { it.body }),
                        "Megosztás",
                    )
                )
            }
        },
        onForward = onForward,
        onDelete = { list -> scope.launch(Dispatchers.IO) { list.forEach { SmsRepository.deleteMessage(context, it) } } },
        onRetry = { m ->
            if (m.isMms) MmsTransport.resend(context, m.id, address)
            else SmsSender.resend(context, m.copy(address = m.address.ifBlank { address }))
        },
    )
    }
    if (spamMenu) {
        val id = threadId
        val blocked = remember(address) { hu.zsmessage.data.SpamCore.isBlocked(context, address) }
        fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
        hu.zsmessage.ui.MenuPopup(
            title = address,
            items = listOfNotNull(
                if (spamReasons.isNotEmpty() && id != null) hu.zsmessage.ui.MenuItem("Nem spam") {
                    hu.zsmessage.data.SpamFilter.notSpam(context, id, address); toast("Visszakerült a beszélgetések közé")
                } else if (id != null) hu.zsmessage.ui.MenuItem("Spamnek jelölés", danger = true) {
                    hu.zsmessage.data.SpamCore.setMarked(context, address, true)
                    hu.zsmessage.data.SpamFilter.mark(context, id, listOf("Spamnek jelölve"))
                    toast("A beszélgetés a Spam mappába került")
                } else null,
                if (blocked) hu.zsmessage.ui.MenuItem("Tiltás feloldása") {
                    if (hu.zsmessage.data.SpamCore.unblock(context, address)) toast("Tiltás feloldva")
                } else hu.zsmessage.ui.MenuItem("Feladó tiltása", danger = true) {
                    toast(if (hu.zsmessage.data.SpamCore.block(context, address)) "Feladó tiltva (SMS és hívás)" else "A tiltás nem sikerült")
                },
            ),
            onDismiss = { spamMenu = false },
        )
    }
    if (customizing) {
        hu.zsmessage.ui.screens.ChatStyleDialog(
            name = contact?.name ?: address,
            imageKey = hu.zsmessage.data.ChatStyles.key(address),
            own = ownStyle,
            global = settings.bubbleStyle,
            onSet = { hu.zsmessage.data.ChatStyles.set(context, address, it) },
            onClose = { customizing = false },
        )
    }
}

@Composable
private fun OverlayPage(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .themedBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) { content() }
}

@Composable
private fun DefaultBanner(onClick: () -> Unit) {
    Column(
        Modifier
            .padding(12.dp)
            .fillMaxWidth()
            .surfaceCard(OneUi.CardRadius)
            .padding(20.dp)
    ) {
        Text("Legyen ez az alapértelmezett üzenetküldő", fontSize = 16.sp, fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text("SMS fogadásához és küldéséhez a FlowMessage-et alapértelmezett SMS-alkalmazásként kell beállítani.",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onClick, modifier = Modifier.align(Alignment.End)) { Text("Beállítás") }
    }
}

private fun isDefaultSmsApp(context: android.content.Context): Boolean =
    context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)

private fun dial(context: android.content.Context, number: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
