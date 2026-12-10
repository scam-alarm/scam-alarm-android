package com.scamalarm.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** Text grows with the phone's text size, up to this much (Jon, 10 Dec 2026). */
const val MAX_FONT_SCALE = 1.3f

/**
 * Wraps every screen: always light (Jon, 10 Dec 2026), Space Mono, and the phone's text
 * size capped at [MAX_FONT_SCALE] so warnings stay on one screen.
 */
@Composable
fun ScamAlarmTheme(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = SaColors.Text,
            onPrimary = SaColors.Card,
            background = SaColors.Background,
            onBackground = SaColors.Text,
            surface = SaColors.Card,
            onSurface = SaColors.Text,
            error = SaColors.Red,
        ),
    ) {
        CompositionLocalProvider(LocalDensity provides capped, content = content)
    }
}
