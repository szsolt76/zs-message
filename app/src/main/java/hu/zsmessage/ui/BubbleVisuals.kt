package hu.zsmessage.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import hu.zsmessage.data.BubbleShape
import hu.zsmessage.data.BubbleStyle

/** A buborékok és a beszélgetés-háttér aktuális stílusa (beállításokból). */
val LocalBubbleStyle = staticCompositionLocalOf { BubbleStyle() }

/** Mennyi hely kell a buborék „farkának” (a küldő oldalán). */
val TAIL_WIDTH: Dp = 8.dp

/** Buborék kis farokkal az alsó sarokban (a küldő felőli oldalon). */
class TailBubbleShape(private val out: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { TAIL_WIDTH.toPx() }
        val r = with(density) { 18.dp.toPx() }
        val body = if (out) RoundRect(0f, 0f, size.width - t, size.height, CornerRadius(r))
        else RoundRect(t, 0f, size.width, size.height, CornerRadius(r))
        val path = Path().apply { addRoundRect(body) }
        val tail = Path().apply {
            if (out) {
                moveTo(size.width - t - r * 0.9f, size.height)
                lineTo(size.width, size.height)
                quadraticBezierTo(size.width - t, size.height - r * 0.2f, size.width - t, size.height - r * 0.9f)
            } else {
                moveTo(t + r * 0.9f, size.height)
                lineTo(0f, size.height)
                quadraticBezierTo(t, size.height - r * 0.2f, t, size.height - r * 0.9f)
            }
            close()
        }
        return Outline.Generic(Path.combine(PathOperation.Union, path, tail))
    }
}

fun bubbleShape(style: BubbleStyle, out: Boolean, firstInGroup: Boolean): Shape {
    val big = 20.dp
    val small = 6.dp
    return when (style.shape) {
        BubbleShape.TAIL -> TailBubbleShape(out)
        BubbleShape.PILL -> RoundedCornerShape(22.dp)
        BubbleShape.SQUARE -> RoundedCornerShape(6.dp)
        BubbleShape.LEAF -> if (out) RoundedCornerShape(topStart = big, topEnd = 4.dp, bottomEnd = big, bottomStart = 4.dp)
        else RoundedCornerShape(topStart = 4.dp, topEnd = big, bottomEnd = 4.dp, bottomStart = big)
        else -> if (out) RoundedCornerShape(
            topStart = big, bottomStart = big,
            topEnd = if (firstInGroup) big else small,
            bottomEnd = small,
        ) else RoundedCornerShape(
            topEnd = big, bottomEnd = big,
            topStart = if (firstInGroup) big else small,
            bottomStart = small,
        )
    }
}

/** A buborék fő színe (az árnyékhoz és a színátmenet első színéhez). */
@Composable
fun bubbleColor(style: BubbleStyle, out: Boolean): Color = when {
    out && style.outColor != 0L -> Color(style.outColor)
    out -> MaterialTheme.colorScheme.primary
    style.inColor != 0L -> Color(style.inColor)
    else -> MaterialTheme.colorScheme.surface
}

@Composable
fun bubbleBrush(style: BubbleStyle, out: Boolean): Brush {
    val c = bubbleColor(style, out)
    if (style.shape == BubbleShape.OUTLINE && !out) return SolidColor(Color.Transparent)
    return if (out && style.outColor2 != 0L) Brush.horizontalGradient(listOf(c, Color(style.outColor2))) else SolidColor(c)
}

@Composable
fun bubbleTextColor(style: BubbleStyle, out: Boolean): Color {
    if (style.shape == BubbleShape.OUTLINE && !out) return MaterialTheme.colorScheme.onBackground
    val c = bubbleColor(style, out)
    return if (c.luminance() > 0.55f) Color(0xFF19191C) else Color.White
}
