package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Mit Googles material-color-utilities aus je einer Grundfarbe erzeugt; nicht von Hand ändern.

/** #1B6B4F, hell */
internal val ForestLight = lightColorScheme(
    primary = Color(0xFF1E6B4F), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFA8F2CF),
    onPrimaryContainer = Color(0xFF005139), inversePrimary = Color(0xFF8CD5B4), secondary = Color(0xFF4C6358),
    onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFCFE9DA), onSecondaryContainer = Color(0xFF354B41),
    tertiary = Color(0xFF3E6374), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFC1E8FC),
    onTertiaryContainer = Color(0xFF254B5B), background = Color(0xFFF5FBF5), onBackground = Color(0xFF171D1A),
    surface = Color(0xFFF5FBF5), onSurface = Color(0xFF171D1A), surfaceVariant = Color(0xFFDBE5DD),
    onSurfaceVariant = Color(0xFF404944), surfaceTint = Color(0xFF1E6B4F), inverseSurface = Color(0xFF2C322E),
    inverseOnSurface = Color(0xFFECF2ED), error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A), outline = Color(0xFF707973),
    outlineVariant = Color(0xFFBFC9C2), scrim = Color(0xFF000000), surfaceBright = Color(0xFFF5FBF5),
    surfaceContainer = Color(0xFFEAEFEA), surfaceContainerHigh = Color(0xFFE4EAE4), surfaceContainerHighest = Color(0xFFDEE4DE),
    surfaceContainerLow = Color(0xFFEFF5EF), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceDim = Color(0xFFD6DBD6),
)

/** #1B6B4F, dunkel */
internal val ForestDark = darkColorScheme(
    primary = Color(0xFF8CD5B4), onPrimary = Color(0xFF003826), primaryContainer = Color(0xFF005139),
    onPrimaryContainer = Color(0xFFA8F2CF), inversePrimary = Color(0xFF1E6B4F), secondary = Color(0xFFB3CCBE),
    onSecondary = Color(0xFF1F352B), secondaryContainer = Color(0xFF354B41), onSecondaryContainer = Color(0xFFCFE9DA),
    tertiary = Color(0xFFA6CCDF), onTertiary = Color(0xFF083544), tertiaryContainer = Color(0xFF254B5B),
    onTertiaryContainer = Color(0xFFC1E8FC), background = Color(0xFF0F1512), onBackground = Color(0xFFDEE4DE),
    surface = Color(0xFF0F1512), onSurface = Color(0xFFDEE4DE), surfaceVariant = Color(0xFF404944),
    onSurfaceVariant = Color(0xFFBFC9C2), surfaceTint = Color(0xFF8CD5B4), inverseSurface = Color(0xFFDEE4DE),
    inverseOnSurface = Color(0xFF2C322E), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), outline = Color(0xFF8A938D),
    outlineVariant = Color(0xFF404944), scrim = Color(0xFF000000), surfaceBright = Color(0xFF353B37),
    surfaceContainer = Color(0xFF1B211E), surfaceContainerHigh = Color(0xFF252B28), surfaceContainerHighest = Color(0xFF303632),
    surfaceContainerLow = Color(0xFF171D1A), surfaceContainerLowest = Color(0xFF0A0F0C), surfaceDim = Color(0xFF0F1512),
)

/** #0B63A5, hell */
internal val OceanLight = lightColorScheme(
    primary = Color(0xFF36618E), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFD1E4FF),
    onPrimaryContainer = Color(0xFF194975), inversePrimary = Color(0xFFA0CAFD), secondary = Color(0xFF535F70),
    onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFD7E3F8), onSecondaryContainer = Color(0xFF3B4858),
    tertiary = Color(0xFF6B5778), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFF3DAFF),
    onTertiaryContainer = Color(0xFF523F5F), background = Color(0xFFF8F9FF), onBackground = Color(0xFF191C20),
    surface = Color(0xFFF8F9FF), onSurface = Color(0xFF191C20), surfaceVariant = Color(0xFFDFE2EB),
    onSurfaceVariant = Color(0xFF43474E), surfaceTint = Color(0xFF36618E), inverseSurface = Color(0xFF2E3135),
    inverseOnSurface = Color(0xFFEFF0F7), error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A), outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C6CF), scrim = Color(0xFF000000), surfaceBright = Color(0xFFF8F9FF),
    surfaceContainer = Color(0xFFECEEF4), surfaceContainerHigh = Color(0xFFE6E8EE), surfaceContainerHighest = Color(0xFFE1E2E8),
    surfaceContainerLow = Color(0xFFF2F3FA), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceDim = Color(0xFFD8DAE0),
)

/** #0B63A5, dunkel */
internal val OceanDark = darkColorScheme(
    primary = Color(0xFFA0CAFD), onPrimary = Color(0xFF003258), primaryContainer = Color(0xFF194975),
    onPrimaryContainer = Color(0xFFD1E4FF), inversePrimary = Color(0xFF36618E), secondary = Color(0xFFBBC7DB),
    onSecondary = Color(0xFF253140), secondaryContainer = Color(0xFF3B4858), onSecondaryContainer = Color(0xFFD7E3F8),
    tertiary = Color(0xFFD7BEE4), onTertiary = Color(0xFF3B2948), tertiaryContainer = Color(0xFF523F5F),
    onTertiaryContainer = Color(0xFFF3DAFF), background = Color(0xFF111418), onBackground = Color(0xFFE1E2E8),
    surface = Color(0xFF111418), onSurface = Color(0xFFE1E2E8), surfaceVariant = Color(0xFF43474E),
    onSurfaceVariant = Color(0xFFC3C6CF), surfaceTint = Color(0xFFA0CAFD), inverseSurface = Color(0xFFE1E2E8),
    inverseOnSurface = Color(0xFF2E3135), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E), scrim = Color(0xFF000000), surfaceBright = Color(0xFF36393E),
    surfaceContainer = Color(0xFF1D2024), surfaceContainerHigh = Color(0xFF272A2F), surfaceContainerHighest = Color(0xFF32353A),
    surfaceContainerLow = Color(0xFF191C20), surfaceContainerLowest = Color(0xFF0B0E13), surfaceDim = Color(0xFF111418),
)

/** #C2551D, hell */
internal val SunsetLight = lightColorScheme(
    primary = Color(0xFF8E4D2F), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFFFDBCD),
    onPrimaryContainer = Color(0xFF71361A), inversePrimary = Color(0xFFFFB596), secondary = Color(0xFF77574A),
    onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFFFDBCD), onSecondaryContainer = Color(0xFF5D4034),
    tertiary = Color(0xFF675F30), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFEFE3A9),
    onTertiaryContainer = Color(0xFF4E471B), background = Color(0xFFFFF8F6), onBackground = Color(0xFF231A16),
    surface = Color(0xFFFFF8F6), onSurface = Color(0xFF231A16), surfaceVariant = Color(0xFFF5DED5),
    onSurfaceVariant = Color(0xFF53443E), surfaceTint = Color(0xFF8E4D2F), inverseSurface = Color(0xFF382E2A),
    inverseOnSurface = Color(0xFFFFEDE7), error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A), outline = Color(0xFF85736C),
    outlineVariant = Color(0xFFD8C2BA), scrim = Color(0xFF000000), surfaceBright = Color(0xFFFFF8F6),
    surfaceContainer = Color(0xFFFCEAE4), surfaceContainerHigh = Color(0xFFF6E4DE), surfaceContainerHighest = Color(0xFFF1DFD9),
    surfaceContainerLow = Color(0xFFFFF1EC), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceDim = Color(0xFFE8D6D0),
)

/** #C2551D, dunkel */
internal val SunsetDark = darkColorScheme(
    primary = Color(0xFFFFB596), onPrimary = Color(0xFF542106), primaryContainer = Color(0xFF71361A),
    onPrimaryContainer = Color(0xFFFFDBCD), inversePrimary = Color(0xFF8E4D2F), secondary = Color(0xFFE6BEAE),
    onSecondary = Color(0xFF442A1F), secondaryContainer = Color(0xFF5D4034), onSecondaryContainer = Color(0xFFFFDBCD),
    tertiary = Color(0xFFD2C78F), onTertiary = Color(0xFF373106), tertiaryContainer = Color(0xFF4E471B),
    onTertiaryContainer = Color(0xFFEFE3A9), background = Color(0xFF1A110E), onBackground = Color(0xFFF1DFD9),
    surface = Color(0xFF1A110E), onSurface = Color(0xFFF1DFD9), surfaceVariant = Color(0xFF53443E),
    onSurfaceVariant = Color(0xFFD8C2BA), surfaceTint = Color(0xFFFFB596), inverseSurface = Color(0xFFF1DFD9),
    inverseOnSurface = Color(0xFF382E2A), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), outline = Color(0xFFA08D85),
    outlineVariant = Color(0xFF53443E), scrim = Color(0xFF000000), surfaceBright = Color(0xFF423733),
    surfaceContainer = Color(0xFF271E1A), surfaceContainerHigh = Color(0xFF322824), surfaceContainerHighest = Color(0xFF3D322E),
    surfaceContainerLow = Color(0xFF231A16), surfaceContainerLowest = Color(0xFF140C09), surfaceDim = Color(0xFF1A110E),
)

/** #7A4FB5, hell */
internal val LavenderLight = lightColorScheme(
    primary = Color(0xFF6B538C), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFEDDCFF),
    onPrimaryContainer = Color(0xFF533C73), inversePrimary = Color(0xFFD7BAFB), secondary = Color(0xFF645A70),
    onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFEBDDF7), onSecondaryContainer = Color(0xFF4C4357),
    tertiary = Color(0xFF7F525B), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFFFD9DF),
    onTertiaryContainer = Color(0xFF653B43), background = Color(0xFFFFF7FF), onBackground = Color(0xFF1D1A20),
    surface = Color(0xFFFFF7FF), onSurface = Color(0xFF1D1A20), surfaceVariant = Color(0xFFE8E0EB),
    onSurfaceVariant = Color(0xFF4A454E), surfaceTint = Color(0xFF6B538C), inverseSurface = Color(0xFF322F35),
    inverseOnSurface = Color(0xFFF6EEF6), error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A), outline = Color(0xFF7B757F),
    outlineVariant = Color(0xFFCCC4CF), scrim = Color(0xFF000000), surfaceBright = Color(0xFFFFF7FF),
    surfaceContainer = Color(0xFFF3ECF4), surfaceContainerHigh = Color(0xFFEDE6EE), surfaceContainerHighest = Color(0xFFE7E0E8),
    surfaceContainerLow = Color(0xFFF9F1F9), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceDim = Color(0xFFDFD8E0),
)

/** #7A4FB5, dunkel */
internal val LavenderDark = darkColorScheme(
    primary = Color(0xFFD7BAFB), onPrimary = Color(0xFF3B255A), primaryContainer = Color(0xFF533C73),
    onPrimaryContainer = Color(0xFFEDDCFF), inversePrimary = Color(0xFF6B538C), secondary = Color(0xFFCFC2DA),
    onSecondary = Color(0xFF352D40), secondaryContainer = Color(0xFF4C4357), onSecondaryContainer = Color(0xFFEBDDF7),
    tertiary = Color(0xFFF2B7C1), onTertiary = Color(0xFF4B252D), tertiaryContainer = Color(0xFF653B43),
    onTertiaryContainer = Color(0xFFFFD9DF), background = Color(0xFF151218), onBackground = Color(0xFFE7E0E8),
    surface = Color(0xFF151218), onSurface = Color(0xFFE7E0E8), surfaceVariant = Color(0xFF4A454E),
    onSurfaceVariant = Color(0xFFCCC4CF), surfaceTint = Color(0xFFD7BAFB), inverseSurface = Color(0xFFE7E0E8),
    inverseOnSurface = Color(0xFF322F35), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), outline = Color(0xFF958E99),
    outlineVariant = Color(0xFF4A454E), scrim = Color(0xFF000000), surfaceBright = Color(0xFF3B383E),
    surfaceContainer = Color(0xFF211E24), surfaceContainerHigh = Color(0xFF2C292F), surfaceContainerHighest = Color(0xFF37333A),
    surfaceContainerLow = Color(0xFF1D1A20), surfaceContainerLowest = Color(0xFF100D12), surfaceDim = Color(0xFF151218),
)

/** #B3315F, hell */
internal val RoseLight = lightColorScheme(
    primary = Color(0xFF8D4A5C), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = Color(0xFF713344), inversePrimary = Color(0xFFFFB1C3), secondary = Color(0xFF75565D),
    onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFFFD9E0), onSecondaryContainer = Color(0xFF5B3F45),
    tertiary = Color(0xFF7B5733), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFFFDCBE),
    onTertiaryContainer = Color(0xFF60401E), background = Color(0xFFFFF8F7), onBackground = Color(0xFF22191B),
    surface = Color(0xFFFFF8F7), onSurface = Color(0xFF22191B), surfaceVariant = Color(0xFFF3DDE0),
    onSurfaceVariant = Color(0xFF514346), surfaceTint = Color(0xFF8D4A5C), inverseSurface = Color(0xFF382E30),
    inverseOnSurface = Color(0xFFFEEDEF), error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A), outline = Color(0xFF847376),
    outlineVariant = Color(0xFFD6C2C5), scrim = Color(0xFF000000), surfaceBright = Color(0xFFFFF8F7),
    surfaceContainer = Color(0xFFFBEAEC), surfaceContainerHigh = Color(0xFFF5E4E6), surfaceContainerHighest = Color(0xFFEFDEE1),
    surfaceContainerLow = Color(0xFFFFF0F2), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceDim = Color(0xFFE7D6D8),
)

/** #B3315F, dunkel */
internal val RoseDark = darkColorScheme(
    primary = Color(0xFFFFB1C3), onPrimary = Color(0xFF551D2E), primaryContainer = Color(0xFF713344),
    onPrimaryContainer = Color(0xFFFFD9E0), inversePrimary = Color(0xFF8D4A5C), secondary = Color(0xFFE4BDC4),
    onSecondary = Color(0xFF43292F), secondaryContainer = Color(0xFF5B3F45), onSecondaryContainer = Color(0xFFFFD9E0),
    tertiary = Color(0xFFEDBD92), onTertiary = Color(0xFF472A0A), tertiaryContainer = Color(0xFF60401E),
    onTertiaryContainer = Color(0xFFFFDCBE), background = Color(0xFF191113), onBackground = Color(0xFFEFDEE1),
    surface = Color(0xFF191113), onSurface = Color(0xFFEFDEE1), surfaceVariant = Color(0xFF514346),
    onSurfaceVariant = Color(0xFFD6C2C5), surfaceTint = Color(0xFFFFB1C3), inverseSurface = Color(0xFFEFDEE1),
    inverseOnSurface = Color(0xFF382E30), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), outline = Color(0xFF9E8C8F),
    outlineVariant = Color(0xFF514346), scrim = Color(0xFF000000), surfaceBright = Color(0xFF413738),
    surfaceContainer = Color(0xFF261D1F), surfaceContainerHigh = Color(0xFF312829), surfaceContainerHighest = Color(0xFF3C3234),
    surfaceContainerLow = Color(0xFF22191B), surfaceContainerLowest = Color(0xFF140C0E), surfaceDim = Color(0xFF191113),
)

/** #5A6068, hell */
internal val GraphiteLight = lightColorScheme(
    primary = Color(0xFF565F6B), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFDAE3F1),
    onPrimaryContainer = Color(0xFF3E4852), inversePrimary = Color(0xFFBEC7D4), secondary = Color(0xFF5A5F66),
    onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFDEE3EB), onSecondaryContainer = Color(0xFF42474E),
    tertiary = Color(0xFF526070), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFD5E4F7),
    onTertiaryContainer = Color(0xFF3A4857), background = Color(0xFFFBF9FA), onBackground = Color(0xFF1B1C1D),
    surface = Color(0xFFFBF9FA), onSurface = Color(0xFF1B1C1D), surfaceVariant = Color(0xFFE4E2E3),
    onSurfaceVariant = Color(0xFF474748), surfaceTint = Color(0xFF565F6B), inverseSurface = Color(0xFF303031),
    inverseOnSurface = Color(0xFFF2F0F1), error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A), outline = Color(0xFF777778),
    outlineVariant = Color(0xFFC8C6C7), scrim = Color(0xFF000000), surfaceBright = Color(0xFFFBF9FA),
    surfaceContainer = Color(0xFFEFEDEE), surfaceContainerHigh = Color(0xFFEAE7E9), surfaceContainerHighest = Color(0xFFE4E2E3),
    surfaceContainerLow = Color(0xFFF5F3F4), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceDim = Color(0xFFDBD9DB),
)

/** #5A6068, dunkel */
internal val GraphiteDark = darkColorScheme(
    primary = Color(0xFFBEC7D4), onPrimary = Color(0xFF28313B), primaryContainer = Color(0xFF3E4852),
    onPrimaryContainer = Color(0xFFDAE3F1), inversePrimary = Color(0xFF565F6B), secondary = Color(0xFFC2C7CF),
    onSecondary = Color(0xFF2C3137), secondaryContainer = Color(0xFF42474E), onSecondaryContainer = Color(0xFFDEE3EB),
    tertiary = Color(0xFFB9C8DA), onTertiary = Color(0xFF243240), tertiaryContainer = Color(0xFF3A4857),
    onTertiaryContainer = Color(0xFFD5E4F7), background = Color(0xFF131314), onBackground = Color(0xFFE4E2E3),
    surface = Color(0xFF131314), onSurface = Color(0xFFE4E2E3), surfaceVariant = Color(0xFF474748),
    onSurfaceVariant = Color(0xFFC8C6C7), surfaceTint = Color(0xFFBEC7D4), inverseSurface = Color(0xFFE4E2E3),
    inverseOnSurface = Color(0xFF303031), error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6), outline = Color(0xFF919091),
    outlineVariant = Color(0xFF474748), scrim = Color(0xFF000000), surfaceBright = Color(0xFF39393A),
    surfaceContainer = Color(0xFF1F2021), surfaceContainerHigh = Color(0xFF2A2A2B), surfaceContainerHighest = Color(0xFF343536),
    surfaceContainerLow = Color(0xFF1B1C1D), surfaceContainerLowest = Color(0xFF0E0E0F), surfaceDim = Color(0xFF131314),
)
