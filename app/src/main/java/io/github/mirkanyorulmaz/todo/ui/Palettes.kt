package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** Grundfarben eines Themes; daraus entstehen alle Farbrollen und das Bild in der Auswahl. */
internal class Tones(
    val ground: Color, val card: Color, val text: Color, val textSoft: Color,
    val accent: Color, val onAccent: Color, val soft: Color, val onSoft: Color,
    val line: Color, val error: Color,
    // Landschaft: Himmel oben und am Horizont, Sonne oder Mond, dann drei Ebenen von fern nach nah.
    val sky: Color, val horizon: Color, val sun: Color, val far: Color, val middle: Color, val near: Color,
)

internal fun scheme(t: Tones, dark: Boolean, inverseAccent: Color): ColorScheme {
    val high = lerp(t.card, t.text, 0.04f)
    val highest = lerp(t.card, t.text, 0.08f)
    // Gelbton für „bald fällig“, in allen Themes gleich und vom Akzent gut zu unterscheiden.
    val soon = if (dark) Color(0xFFF0C048) else Color(0xFF735300)
    val soonSoft = if (dark) Color(0xFF574000) else Color(0xFFFFDF9B)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = t.accent, onPrimary = t.onAccent, primaryContainer = t.soft, onPrimaryContainer = t.onSoft,
        inversePrimary = inverseAccent, secondary = t.accent, onSecondary = t.onAccent,
        secondaryContainer = t.soft, onSecondaryContainer = t.onSoft,
        tertiary = soon, onTertiary = t.ground, tertiaryContainer = soonSoft,
        onTertiaryContainer = if (dark) Color(0xFFFFDF9B) else Color(0xFF574000),
        background = t.ground, onBackground = t.text, surface = t.ground, onSurface = t.text,
        surfaceVariant = highest, onSurfaceVariant = t.textSoft, surfaceTint = t.accent,
        inverseSurface = t.text, inverseOnSurface = t.ground, error = t.error, onError = t.ground,
        errorContainer = if (dark) Color(0xFF93000A) else Color(0xFFFFDAD6),
        onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF93000A),
        outline = t.textSoft, outlineVariant = t.line, scrim = Color.Black,
        surfaceBright = if (dark) highest else t.ground, surfaceDim = if (dark) t.ground else highest,
        surfaceContainerLowest = t.ground, surfaceContainerLow = t.card, surfaceContainer = t.card,
        surfaceContainerHigh = high, surfaceContainerHighest = highest,
    )
}

internal val ClearLight = Tones(
    ground = Color(0xFFFFFFFF), card = Color(0xFFF1F4F8), text = Color(0xFF14171C), textSoft = Color(0xFF57606C),
    accent = Color(0xFF1B58F0), onAccent = Color(0xFFFFFFFF), soft = Color(0xFFDFE8FF), onSoft = Color(0xFF10388F),
    line = Color(0xFFDFE3EA), error = Color(0xFFB3261E),
    sky = Color(0xFFB5D2FF), horizon = Color(0xFFEEF5FF), sun = Color(0xFFFFD45C),
    far = Color(0xFFA9C6F7), middle = Color(0xFF6F9DF0), near = Color(0xFF2F66DC),
)

internal val ClearDark = Tones(
    ground = Color(0xFF121417), card = Color(0xFF1F2228), text = Color(0xFFEEF0F4), textSoft = Color(0xFFA8AFBB),
    accent = Color(0xFF8FB2FF), onAccent = Color(0xFF0A2050), soft = Color(0xFF263A66), onSoft = Color(0xFFD8E4FF),
    line = Color(0xFF2E323A), error = Color(0xFFFFB4AB),
    sky = Color(0xFF0F1C3A), horizon = Color(0xFF29447F), sun = Color(0xFFF4E6B0),
    far = Color(0xFF2B4784), middle = Color(0xFF1F3567), near = Color(0xFF16264B),
)

internal val ForestLight = Tones(
    ground = Color(0xFFF6FAF3), card = Color(0xFFE4EEDE), text = Color(0xFF17201A), textSoft = Color(0xFF4E5C51),
    accent = Color(0xFF1F6B45), onAccent = Color(0xFFFFFFFF), soft = Color(0xFFC5E5C9), onSoft = Color(0xFF0E4429),
    line = Color(0xFFD3DFCD), error = Color(0xFFB3261E),
    sky = Color(0xFFC2E3C8), horizon = Color(0xFFF3F6D8), sun = Color(0xFFFFD867),
    far = Color(0xFF9CCBA1), middle = Color(0xFF5A9F6F), near = Color(0xFF1F6B45),
)

internal val ForestDark = Tones(
    ground = Color(0xFF0F1511), card = Color(0xFF1B251E), text = Color(0xFFE6EDE6), textSoft = Color(0xFFA6B4A9),
    accent = Color(0xFF8BD3A2), onAccent = Color(0xFF04381D), soft = Color(0xFF24482F), onSoft = Color(0xFFCDEED3),
    line = Color(0xFF2A362D), error = Color(0xFFFFB4AB),
    sky = Color(0xFF0D2219), horizon = Color(0xFF2C5A40), sun = Color(0xFFF0ECC0),
    far = Color(0xFF2A5A3E), middle = Color(0xFF1C4530), near = Color(0xFF122E20),
)

internal val SeaLight = Tones(
    ground = Color(0xFFF2FAFB), card = Color(0xFFD9EFF1), text = Color(0xFF0D2126), textSoft = Color(0xFF456067),
    accent = Color(0xFF00707F), onAccent = Color(0xFFFFFFFF), soft = Color(0xFFB4E5EA), onSoft = Color(0xFF00454F),
    line = Color(0xFFC6E0E3), error = Color(0xFFB3261E),
    sky = Color(0xFF9FE0E8), horizon = Color(0xFFFDF3D6), sun = Color(0xFFFF9F6B),
    far = Color(0xFF5FC3CF), middle = Color(0xFF1F9BAB), near = Color(0xFF00707F),
)

internal val SeaDark = Tones(
    ground = Color(0xFF0A1417), card = Color(0xFF15262A), text = Color(0xFFE1EEF0), textSoft = Color(0xFFA0B6BB),
    accent = Color(0xFF6FD3DF), onAccent = Color(0xFF00363D), soft = Color(0xFF12464E), onSoft = Color(0xFFC2F0F5),
    line = Color(0xFF22363B), error = Color(0xFFFFB4AB),
    sky = Color(0xFF06202A), horizon = Color(0xFF16535F), sun = Color(0xFFFFE0B0),
    far = Color(0xFF1B6270), middle = Color(0xFF114753), near = Color(0xFF0B303A),
)

internal val SunsetLight = Tones(
    ground = Color(0xFFFFF7F3), card = Color(0xFFFFE8DD), text = Color(0xFF2A1611), textSoft = Color(0xFF755247),
    accent = Color(0xFFB83A17), onAccent = Color(0xFFFFFFFF), soft = Color(0xFFFFD0BB), onSoft = Color(0xFF7A2208),
    line = Color(0xFFF3D3C5), error = Color(0xFF9C0F2E),
    sky = Color(0xFFFF9F7A), horizon = Color(0xFFFFE3A8), sun = Color(0xFFFFF2C4),
    far = Color(0xFFF0805A), middle = Color(0xFFD0522F), near = Color(0xFF8F2F1C),
)

internal val SunsetDark = Tones(
    ground = Color(0xFF1A100D), card = Color(0xFF2B1B16), text = Color(0xFFF8E6DF), textSoft = Color(0xFFCCACA1),
    accent = Color(0xFFFF9D78), onAccent = Color(0xFF571800), soft = Color(0xFF66301D), onSoft = Color(0xFFFFDCCD),
    line = Color(0xFF40291F), error = Color(0xFFFFB3C0),
    sky = Color(0xFF3A1524), horizon = Color(0xFFA8412C), sun = Color(0xFFFFCA7A),
    far = Color(0xFF7D2C26), middle = Color(0xFF55201F), near = Color(0xFF341417),
)

internal val BerryLight = Tones(
    ground = Color(0xFFFFF6FA), card = Color(0xFFFBE3EE), text = Color(0xFF2A1320), textSoft = Color(0xFF734D5D),
    accent = Color(0xFFA81E5F), onAccent = Color(0xFFFFFFFF), soft = Color(0xFFFFCBDF), onSoft = Color(0xFF6F0D3C),
    line = Color(0xFFF0CFDD), error = Color(0xFFB3261E),
    sky = Color(0xFFFFBDD6), horizon = Color(0xFFFFEEDE), sun = Color(0xFFFFFFFF),
    far = Color(0xFFF193B8), middle = Color(0xFFCF4F86), near = Color(0xFF8A1A52),
)

internal val BerryDark = Tones(
    ground = Color(0xFF190E14), card = Color(0xFF2A1922), text = Color(0xFFF7E4EC), textSoft = Color(0xFFC9A8B7),
    accent = Color(0xFFFF9DC4), onAccent = Color(0xFF5A0A33), soft = Color(0xFF5E2340), onSoft = Color(0xFFFFD8E6),
    line = Color(0xFF402833), error = Color(0xFFFFB4AB),
    sky = Color(0xFF2B0F22), horizon = Color(0xFF7D2D57), sun = Color(0xFFFFE3EE),
    far = Color(0xFF6B2549), middle = Color(0xFF4A1833), near = Color(0xFF2F0F21),
)

/** Mit echtem Schwarz, das spart auf OLED-Bildschirmen Strom. */
internal val Night = Tones(
    ground = Color(0xFF000000), card = Color(0xFF16161D), text = Color(0xFFECEBF5), textSoft = Color(0xFFABA9BD),
    accent = Color(0xFFB9A8FF), onAccent = Color(0xFF23105F), soft = Color(0xFF2F2857), onSoft = Color(0xFFE2DAFF),
    line = Color(0xFF292933), error = Color(0xFFFFB4AB),
    sky = Color(0xFF07061A), horizon = Color(0xFF2F2569), sun = Color(0xFFF3EFD8),
    far = Color(0xFF322A6E), middle = Color(0xFF1F1A4B), near = Color(0xFF110E2C),
)
