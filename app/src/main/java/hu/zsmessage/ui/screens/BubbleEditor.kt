package hu.zsmessage.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import hu.zsmessage.ui.SettingsActionRow
import hu.zsmessage.ui.SettingsColorPicker
import hu.zsmessage.ui.SettingsDivider
import hu.zsmessage.ui.SettingsRadioList
import hu.zsmessage.ui.SettingsSection
import hu.zsmessage.ui.SettingsSliderRow
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.zsmessage.data.BubbleShape
import hu.zsmessage.data.BubbleStyle
import hu.zsmessage.data.MessageThemes
import hu.zsmessage.ui.BgKind
import hu.zsmessage.ui.BgSpec
import hu.zsmessage.ui.BackgroundThumb
import hu.zsmessage.ui.BuiltinBackgrounds
import hu.zsmessage.ui.ScreenBackground
import hu.zsmessage.ui.TAIL_WIDTH
import hu.zsmessage.ui.bubbleBrush
import hu.zsmessage.ui.bubbleShape
import hu.zsmessage.ui.bubbleTextColor
import hu.zsmessage.ui.surfaceCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Beszélgetés-előnézet a megadott stílussal (háttérrel együtt). */
@Composable
fun BubblePreview(style: BubbleStyle, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(26.dp)),
    ) {
        if (style.bg.kind != BgKind.DEFAULT) ScreenBackground(style.bg, null, SolidColor(MaterialTheme.colorScheme.background))
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SampleBubble(style, false, "Szia! Ráérsz holnap?", true)
            SampleBubble(style, true, "Persze, mikor?", true)
            SampleBubble(style, false, "9-kor a kávézóban?", true)
            SampleBubble(style, true, "Jó, ott leszek!", true)
        }
    }
}

@Composable
private fun SampleBubble(style: BubbleStyle, out: Boolean, text: String, first: Boolean) {
    val shape = bubbleShape(style, out, first)
    val tail = style.shape == BubbleShape.TAIL
    val outline = style.shape == BubbleShape.OUTLINE && !out
    Box(Modifier.fillMaxWidth(), contentAlignment = if (out) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            text, color = bubbleTextColor(style, out), fontSize = 15.sp,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .clip(shape)
                .background(bubbleBrush(style, out))
                .then(if (outline) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), shape) else Modifier)
                .padding(start = if (tail && !out) TAIL_WIDTH else 0.dp, end = if (tail && out) TAIL_WIDTH else 0.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun MessageThemesContent(style: BubbleStyle, onChange: (BubbleStyle) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Egy téma beállítja a beszélgetés hátterét és a buborékokat. Utána minden tovább szerkeszthető.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
        )
        var testing by remember { mutableStateOf(false) }
        if (testing) ChatTestScreen(style) { testing = false }
        BubblePreview(style)
        SettingsSection("Kipróbálás") {
            SettingsActionRow(Icons.Outlined.PlayCircle, "Tesztbeszélgetés a kiválasztott témával") { testing = true }
        }
        Spacer(Modifier.height(8.dp))
        MessageThemes.all.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    val sel = style.themeId == t.id
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { onChange(t.style) }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .then(if (sel) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier),
                        ) {
                            if (t.style.bg.kind != BgKind.DEFAULT) BackgroundThumb(t.style.bg, null, Modifier.fillMaxSize())
                            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(false to 0.62f, true to 0.5f, false to 0.45f, true to 0.66f).forEach { (out, w) ->
                                    Box(Modifier.fillMaxWidth(), contentAlignment = if (out) Alignment.CenterEnd else Alignment.CenterStart) {
                                        Box(
                                            Modifier.fillMaxWidth(w).height(16.dp)
                                                .clip(bubbleShape(t.style, out, true))
                                                .background(bubbleBrush(t.style, out))
                                        )
                                    }
                                }
                            }
                            if (t.hasImage) {
                                Box(
                                    Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp, vertical = 2.dp)
                                ) { Text("kép", fontSize = 9.sp, color = Color.White) }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            t.name, fontSize = 13.sp, textAlign = TextAlign.Center,
                            fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private val OUT_COLORS = listOf(
    0L to "Téma", 0xFF0A7CFF to "Kék", 0xFF21AA5B to "Zöld", 0xFF7C5CFF to "Lila",
    0xFFE0457B to "Rózsa", 0xFFE86F00 to "Narancs", 0xFF00A6B4 to "Türkiz", 0xFF4A5568 to "Grafit",
)
private val SECOND_COLORS = listOf(
    0L to "Nincs", 0xFF7C5CFF to "Lila", 0xFFE0457B to "Rózsa", 0xFF3E91FF to "Kék",
    0xFF21AA5B to "Zöld", 0xFFE86F00 to "Narancs", 0xFF00A6B4 to "Türkiz",
)
private val IN_COLORS = listOf(
    0L to "Téma", 0xFFFFFFFF to "Fehér", 0xFFE8ECF2 to "Szürke", 0xFFE2EEFF to "Égkék",
    0xFFE6F6EC to "Menta", 0xFFFFECE2 to "Barack", 0xFF2C2C32 to "Grafit", 0xFF1E2A40 to "Éjkék",
    0xFF3C2846 to "Szilva",
)
private val GRADIENTS = listOf(
    Triple(0xFF22344A, 0xFF0E1620, "Alap"), Triple(0xFF3C2870, 0xFF0F0C1E, "Lila"), Triple(0xFF14647A, 0xFF080C1A, "Tenger"),
    Triple(0xFF6E2A4A, 0xFF140814, "Bor"), Triple(0xFF2E5A3A, 0xFF0A140E, "Erdő"), Triple(0xFFF4F4F6, 0xFFDDE0E8, "Világos"),
)
private val SOLIDS = listOf(
    0xFFF4F4F6 to "Világos", 0xFFE8ECF2 to "Szürke", 0xFFE2EEFF to "Égkék", 0xFFFFECE2 to "Barack",
    0xFF101014 to "Fekete", 0xFF1E2A40 to "Éjkék", 0xFF2A1E40 to "Szilva", 0xFF1E3A2E to "Fenyő",
)
private val TINTS = listOf(
    0L to "Nincs", 0xFF3E91FF to "Kék", 0xFF7C5CFF to "Lila", 0xFFE86F00 to "Narancs",
    0xFF21B45B to "Zöld", 0xFFEC6EA0 to "Rózsa", 0xFF000000 to "Fekete",
)

@Composable
fun BubbleEditor(style: BubbleStyle, onChange: (BubbleStyle) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun set(s: BubbleStyle) = onChange(s.copy(themeId = null))
    fun setBg(b: BgSpec) = set(style.copy(bg = b))
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) { copyBackground(context, uri, "chat") }
            if (path != null) setBg(style.bg.copy(kind = BgKind.CUSTOM, customPath = path))
        }
    }
    fun pickImage() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    var testing by remember { mutableStateOf(false) }
    if (testing) ChatTestScreen(style) { testing = false }
    Column(Modifier.fillMaxWidth()) {
        BubblePreview(style)
        SettingsSection("Kipróbálás") {
            SettingsActionRow(Icons.Outlined.PlayCircle, "Tesztbeszélgetés megnyitása") { testing = true }
        }
        SettingsSection("Forma") {
            SettingsRadioList(BubbleShape.entries.map { it.label }, style.shape.ordinal) { set(style.copy(shape = BubbleShape.entries[it])) }
        }
        SettingsSection("Kimenő buborék színe") {
            SettingsColorPicker(OUT_COLORS, style.outColor) { set(style.copy(outColor = it)) }
        }
        SettingsSection("Kimenő színátmenet második színe") {
            SettingsColorPicker(SECOND_COLORS, style.outColor2) { set(style.copy(outColor2 = it)) }
        }
        SettingsSection("Bejövő buborék színe") {
            SettingsColorPicker(IN_COLORS, style.inColor) { set(style.copy(inColor = it)) }
        }
        val kinds = listOf(BgKind.DEFAULT, BgKind.GRADIENT, BgKind.SOLID, BgKind.BUILTIN, BgKind.CUSTOM)
        SettingsSection("Beszélgetés háttere") {
            SettingsRadioList(kinds.map { it.label }, kinds.indexOf(style.bg.kind).coerceAtLeast(0)) { i ->
                val k = kinds[i]
                if (k == BgKind.CUSTOM && style.bg.customPath == null) pickImage() else setBg(style.bg.copy(kind = k))
            }
        }
        when (style.bg.kind) {
            BgKind.BUILTIN -> SettingsSection("Háttérkép") { BuiltinPicker(style.bg.builtin) { setBg(style.bg.copy(builtin = it)) } }
            BgKind.GRADIENT -> SettingsSection("Színátmenet") {
                GradientPicker(style.bg.color1, style.bg.color2) { a, b -> setBg(style.bg.copy(color1 = a, color2 = b)) }
            }
            BgKind.SOLID -> SettingsSection("Szín") { SettingsColorPicker(SOLIDS, style.bg.color1) { setBg(style.bg.copy(color1 = it)) } }
            BgKind.CUSTOM -> SettingsSection("Saját kép") {
                SettingsActionRow(Icons.Outlined.AddPhotoAlternate, "Másik kép választása") { pickImage() }
            }
            else -> Unit
        }
        if (style.bg.kind != BgKind.DEFAULT) {
            SettingsSection("Háttér hatásai") {
                if (style.bg.kind == BgKind.BUILTIN || style.bg.kind == BgKind.CUSTOM) {
                    SettingsSliderRow("Homályosítás", style.bg.blur, 0, 100, { "$it%" }, "Éles", "Homályos") { setBg(style.bg.copy(blur = it)) }
                    SettingsDivider()
                    SettingsSliderRow("Átlátszóság", style.bg.opacity, 0, 100, { "$it%" }, "Áttetsző", "Teljesen látszik") { setBg(style.bg.copy(opacity = it)) }
                    SettingsDivider()
                }
                SettingsSliderRow("Sötétítés", style.bg.dim, 0, 100, { "$it%" }, "Nincs", "Sötét") { setBg(style.bg.copy(dim = it)) }
            }
            SettingsSection("Színezés") { SettingsColorPicker(TINTS, style.bg.tint) { setBg(style.bg.copy(tint = it)) } }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BuiltinPicker(selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.padding(8.dp)) {
        BuiltinBackgrounds.all.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (id, label) ->
                    val sel = selected == id
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onSelect(id) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            BackgroundThumb(
                                BgSpec(kind = BgKind.BUILTIN, builtin = id, blur = 0, dim = 0), null,
                                Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).then(
                                    if (sel) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)) else Modifier
                                ),
                            )
                            if (sel) Box(
                                Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            label, fontSize = 12.sp, maxLines = 1,
                            color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun GradientPicker(c1: Long, c2: Long, onSelect: (Long, Long) -> Unit) {
    Column(Modifier.padding(8.dp)) {
        GRADIENTS.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (a, b, label) ->
                    val sel = c1 == a && c2 == b
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onSelect(a, b) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.verticalGradient(listOf(Color(a), Color(b))))
                                .then(if (sel) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (sel) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(label, fontSize = 12.sp, color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Kiválasztott kép bemásolása (lekicsinyítve) az app saját tárhelyére. */
private fun copyBackground(context: Context, uri: Uri, tag: String): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 3200) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    context.filesDir.listFiles { f -> f.name.startsWith("bg_${tag}_") }?.forEach { it.delete() }
    val f = File(context.filesDir, "bg_${tag}_${System.currentTimeMillis()}.jpg")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    bmp.recycle()
    f.absolutePath
}.getOrNull()
