package hu.zsmessage.data

import androidx.compose.ui.graphics.toArgb
import hu.zsmessage.ui.BgKind
import hu.zsmessage.ui.BgSpec
import hu.zsmessage.ui.ThemeSpec

/** A közös téma buborékai: forma és színek; a beszélgetés hátterét a téma rajzolata adja. */
fun ThemeSpec.bubbleStyle(): BubbleStyle = BubbleStyle(
    shape = runCatching { BubbleShape.valueOf(bubbleShape) }.getOrDefault(BubbleShape.ROUNDED),
    outColor = bubbleOut.toArgb().toLong() and 0xFFFFFFFFL,
    outColor2 = if (bubbleOut2 != bubbleOut) bubbleOut2.toArgb().toLong() and 0xFFFFFFFFL else 0L,
    inColor = bubbleIn.toArgb().toLong() and 0xFFFFFFFFL,
    bg = BgSpec(kind = BgKind.DEFAULT),
)
