package io.github.mirkanyorulmaz.todo.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(
            primary = Color(0xFF8BD6B4), onPrimary = Color(0xFF003827),
            primaryContainer = Color(0xFF00513A), onPrimaryContainer = Color(0xFFA7F2CF),
            secondaryContainer = Color(0xFF354B40), onSecondaryContainer = Color(0xFFD0E8DA),
        )
        else -> lightColorScheme(
            primary = Color(0xFF1B6B4F), onPrimary = Color.White,
            primaryContainer = Color(0xFFA7F2CF), onPrimaryContainer = Color(0xFF002115),
            secondaryContainer = Color(0xFFD0E8DA), onSecondaryContainer = Color(0xFF0B1F16),
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
