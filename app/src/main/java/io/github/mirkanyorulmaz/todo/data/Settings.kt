package io.github.mirkanyorulmaz.todo.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeColor(val label: String) {
    /** Farben des Hintergrundbilds, gibt es ab Android 12. */
    SYSTEM("Systemfarbe"),
    FOREST("Wald"),
    OCEAN("Ozean"),
    SUNSET("Abendrot"),
    LAVENDER("Lavendel"),
    ROSE("Rose"),
    GRAPHITE("Graphit"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Wie System"), LIGHT("Hell"), DARK("Dunkel");

    fun dark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

data class Look(val color: ThemeColor = ThemeColor.SYSTEM, val mode: ThemeMode = ThemeMode.SYSTEM) {
    companion object {
        /** Unbekannte Namen, z. B. aus einer neueren Version, fallen auf den Standard zurück. */
        fun of(color: String?, mode: String?) = Look(
            ThemeColor.entries.find { it.name == color } ?: ThemeColor.SYSTEM,
            ThemeMode.entries.find { it.name == mode } ?: ThemeMode.SYSTEM,
        )
    }
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(Look.of(prefs.getString("color", null), prefs.getString("mode", null)))
    val look: StateFlow<Look> = state.asStateFlow()

    private val vibrateState = MutableStateFlow(prefs.getBoolean("vibrate", false))

    /** Gilt für alle Todos, bei denen nichts anderes gewählt ist. */
    val vibrate: StateFlow<Boolean> = vibrateState.asStateFlow()

    fun setVibrate(on: Boolean) {
        prefs.edit { putBoolean("vibrate", on) }
        vibrateState.value = on
    }

    private val ideaPrefs = context.getSharedPreferences("idea_uses", Context.MODE_PRIVATE)

    /** Wie oft ein Vorschlag auf diesem Handy eingetragen wurde, nach Titel. */
    fun ideaUses(): Map<String, Int> = ideaPrefs.all.mapNotNull { (title, n) -> (n as? Int)?.let { title to it } }.toMap()

    fun countIdea(idea: CareIdea) = ideaPrefs.edit { putInt(idea.title, ideaPrefs.getInt(idea.title, 0) + 1) }

    fun setLook(look: Look) {
        prefs.edit {
            putString("color", look.color.name)
            putString("mode", look.mode.name)
        }
        state.value = look
    }
}
