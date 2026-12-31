package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import io.github.mirkanyorulmaz.todo.data.ThemeColor

private const val WIDTH = 400f
private const val HEIGHT = 300f

/** Farben des Bilds; ohne eigene Landschaft (Hintergrundbild) aus dem Farbschema abgeleitet. */
internal fun sceneTones(color: ThemeColor, dark: Boolean, scheme: ColorScheme): Tones = tones(color, dark) ?: scheme.run {
    Tones(
        surface, surfaceContainerLow, onSurface, onSurfaceVariant, primary, onPrimary, primaryContainer, onPrimaryContainer,
        outlineVariant, error, sky = lerp(primaryContainer, tertiaryContainer, 0.5f), horizon = surface, sun = tertiary,
        far = lerp(primaryContainer, primary, 0.3f), middle = lerp(primaryContainer, primary, 0.6f), near = primary,
    )
}

/** Kleine Landschaft zu einem Theme, nur Verzierung und deshalb ohne Beschreibung für Screenreader. */
@Composable
internal fun ThemeScene(color: ThemeColor, dark: Boolean, scheme: ColorScheme, modifier: Modifier = Modifier) {
    val tones = remember(color, dark, scheme) { sceneTones(color, dark, scheme) }
    Canvas(modifier) {
        val scale = maxOf(size.width / WIDTH, size.height / HEIGHT)
        clipRect {
            withTransform({
                translate((size.width - WIDTH * scale) / 2, size.height - HEIGHT * scale)
                scale(scale, scale, Offset.Zero)
            }) { scene(color, dark, tones) }
        }
    }
}

private fun DrawScope.shape(data: String, color: Color, stroke: Float? = null) {
    val path = PathParser().parsePathString(data).toPath()
    if (stroke == null) drawPath(path, color) else drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
}

private fun DrawScope.scene(color: ThemeColor, dark: Boolean, t: Tones) {
    drawRect(
        Brush.verticalGradient(0f to t.sky, 0.7f to t.horizon, endY = HEIGHT),
        size = Size(WIDTH, HEIGHT),
    )
    if (dark) STARS.forEachIndexed { i, at -> drawCircle(Color.White, if (i % 3 == 0) 2f else 1.2f, at) }
    when {
        color == ThemeColor.SUNSET -> drawCircle(t.sun, 44f, Offset(214f, 170f))
        color == ThemeColor.SEA -> drawCircle(t.sun, 32f, Offset(312f, 150f))
        dark -> shape("M326 80A24 24 0 1 0 344 110A20 20 0 0 1 326 80z", t.sun)
        else -> drawCircle(t.sun, 24f, Offset(320f, 104f))
    }
    when (color) {
        ThemeColor.FOREST -> forest(t)
        ThemeColor.SEA -> sea(t)
        ThemeColor.SUNSET -> desert(t)
        ThemeColor.BERRY -> orchard(t)
        ThemeColor.NIGHT -> mountains(t)
        ThemeColor.SYSTEM, ThemeColor.CLEAR -> hills(t, dark)
    }
}

private fun DrawScope.hills(t: Tones, dark: Boolean) {
    val cloud = Color.White.copy(alpha = if (dark) 0.12f else 0.8f)
    shape("M30 132a13 13 0 0 1 14-13 19 19 0 0 1 35-1 15 15 0 0 1 21 14z", cloud)
    shape("M176 151a10 10 0 0 1 10-10 14 14 0 0 1 26-1 11 11 0 0 1 16 11z", cloud)
    shape("M0 210Q70 165 150 200T300 180T400 200V300H0z", t.far)
    shape("M0 238Q90 190 190 226T400 212V300H0z", t.middle)
    shape("M0 262Q120 222 230 254T400 246V300H0z", t.near)
}

private fun DrawScope.fir(x: Float, y: Float, scale: Float, color: Color) =
    withTransform({
        translate(x, y)
        scale(scale, scale, Offset.Zero)
    }) { shape("M0 -46l13 20h-6l11 18h-36l11 -18h-6zM-2 -9h4v10h-4z", color) }

private fun DrawScope.forest(t: Tones) {
    shape("M0 206L60 158L112 196L178 140L248 200L310 160L400 210V300H0z", t.far)
    shape("M0 226Q110 186 210 218T400 206V300H0z", t.middle)
    listOf(20, 58, 96, 238, 276, 330, 372).forEachIndexed { i, x -> fir(x.toFloat(), 226f - i % 3 * 4, 0.8f + i % 2 * 0.3f, t.middle) }
    shape("M0 256Q130 220 250 246T400 238V300H0z", t.near)
    listOf(34, 82, 300, 346, 386).forEachIndexed { i, x -> fir(x.toFloat(), 252f - i % 2 * 5, 1.2f + i % 2 * 0.4f, t.near) }
}

private fun DrawScope.sea(t: Tones) {
    shape("M0 182H400V300H0z", t.far)
    shape("M288 186h48v4h-48zM280 196h64v4h-64zM294 206h40v4h-40z", t.sun.copy(alpha = 0.45f))
    shape("M92 200h64l-12 16h-42z", t.near)
    shape("M122 136v60h-32zM127 146v50h28z", Color.White)
    shape("M0 220q25-12 50 0t50 0 50 0 50 0 50 0 50 0 50 0 50 0V300H0z", t.middle)
    shape("M-20 246q30-14 60 0t60 0 60 0 60 0 60 0 60 0 60 0V300H-20z", t.near)
}

private fun DrawScope.desert(t: Tones) {
    shape("M0 206L48 206L64 156H122L140 200H232L246 172H290L304 206H400V300H0z", t.far)
    shape("M0 226Q140 176 260 226T400 214V300H0z", t.middle)
    shape("M0 246Q80 276 190 246T400 256V300H0z", t.near)
    shape("M62 260V190M62 232H42V208M62 222H82V198", t.near, stroke = 11f)
}

private fun DrawScope.tree(x: Float, y: Float, scale: Float, crown: Color, trunk: Color) {
    drawLine(trunk, Offset(x, y), Offset(x, y - 26 * scale), 4 * scale)
    drawCircle(crown, 17 * scale, Offset(x, y - 34 * scale))
    drawCircle(Color.White.copy(alpha = 0.25f), 7 * scale, Offset(x - 5 * scale, y - 39 * scale))
}

private fun DrawScope.orchard(t: Tones) {
    shape("M0 208Q90 150 190 200T400 184V300H0z", t.far)
    tree(60f, 196f, 1f, t.middle, t.near)
    tree(250f, 206f, 0.9f, t.middle, t.near)
    shape("M0 238Q120 196 230 232T400 214V300H0z", t.middle)
    tree(112f, 226f, 1.4f, t.far, t.near)
    tree(352f, 224f, 1.5f, t.far, t.near)
    tree(314f, 228f, 1f, t.sky, t.near)
    shape("M0 264Q130 230 250 258T400 246V300H0z", t.near)
}

private fun DrawScope.mountains(t: Tones) {
    shape("M0 216L70 146L120 190L196 120L280 200L330 164L400 210V300H0z", t.far)
    shape("M196 120l22 21-13-3-9 9-9-8-13 1zM70 146l14 13-9-2-6 5-9-6z", Color.White.copy(alpha = 0.5f))
    shape("M0 236L90 196L170 232L260 184L400 236V300H0z", t.middle)
    shape("M0 258Q130 226 250 252T400 242V300H0z", t.near)
}

private val STARS = listOf(
    Offset(30f, 120f), Offset(70f, 70f), Offset(120f, 110f), Offset(190f, 30f), Offset(215f, 96f),
    Offset(280f, 24f), Offset(350f, 110f), Offset(372f, 40f), Offset(160f, 140f), Offset(262f, 130f),
)
