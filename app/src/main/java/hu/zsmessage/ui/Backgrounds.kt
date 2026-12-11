package hu.zsmessage.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Háttér típusa (hívás-/csörgésképernyő, beszélgetés). */
enum class BgKind(val label: String) {
    DEFAULT("Alapértelmezett"),
    BLURRED_PHOTO("Elmosott névjegykép"),
    GRADIENT("Színátmenet"),
    SOLID("Egyszínű"),
    BUILTIN("Beépített kép"),
    CUSTOM("Saját kép"),
}

/**
 * Háttér-beállítás. [blur], [opacity] és [dim] 0–100: homályosítás, a kép átlátszatlansága
 * (100 = teljesen látszik) és sötétítés. [tint] = színezés (0 = nincs).
 */
data class BgSpec(
    val kind: BgKind = BgKind.DEFAULT,
    val color1: Long = 0xFF22344A,
    val color2: Long = 0xFF0E1620,
    val builtin: String = "SUNSET",
    val customPath: String? = null,
    val blur: Int = 40,
    val opacity: Int = 100,
    val dim: Int = 30,
    val tint: Long = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("kind", kind.name).put("c1", color1).put("c2", color2).put("builtin", builtin)
        .put("custom", customPath ?: "").put("blur", blur).put("opacity", opacity).put("dim", dim).put("tint", tint)

    companion object {
        fun fromJson(o: JSONObject?): BgSpec {
            if (o == null) return BgSpec()
            return BgSpec(
                kind = runCatching { BgKind.valueOf(o.optString("kind")) }.getOrDefault(BgKind.DEFAULT),
                color1 = o.optLong("c1", 0xFF22344A),
                color2 = o.optLong("c2", 0xFF0E1620),
                builtin = o.optString("builtin", "SUNSET"),
                customPath = o.optString("custom").ifBlank { null },
                blur = o.optInt("blur", 40),
                opacity = o.optInt("opacity", 100),
                dim = o.optInt("dim", 30),
                tint = o.optLong("tint", 0),
            )
        }
    }
}

/**
 * Az apphoz tartozó, kódból generált háttérképek (internet nélkül is elérhetők).
 * Első használatkor elkészülnek és a gyorsítótárba kerülnek.
 */
object BuiltinBackgrounds {
    val all = listOf(
        "SUNSET" to "Naplemente",
        "OCEAN" to "Óceán",
        "FOREST" to "Erdő",
        "AURORA" to "Sarki fény",
        "CITY" to "Városi éj",
        "BOKEH" to "Bokeh",
        "GLASSY" to "Liquid Glass",
    )

    fun label(id: String) = all.firstOrNull { it.first == id }?.second ?: id

    fun file(context: Context, id: String): File {
        val f = File(context.cacheDir, "bg_v1_$id.jpg")
        if (!f.exists() || f.length() == 0L) {
            val bmp = render(id, 720, 1560)
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
        }
        return f
    }

    private fun c(v: Long) = v.toInt()

    private fun grad(canvas: Canvas, w: Int, h: Int, colors: IntArray, stops: FloatArray) {
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), colors, stops, Shader.TileMode.CLAMP) }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    private fun poly(canvas: Canvas, color: Int, vararg pts: Float) {
        val path = Path()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }
        path.close()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    fun render(id: String, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val W = w.toFloat()
        val H = h.toFloat()
        val aa = Paint(Paint.ANTI_ALIAS_FLAG)
        when (id) {
            "SUNSET" -> {
                grad(cv, w, h, intArrayOf(c(0xFF281E50), c(0xFFF0785A), c(0xFFFFBE78), c(0xFF1E1937)), floatArrayOf(0f, 0.45f, 0.6f, 1f))
                aa.color = c(0xFFFFE1A0); cv.drawCircle(W * 0.5f, H * 0.5f, W * 0.16f, aa)
                poly(cv, c(0xFF503264), 0f, H * 0.62f, W * 0.2f, H * 0.48f, W * 0.45f, H * 0.6f, W * 0.7f, H * 0.45f, W, H * 0.58f, W, H, 0f, H)
                poly(cv, c(0xFF281C3C), 0f, H * 0.75f, W * 0.3f, H * 0.62f, W * 0.6f, H * 0.74f, W, H * 0.66f, W, H, 0f, H)
            }
            "OCEAN" -> {
                grad(cv, w, h, intArrayOf(c(0xFF0A2850), c(0xFF146E96), c(0xFF051428)), floatArrayOf(0f, 0.5f, 1f))
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = W / 110f }
                for (k in 0 until 10) {
                    val y0 = H * (0.42f + k * 0.055f)
                    val a = H * 0.012f * (1 + k * 0.3f)
                    val path = Path()
                    var x = 0f
                    path.moveTo(0f, y0)
                    while (x <= W) { path.lineTo(x, y0 + a * sin(x / W * 2 * PI * 2 + k).toFloat()); x += W / 60f }
                    p.color = if (k % 2 == 0) c(0xFF3CA0C8) else c(0xFF78D2E6)
                    cv.drawPath(path, p)
                }
            }
            "FOREST" -> {
                grad(cv, w, h, intArrayOf(c(0xFFC8E1D2), c(0xFF5A9678), c(0xFF0F281E)), floatArrayOf(0f, 0.5f, 1f))
                val rnd = Random(3)
                listOf(c(0xFF46785F), c(0xFF285541), c(0xFF143226)).forEachIndexed { layer, col ->
                    val base = H * (0.5f + layer * 0.12f)
                    repeat(16) {
                        val x = (rnd.nextFloat() * 1.1f - 0.05f) * W
                        val th = H * (0.18f + rnd.nextFloat() * 0.12f)
                        val tw = th * 0.35f
                        poly(cv, col, x, base - th, x - tw, base + H * 0.02f, x + tw, base + H * 0.02f)
                    }
                    cv.drawRect(0f, base, W, H, Paint().apply { color = col })
                }
            }
            "AURORA" -> {
                grad(cv, w, h, intArrayOf(c(0xFF050A1E), c(0xFF0A142D)), floatArrayOf(0f, 1f))
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = W / 7f
                    maskFilter = BlurMaskFilter(W / 12f, BlurMaskFilter.Blur.NORMAL)
                }
                listOf(c(0xAA3CDCA0), c(0x9950A0FF), c(0x88AA5AFF)).forEachIndexed { k, col ->
                    val path = Path()
                    var x = 0f
                    path.moveTo(0f, H * (0.25f + 0.08f * k))
                    while (x <= W) { path.lineTo(x, H * (0.25f + 0.08f * k) + H * 0.06f * sin(x / W * 5 + k * 1.7f)); x += W / 80f }
                    p.color = col
                    cv.drawPath(path, p)
                }
                val rnd = Random(5)
                aa.color = c(0xFFE6E6FF)
                repeat(90) { cv.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * H * 0.7f, W / 400f + rnd.nextFloat() * W / 400f, aa) }
                poly(cv, c(0xFF050812), 0f, H * 0.85f, W * 0.3f, H * 0.78f, W * 0.55f, H * 0.86f, W * 0.8f, H * 0.8f, W, H * 0.86f, W, H, 0f, H)
            }
            "CITY" -> {
                grad(cv, w, h, intArrayOf(c(0xFF140F32), c(0xFF5A286E), c(0xFF0F0A19)), floatArrayOf(0f, 0.6f, 1f))
                val rnd = Random(9)
                var x = 0f
                val bld = Paint().apply { color = c(0xFF191428) }
                val win = Paint().apply { color = c(0xFFFFD278) }
                while (x < W) {
                    val bw = (0.06f + rnd.nextFloat() * 0.08f) * W
                    val bh = (0.15f + rnd.nextFloat() * 0.25f) * H
                    cv.drawRect(x, H * 0.75f - bh, x + bw, H, bld)
                    var wy = H * 0.75f - bh + 8
                    while (wy < H * 0.95f) {
                        var wx = x + 6
                        while (wx < x + bw - 6) {
                            if (rnd.nextFloat() < 0.35f) cv.drawRect(wx, wy, wx + W / 160f, wy + H / 200f, win)
                            wx += W / 50f
                        }
                        wy += H / 60f
                    }
                    x += bw + W * 0.01f
                }
            }
            "BOKEH" -> {
                grad(cv, w, h, intArrayOf(c(0xFF3C143C), c(0xFF0F0519)), floatArrayOf(0f, 1f))
                val rnd = Random(2)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(W / 60f, BlurMaskFilter.Blur.NORMAL) }
                val cols = intArrayOf(c(0x46FF78B4), c(0x46FFBE78), c(0x46A078FF))
                repeat(30) {
                    p.color = cols[rnd.nextInt(cols.size)]
                    cv.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * H, (0.04f + rnd.nextFloat() * 0.08f) * W, p)
                }
            }
            else -> { // GLASSY
                grad(cv, w, h, intArrayOf(c(0xFF508CFF), c(0xFFAA6EF0), c(0xFFFF96AA)), floatArrayOf(0f, 0.5f, 1f))
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.shader = RadialGradient(W * 0.2f, H * 0.28f, W * 0.55f, c(0x55FFFFFF), 0, Shader.TileMode.CLAMP)
                cv.drawCircle(W * 0.2f, H * 0.28f, W * 0.55f, p)
                p.shader = RadialGradient(W * 0.8f, H * 0.75f, W * 0.6f, c(0x44FFFFFF), 0, Shader.TileMode.CLAMP)
                cv.drawCircle(W * 0.8f, H * 0.75f, W * 0.6f, p)
            }
        }
        return bmp
    }
}

/**
 * Teljes képernyős háttér a [spec] szerint. [photo] = a névjegykép (elmosott módhoz),
 * [fallback] = az alapértelmezett háttér ecsetje.
 */
@Composable
fun ScreenBackground(spec: BgSpec, photo: String?, fallback: Brush, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // közös téma: az „Alapértelmezett” háttér helyett a téma rajzolata (szénszál, éjszakai hegyek, koi tó…)
    val themeSpec = LocalThemeSpec.current?.takeIf { !it.dynamic }
    Box(
        modifier.fillMaxSize().then(
            if (spec.kind == BgKind.DEFAULT && themeSpec != null) Modifier.themeArt(themeSpec) else Modifier.background(fallback)
        )
    ) {
        when (spec.kind) {
            BgKind.DEFAULT -> Unit
            BgKind.GRADIENT -> Box(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(spec.color1), Color(spec.color2))))
            )
            BgKind.SOLID -> Box(Modifier.fillMaxSize().background(Color(spec.color1)))
            BgKind.BLURRED_PHOTO, BgKind.BUILTIN, BgKind.CUSTOM -> {
                val model: Any? by produceState<Any?>(null, spec.kind, spec.builtin, spec.customPath, photo) {
                    value = when (spec.kind) {
                        BgKind.BLURRED_PHOTO -> photo
                        BgKind.BUILTIN -> withContext(Dispatchers.IO) {
                            runCatching { BuiltinBackgrounds.file(context, spec.builtin) }.getOrNull()
                        }
                        else -> spec.customPath?.let { File(it) }
                    }
                }
                if (model != null) {
                    val blur = if (spec.kind == BgKind.BLURRED_PHOTO) maxOf(spec.blur, 20) else spec.blur
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (blur > 0) Modifier.blur((blur * 0.5f).dp) else Modifier)
                            .alpha(spec.opacity.coerceIn(0, 100) / 100f),
                    )
                }
            }
        }
        if (spec.tint != 0L) Box(Modifier.fillMaxSize().background(Color(spec.tint).copy(alpha = 0.35f)))
        if (spec.dim > 0 && spec.kind != BgKind.DEFAULT) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = spec.dim.coerceIn(0, 100) / 100f)))
        }
    }
}

/** Kis háttér-előnézet (pl. választó csempe). */
@Composable
fun BackgroundThumb(spec: BgSpec, photo: String?, modifier: Modifier = Modifier) {
    ScreenBackground(spec, photo, Brush.verticalGradient(listOf(Color(0xFF22344A), Color(0xFF0E1620))), modifier)
}
