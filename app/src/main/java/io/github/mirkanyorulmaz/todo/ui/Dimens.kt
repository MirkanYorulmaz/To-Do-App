package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.data.EntrySize

/** Maße zur gewählten Größe, für App und Widgets. Text wird nie kleiner als 12 sp. */
class Dimens(
    /** Titel und zweite Zeile eines Eintrags, in sp. */
    val entry: Int, val info: Int,
    /** Titel in der Eingabe, in sp. */
    val input: Int,
    val row: Dp, val rowPadding: Dp, val check: Dp, val groupTop: Dp,
    /** Knöpfe und Felder, z. B. im Widget. */
    val button: Dp, val icon: Dp, val gap: Dp,
    /** Kleinste Fläche, die auf einen Tipp reagiert. */
    val touch: Dp,
    val wheel: Dp, val day: Dp, val ring: Dp,
    /** Alles in einer Zeile, der Termin rechts. */
    val oneLine: Boolean = false,
) {
    /** Gerade so hoch, dass unter „Wann“ alles ohne Scrollen passt. */
    val formHeight get() = wheel * 3 + day * 4 + button * 2 + 186.dp
}

private val sizes = mapOf(
    EntrySize.TINY to Dimens(
        entry = 14, info = 12, input = 17, row = 36.dp, rowPadding = 1.dp, check = 18.dp, groupTop = 6.dp,
        button = 38.dp, icon = 18.dp, gap = 4.dp, touch = 36.dp, wheel = 28.dp, day = 28.dp, ring = 34.dp, oneLine = true,
    ),
    EntrySize.SMALL to Dimens(
        entry = 15, info = 13, input = 18, row = 44.dp, rowPadding = 3.dp, check = 20.dp, groupTop = 12.dp,
        button = 42.dp, icon = 20.dp, gap = 6.dp, touch = 40.dp, wheel = 32.dp, day = 32.dp, ring = 40.dp,
    ),
    EntrySize.MEDIUM to Dimens(
        entry = 16, info = 13, input = 20, row = 50.dp, rowPadding = 6.dp, check = 22.dp, groupTop = 15.dp,
        button = 48.dp, icon = 22.dp, gap = 8.dp, touch = 44.dp, wheel = 36.dp, day = 35.dp, ring = 44.dp,
    ),
    EntrySize.LARGE to Dimens(
        entry = 17, info = 14, input = 22, row = 56.dp, rowPadding = 9.dp, check = 24.dp, groupTop = 18.dp,
        button = 54.dp, icon = 24.dp, gap = 10.dp, touch = 48.dp, wheel = 40.dp, day = 38.dp, ring = 48.dp,
    ),
)

val EntrySize.dimens get() = sizes.getValue(this)

val LocalDimens = staticCompositionLocalOf { EntrySize.SMALL.dimens }

@OptIn(ExperimentalTextApi::class)
private val figtree = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
        Font(R.font.figtree, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun TextStyle.sized(size: Int, weight: FontWeight = FontWeight.Normal): TextStyle {
    val sp: TextUnit = size.sp
    return copy(fontSize = sp, lineHeight = sp * 1.3f, letterSpacing = 0.sp, fontWeight = weight, fontFamily = figtree)
}

internal fun typography(d: Dimens): Typography = Typography().run {
    copy(
        headlineSmall = headlineSmall.sized(d.entry + 12, FontWeight.Bold),
        titleLarge = titleLarge.sized(d.input, FontWeight.Medium),
        titleMedium = titleMedium.sized(d.entry + 1, FontWeight.SemiBold),
        titleSmall = titleSmall.sized(d.info + 1, FontWeight.SemiBold),
        bodyLarge = bodyLarge.sized(d.entry), bodyMedium = bodyMedium.sized(d.entry - 1), bodySmall = bodySmall.sized(d.info),
        labelLarge = labelLarge.sized(d.entry - 1, FontWeight.SemiBold), labelMedium = labelMedium.sized(d.info, FontWeight.SemiBold),
        labelSmall = labelSmall.sized(12, FontWeight.Medium),
    )
}
