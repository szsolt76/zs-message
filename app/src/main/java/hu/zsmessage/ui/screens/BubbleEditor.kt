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
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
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
        BubblePreview(style)
        Spacer(Modifier.height(16.dp))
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

private val OUT_COLORS = listOf(0L, 0xFF0A7CFF, 0xFF21AA5B, 0xFF7C5CFF, 0xFFE0457B, 0xFFE86F00, 0xFF00A6B4, 0xFF4A5568)
private val SECOND_COLORS = listOf(0L, 0xFF7C5CFF, 0xFFE0457B, 0xFF3E91FF, 0xFF21AA5B, 0xFFE86F00)
private val IN_COLORS = listOf(0L, 0xFFFFFFFF, 0xFFE8ECF2, 0xFFE2EEFF, 0xFFE6F6EC, 0xFFFFECE2, 0xFF2C2C32, 0xFF1E2A40, 0xFF3C2846)
private val GRADIENTS = listOf(
    0xFF22344A to 0xFF0E1620, 0xFF3C2870 to 0xFF0F0C1E, 0xFF14647A to 0xFF080C1A,
    0xFF6E2A4A to 0xFF140814, 0xFF2E5A3A to 0xFF0A140E, 0xFFF4F4F6 to 0xFFDDE0E8,
)
private val TINTS = listOf(0L, 0xFF3E91FF, 0xFF7C5CFF, 0xFFE86F00, 0xFF21B45B, 0xFF000000)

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
    Column(Modifier.fillMaxWidth()) {
        BubblePreview(style)
        EditorSection("Forma") {
            ChipRow(BubbleShape.entries.map { it.label }, style.shape.ordinal) { set(style.copy(shape = BubbleShape.entries[it])) }
        }
        EditorSection("Kimenő buborék") {
            Label("Szín (az első: a téma színe)")
            Swatches(OUT_COLORS, style.outColor, allowNone = true) { set(style.copy(outColor = it)) }
            Label("Színátmenet második színe")
            Swatches(SECOND_COLORS, style.outColor2, allowNone = true) { set(style.copy(outColor2 = it)) }
        }
        EditorSection("Bejövő buborék") {
            Label("Szín (az első: a téma színe)")
            Swatches(IN_COLORS, style.inColor, allowNone = true) { set(style.copy(inColor = it)) }
        }
        EditorSection("Beszélgetés háttere") {
            val kinds = listOf(BgKind.DEFAULT, BgKind.GRADIENT, BgKind.SOLID, BgKind.BUILTIN, BgKind.CUSTOM)
            ChipRow(kinds.map { it.label }, kinds.indexOf(style.bg.kind).coerceAtLeast(0)) { i ->
                val k = kinds[i]
                if (k == BgKind.CUSTOM && style.bg.customPath == null) {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } else setBg(style.bg.copy(kind = k))
            }
            when (style.bg.kind) {
                BgKind.BUILTIN -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    BuiltinBackgrounds.all.forEach { (id, label) ->
                        val sel = style.bg.builtin == id
                        Column(
                            Modifier.padding(end = 10.dp).clickable { setBg(style.bg.copy(builtin = id)) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BackgroundThumb(
                                BgSpec(kind = BgKind.BUILTIN, builtin = id, blur = 0, dim = 0), null,
                                Modifier.size(64.dp, 96.dp).clip(RoundedCornerShape(12.dp)).then(
                                    if (sel) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier
                                ),
                            )
                            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                BgKind.GRADIENT -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    GRADIENTS.forEach { (a, b) ->
                        val sel = style.bg.color1 == a && style.bg.color2 == b
                        Box(
                            Modifier.padding(end = 10.dp).size(44.dp, 64.dp).clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(Color(a), Color(b))))
                                .then(if (sel) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
                                .clickable { setBg(style.bg.copy(color1 = a, color2 = b)) }
                        )
                    }
                }
                BgKind.SOLID -> Swatches(GRADIENTS.map { it.first } + IN_COLORS.drop(1), style.bg.color1) { setBg(style.bg.copy(color1 = it)) }
                BgKind.CUSTOM -> Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(14.dp))
                        .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Másik kép választása", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
                }
                else -> Unit
            }
            if (style.bg.kind == BgKind.BUILTIN || style.bg.kind == BgKind.CUSTOM) {
                PercentSlider("Homályosítás", style.bg.blur) { setBg(style.bg.copy(blur = it)) }
                PercentSlider("Átlátszóság", style.bg.opacity) { setBg(style.bg.copy(opacity = it)) }
            }
            if (style.bg.kind != BgKind.DEFAULT) {
                PercentSlider("Sötétítés", style.bg.dim) { setBg(style.bg.copy(dim = it)) }
                Label("Színezés")
                Swatches(TINTS, style.bg.tint, allowNone = true) { setBg(style.bg.copy(tint = it)) }
            }
        }
        Spacer(Modifier.height(24.dp))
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

// ---------- apró építőelemek ----------

@Composable
private fun EditorSection(title: String, content: @Composable () -> Unit) {
    Text(
        title, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 28.dp, top = 18.dp, bottom = 8.dp),
    )
    Column(
        Modifier
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .fillMaxWidth()
            .surfaceCard(26.dp)
            .padding(vertical = 8.dp)
    ) { content() }
}

@Composable
private fun Label(text: String) {
    Text(
        text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Text(
                o, fontSize = 14.sp,
                color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Swatches(colors: List<Long>, selected: Long, allowNone: Boolean = false, onSelect: (Long) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        colors.forEach { c ->
            val sel = c == selected
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .then(if (sel) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(if (c == 0L && allowNone) MaterialTheme.colorScheme.surfaceVariant else Color(c))
                    .border(0.7.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable { onSelect(c) },
                contentAlignment = Alignment.Center,
            ) {
                if (c == 0L && allowNone) Icon(Icons.Filled.Close, "Nincs", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun PercentSlider(label: String, value: Int, onValue: (Int) -> Unit) =
    ValueSlider(label, value, 0, 100, "$value%", onValue)

@Composable
private fun ValueSlider(label: String, value: Int, min: Int, max: Int, valueText: String, onValue: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(valueText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValue(it.toInt()) },
            valueRange = min.toFloat()..max.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

@Composable
private fun SwitchLineUnused(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
