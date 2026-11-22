package hu.zsmessage.data

import hu.zsmessage.ui.BgKind
import hu.zsmessage.ui.BgSpec
import org.json.JSONObject

/** Az üzenetbuborékok formája. */
enum class BubbleShape(val label: String) {
    ROUNDED("Lekerekített"),
    TAIL("Farokkal"),
    PILL("Pirula"),
    SQUARE("Szögletes"),
    LEAF("Levél"),
    OUTLINE("Körvonalas"),
}

/**
 * Buborékok és beszélgetés-háttér. A színeknél 0 = a téma színe;
 * [outColor2] ≠ 0 esetén a kimenő buborék színátmenetes.
 */
data class BubbleStyle(
    val shape: BubbleShape = BubbleShape.ROUNDED,
    val outColor: Long = 0,
    val outColor2: Long = 0,
    val inColor: Long = 0,
    val bg: BgSpec = BgSpec(),
    val themeId: String? = null,
) {
    fun toJson(): String = JSONObject()
        .put("shape", shape.name).put("out", outColor).put("out2", outColor2).put("in", inColor)
        .put("bg", bg.toJson()).put("theme", themeId ?: "").toString()

    companion object {
        fun fromJson(raw: String?): BubbleStyle {
            if (raw.isNullOrBlank()) return BubbleStyle()
            return runCatching {
                val o = JSONObject(raw)
                BubbleStyle(
                    shape = BubbleShape.entries.firstOrNull { it.name == o.optString("shape") } ?: BubbleShape.ROUNDED,
                    outColor = o.optLong("out", 0),
                    outColor2 = o.optLong("out2", 0),
                    inColor = o.optLong("in", 0),
                    bg = BgSpec.fromJson(o.optJSONObject("bg")),
                    themeId = o.optString("theme").ifBlank { null },
                )
            }.getOrDefault(BubbleStyle())
        }
    }
}

/** Előre elkészített beszélgetés-témák (háttérképesek is). */
object MessageThemes {
    data class Theme(val id: String, val name: String, val hasImage: Boolean, val style: BubbleStyle)

    private fun img(id: String, blur: Int = 18, dim: Int = 40) = BgSpec(kind = BgKind.BUILTIN, builtin = id, blur = blur, dim = dim)

    val all = listOf(
        Theme("SUNSET", "Naplemente", true, BubbleStyle(BubbleShape.PILL, 0xFFE86F00, 0xFFE0457B, 0xFF3C2846, img("SUNSET"), "SUNSET")),
        Theme("OCEAN", "Óceán", true, BubbleStyle(BubbleShape.TAIL, 0xFF00A6B4, 0, 0xFF16324A, img("OCEAN", 10, 35), "OCEAN")),
        Theme("FOREST", "Erdő", true, BubbleStyle(BubbleShape.LEAF, 0xFF2E8C5A, 0, 0xFFE6F2EA, img("FOREST", 14, 20), "FOREST")),
        Theme("AURORA", "Sarki fény", true, BubbleStyle(BubbleShape.ROUNDED, 0xFF3CC8A0, 0xFF3E91FF, 0xFF1E2A40, img("AURORA", 6, 25), "AURORA")),
        Theme("CITY", "Városi éj", true, BubbleStyle(BubbleShape.SQUARE, 0xFF7C5CFF, 0, 0xFF2A2440, img("CITY", 10, 35), "CITY")),
        Theme("BOKEH", "Bokeh", true, BubbleStyle(BubbleShape.PILL, 0xFFEC6EA0, 0xFFB06AD9, 0xFF3A2238, img("BOKEH", 0, 25), "BOKEH")),
        Theme("GLASSY", "Liquid Glass", true, BubbleStyle(BubbleShape.PILL, 0xFF3E91FF, 0xFF7C5CFF, 0xFFF4F0FF, img("GLASSY", 0, 10), "GLASSY")),
        Theme("MIDNIGHT", "Éjfél", false, BubbleStyle(BubbleShape.ROUNDED, 0xFF3E91FF, 0, 0xFF26282E,
            BgSpec(kind = BgKind.GRADIENT, color1 = 0xFF1E2030, color2 = 0xFF08080C, dim = 0), "MIDNIGHT")),
        Theme("CLASSIC", "Klasszikus", false, BubbleStyle(themeId = "CLASSIC")),
    )
}
