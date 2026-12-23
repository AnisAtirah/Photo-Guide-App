package com.photoguide.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colours for the clean white camera look (and its dark version). */
data class PgColors(
    val bg: Color,
    val panel: Color,
    val text: Color,
    val subtle: Color,
    val faint: Color,
    val shutter: Color,
    val shutterRing: Color,
    val good: Color,
)

val LightPg = PgColors(
    bg = Color.White,
    panel = Color.White,
    text = Color(0xFF111111),
    subtle = Color(0xFF8A8A8A),
    faint = Color(0xFFC4C4C4),
    shutter = Color(0xFF111111),
    shutterRing = Color.White,
    good = Color(0xFF8BC34A),
)

val DarkPg = PgColors(
    bg = Color(0xFF0E0E0E),
    panel = Color(0xFF0E0E0E),
    text = Color(0xFFF2F2F2),
    subtle = Color(0xFF9A9A9A),
    faint = Color(0xFF4E4E4E),
    shutter = Color(0xFFF2F2F2),
    shutterRing = Color(0xFF111111),
    good = Color(0xFF9CCC65),
)

val LocalPg = staticCompositionLocalOf { LightPg }

@Composable
fun PhotoGuideTheme(dark: Boolean, content: @Composable () -> Unit) {
    val pg = if (dark) DarkPg else LightPg
    val scheme = if (dark) {
        darkColorScheme(
            primary = pg.text,
            onPrimary = pg.bg,
            background = pg.bg,
            surface = pg.panel,
            onSurface = pg.text,
            onBackground = pg.text,
        )
    } else {
        lightColorScheme(
            primary = pg.text,
            onPrimary = pg.bg,
            background = pg.bg,
            surface = pg.panel,
            onSurface = pg.text,
            onBackground = pg.text,
        )
    }
    CompositionLocalProvider(LocalPg provides pg) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
