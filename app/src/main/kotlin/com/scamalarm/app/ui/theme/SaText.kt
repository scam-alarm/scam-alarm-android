package com.scamalarm.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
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
    /** Parts tagged [UNDERLINE_TAG] get a 2dp line in this colour (CSS text-decoration-color). */
    underlineColor: Color = Color.Unspecified,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val parts = remember(text) { text.getStringAnnotations(UNDERLINE_TAG, 0, text.length) }
    Text(
        text,
        modifier.cssLineBox(style).drawBehind {
            val l = layout ?: return@drawBehind
            val thick = 2.dp.toPx()
            val drop = 1.5.dp.toPx()
            for (part in parts) {
                for (line in l.getLineForOffset(part.start)..l.getLineForOffset(part.end - 1)) {
                    val from = maxOf(part.start, l.getLineStart(line))
                    val to = minOf(part.end, l.getLineEnd(line, visibleEnd = true))
                    if (to <= from) continue
                    val y = l.getLineBaseline(line) + drop
                    val x0 = l.getHorizontalPosition(from, usePrimaryDirection = true)
                    val x1 = l.getHorizontalPosition(to, usePrimaryDirection = true)
                    drawRect(underlineColor, Offset(minOf(x0, x1), y), Size(kotlin.math.abs(x1 - x0), thick))
                }
            }
        },
        color = color, style = style, onTextLayout = { layout = it },
    )
}

/** Tag for parts of an [AnnotatedString] that [SaText] underlines in a colour. */
const val UNDERLINE_TAG = "underline"

internal fun Modifier.cssLineBox(style: TextStyle): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val extra = if (style.fontSize.isSp && style.lineHeight.isSp) {
        (SPACE_MONO_HEIGHT_EM * style.fontSize.toPx() - style.lineHeight.toPx()).coerceAtLeast(0f).roundToInt()
    } else 0
    val height = (placeable.height - extra).coerceAtLeast(constraints.minHeight)
    layout(placeable.width, height) { placeable.place(0, -extra / 2) }
}
