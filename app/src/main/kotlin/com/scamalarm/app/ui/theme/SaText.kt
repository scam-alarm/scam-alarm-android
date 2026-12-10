package com.scamalarm.app.ui.theme

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt

/** Space Mono's ascent + descent (1120 + 361 per 1000), read from the font files. */
internal const val SPACE_MONO_HEIGHT_EM = 1.481f

/**
 * Text with the canvas's line box. A browser makes every line exactly its line height, so a
 * 40sp number with line-height 1 takes 40dp. Compose keeps the first line at the font's full
 * height (59dp here), which pushes everything down. This trims that extra off the first line,
 * half above and half below, so spacing matches the canvas. Glyphs may draw outside the box,
 * as they do in the browser.
 */
@Composable
fun SaText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = SaType.Body,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(text, modifier.cssLineBox(style), color = color, textAlign = textAlign, maxLines = maxLines, overflow = overflow, style = style)
}

/** [SaText] for text with parts styled differently (web link domains underlined). */
@Composable
fun SaText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = SaType.Body,
    color: Color = Color.Unspecified,
) {
    Text(text, modifier.cssLineBox(style), color = color, style = style)
}

internal fun Modifier.cssLineBox(style: TextStyle): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val extra = if (style.fontSize.isSp && style.lineHeight.isSp) {
        (SPACE_MONO_HEIGHT_EM * style.fontSize.toPx() - style.lineHeight.toPx()).coerceAtLeast(0f).roundToInt()
    } else 0
    val height = (placeable.height - extra).coerceAtLeast(constraints.minHeight)
    layout(placeable.width, height) { placeable.place(0, -extra / 2) }
}
