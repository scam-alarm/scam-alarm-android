package com.scamalarm.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.scamalarm.app.ui.theme.SaColors

/**
 * The approved line illustrations (ink #101828, 3px round stroke, soft circle), copied from the
 * canvas SVGs. Drawn on a 480 x 300 grid, so they stay sharp at any size.
 */
private sealed interface Mark {
    data class Circle(val cx: Float, val cy: Float, val r: Float, val fill: Color, val stroke: Boolean = true) : Mark
    data class Box(val x: Float, val y: Float, val w: Float, val h: Float, val rx: Float, val fill: Color) : Mark
    data class Line(val d: String, val fill: Color? = null, val width: Float = 3f, val color: Color = SaColors.Text, val dashed: Boolean = false) : Mark
}

@Composable
private fun LineArt(marks: List<Mark>, description: String, modifier: Modifier = Modifier, height: Dp = 130.dp, gridW: Float = 480f, gridH: Float = 300f) {
    val paths = remember(marks) { marks.filterIsInstance<Mark.Line>().associateWith { PathParser().parsePathString(it.d).toPath() } }
    Canvas(modifier.height(height).aspectRatio(gridW / gridH).semantics { contentDescription = description }) {
        scale(size.height / gridH, Offset.Zero) {
            for (m in marks) draw(m, paths)
        }
    }
}

private fun DrawScope.draw(m: Mark, paths: Map<Mark.Line, androidx.compose.ui.graphics.Path>) {
    val ink = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (m) {
        is Mark.Circle -> {
            drawCircle(m.fill, m.r, Offset(m.cx, m.cy))
            if (m.stroke) drawCircle(SaColors.Text, m.r, Offset(m.cx, m.cy), style = ink)
        }
        is Mark.Box -> {
            drawRoundRect(m.fill, Offset(m.x, m.y), Size(m.w, m.h), CornerRadius(m.rx))
            drawRoundRect(SaColors.Text, Offset(m.x, m.y), Size(m.w, m.h), CornerRadius(m.rx), style = ink)
        }
        is Mark.Line -> {
            val path = paths.getValue(m)
            if (m.fill != null) drawPath(path, m.fill)
            drawPath(
                path, m.color,
                style = Stroke(m.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (m.dashed) PathEffect.dashPathEffect(floatArrayOf(3f, 9f)) else null),
            )
        }
    }
}

private val Soft = Mark.Circle(240f, 150f, 128f, SaColors.IllustrationBg, stroke = false)

/** Onboarding step 3: a phone with notification cards and a shield. */
@Composable
fun NotificationsIllustration(modifier: Modifier = Modifier) = LineArt(
    listOf(
        Soft,
        Mark.Box(170f, 52f, 92f, 160f, 14f, Color.White),
        Mark.Box(184f, 76f, 64f, 26f, 8f, SaColors.BlueTile),
        Mark.Box(184f, 112f, 64f, 26f, 8f, SaColors.AmberPill),
        Mark.Box(184f, 148f, 64f, 26f, 8f, SaColors.GreenTile),
        Mark.Line("M96 92L140 108V152C140 186 120 202 96 212C72 202 52 186 52 152V108Z", fill = SaColors.Shield),
        Mark.Line("M76 150l14 14 26-30", width = 5f),
        Mark.Circle(290f, 80f, 16f, SaColors.Gmail, stroke = false),
        Mark.Line("M290 72v10", width = 4f, color = Color.White),
        Mark.Line("M262 120h60M262 150h44", width = 2.5f, dashed = true),
    ),
    "A phone with notification cards and a shield",
    modifier,
)

/** Onboarding step 4: a phone with a web link being checked by a shield. */
@Composable
fun WebLinkIllustration(modifier: Modifier = Modifier) = LineArt(
    listOf(
        Soft,
        Mark.Box(140f, 52f, 92f, 156f, 14f, Color.White),
        Mark.Line("M158 84h56M158 98h40"),
        Mark.Box(156f, 124f, 60f, 24f, 12f, SaColors.BlueTile),
        Mark.Line("M168 136h36", width = 2.5f),
        Mark.Line("M240 112C274 70 322 72 340 100", width = 2.5f, dashed = true),
        Mark.Line("M340 96L388 114V160C388 196 366 214 340 226C314 214 292 196 292 160V114Z", fill = SaColors.Shield),
        Mark.Line("M320 160l14 14 26-30", width = 5f),
        Mark.Line("M400 86l10-8M408 114h14M392 70l4-12", width = 2.5f),
    ),
    "A phone with a web link being checked by a shield",
    modifier,
)

/** Home: the small shield with a tick beside "All good today." (84 x 84). */
@Composable
fun SmallShield(modifier: Modifier = Modifier) = LineArt(
    listOf(
        Mark.Circle(42f, 42f, 38f, SaColors.IllustrationBg, stroke = false),
        Mark.Line("M42 14l22 8v18c0 14-9 22-22 28-13-6-22-14-22-28V22z", fill = SaColors.Shield),
        Mark.Line("M32 40l8 8 14-16", width = 4.5f),
    ),
    "Shield with a tick", modifier, height = 84.dp, gridW = 84f, gridH = 84f,
)

/** Home, protection off: a phone with protection switched off. */
@Composable
fun OffIllustration(modifier: Modifier = Modifier) = LineArt(
    listOf(
        Soft,
        Mark.Box(170f, 50f, 100f, 168f, 16f, Color.White),
        Mark.Line("M250 126a30 30 0 1 0 -60 0a30 30 0 1 0 60 0", color = SaColors.Red),
        Mark.Line("M220 106v22", width = 5f, color = SaColors.Red),
        Mark.Line("M200 112a30 30 0 1 0 40 0", width = 5f, color = SaColors.Red),
        Mark.Circle(296f, 84f, 18f, SaColors.AmberTile, stroke = false),
        Mark.Line("M296 76v10", width = 4f, color = Color.White),
        Mark.Line("M120 120l-14-8M118 156h-18", width = 2.5f),
    ),
    "A phone with protection switched off", modifier, height = 150.dp,
)

/** Covered apps: a phone with app tiles, each covered. */
@Composable
fun CoveredIllustration(modifier: Modifier = Modifier) = LineArt(
    listOf(
        Soft,
        Mark.Box(150f, 48f, 140f, 176f, 18f, Color.White),
        Mark.Box(170f, 76f, 30f, 30f, 8f, SaColors.GreenDot),
        Mark.Box(210f, 76f, 30f, 30f, 8f, SaColors.Shield),
        Mark.Box(250f, 76f, 22f, 30f, 8f, SaColors.AmberTile),
        Mark.Box(170f, 120f, 30f, 30f, 8f, SaColors.Messenger),
        Mark.Box(210f, 120f, 30f, 30f, 8f, SaColors.Telegram),
        Mark.Box(250f, 120f, 22f, 30f, 8f, SaColors.Gmail),
        Mark.Line("M170 176h100M170 194h64", width = 2.5f),
        Mark.Circle(300f, 62f, 18f, SaColors.GreenDot, stroke = false),
        Mark.Line("M291 62l6 6 11-13", width = 4f, color = Color.White),
    ),
    "A phone with app tiles, each covered", modifier,
)
