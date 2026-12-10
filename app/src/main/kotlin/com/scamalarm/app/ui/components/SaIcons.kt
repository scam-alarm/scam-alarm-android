package com.scamalarm.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Line icons from the canvas (24x24, round stroke). Drawn in the colour given by Icon's tint. */
object SaIcons {
    private fun icon(name: String, vararg paths: String, stroke: Float = 2f, viewport: Float = 24f) =
        ImageVector.Builder(name, 24.dp, 24.dp, viewport, viewport).apply {
            for (d in paths) {
                addPath(
                    PathParser().parsePathString(d).toNodes(),
                    stroke = SolidColor(Color.Black), strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Back = icon("Back", "M15 6l-6 6 6 6")
    val Chevron = icon("Chevron", "M9 6l6 6-6 6")
    val Settings = icon(
        "Settings",
        "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z",
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )
    val Warning = icon("Warning", "M12 8v5M12 17h.01", "M10.3 3.9L2.4 18a2 2 0 0 0 1.7 3h15.8a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z", stroke = 2.2f)
    val Chat = icon("Chat", "M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z", stroke = 2.2f)
    val Mail = icon("Mail", "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M3 7l9 6 9-6", stroke = 2.2f)
    val Send = icon("Send", "M21 3L3 11l7 3 3 7 8-18z", stroke = 2.2f)
    val Cross = icon("Cross", "M2 2l10 10M12 2L2 12", stroke = 2.5f, viewport = 14f)
    val Tick = icon("Tick", "M5 12l5 5 9-10", stroke = 2.6f)

    // Onboarding (canvas Onboard*).
    /** The small blue tick in lists ("We check messages here"). */
    val TickSmall = icon("TickSmall", "M3 8.5l3 3 7-7", stroke = 2.5f, viewport = 16f)
    val CrossSmall = icon("CrossSmall", "M3 3l8 8M11 3L3 11", stroke = 2.4f, viewport = 14f)
    val Info = icon("Info", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 8h.01M11 12h1v5h1")
    val Bell = icon("Bell", "M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9", "M13.7 21a2 2 0 0 1-3.4 0", stroke = 2.2f)
    val Phone = icon("Phone", "M9 2h6a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M11 18h2", stroke = 2.2f)
    val Shield = icon("Shield", "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z", stroke = 2.2f)
    val WebLink = icon("WebLink", "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1", "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1", stroke = 2.2f)
    val Compass = icon("Compass", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M15.5 8.5l-2 5-5 2 2-5z", stroke = 2.2f)
    val Lock = icon("Lock", "M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", "M8 11V7a4 4 0 0 1 8 0v4", stroke = 2.4f)
    val Envelope = icon("Envelope", "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M3 7l9 6 9-6")
}
