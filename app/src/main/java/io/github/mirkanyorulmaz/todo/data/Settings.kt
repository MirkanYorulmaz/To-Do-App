package io.github.mirkanyorulmaz.todo.data

import android.content.Context
import androidx.core.content.edit
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeColor(val label: String) {
    /** Farben des Hintergrundbilds, gibt es ab Android 12. */
    SYSTEM("Hintergrund"),
    CLEAR("Klar"),
    FOREST("Wald"),
    SEA("Meer"),
    SUNSET("Abendrot"),
    BERRY("Beere"),
    NIGHT("Nacht");

    /** „Nacht“ hat keine helle Fassung. */
    val alwaysDark get() = this == NIGHT

    companion object {
        /** Bis Version 1.1.78 gab es andere Farbthemen; jedes geht in das ähnlichste neue über. */
        private val renamed = mapOf("OCEAN" to SEA, "LAVENDER" to BERRY, "ROSE" to BERRY, "GRAPHITE" to CLEAR)

        fun of(name: String?) = entries.find { it.name == name } ?: renamed[name]
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("Wie System"), LIGHT("Hell"), DARK("Dunkel");

    fun dark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/** Größe von Einträgen, Knöpfen und Schrift in Listen, Widgets und Eingabe. */
enum class EntrySize(val label: String) {
    TINY("Sehr klein"), SMALL("Klein"), MEDIUM("Mittel"), LARGE("Groß");

    companion object {
        fun of(name: String?) = entries.find { it.name == name } ?: SMALL
    }
}

data class Look(val color: ThemeColor = ThemeColor.SYSTEM, val mode: ThemeMode = ThemeMode.SYSTEM) {
    fun dark(systemDark: Boolean) = color.alwaysDark || mode.dark(systemDark)

    companion object {
        /** Unbekannte Namen, z. B. aus einer neueren Version, fallen auf den Standard zurück. */
        fun of(color: String?, mode: String?) = Look(
            ThemeColor.of(color) ?: ThemeColor.SYSTEM,
            ThemeMode.entries.find { it.name == mode } ?: ThemeMode.SYSTEM,
        )
    }
}

/**
 * Womit das letzte neue Todo gespeichert wurde. Der Termin ist entweder [quick], eine Dauer ab jetzt ([minutes])
 * oder eine Uhrzeit ([time], Minute des Tages); das Datum selbst wäre beim nächsten Mal schon vorbei.
 */
data class LastChoice(
    val quick: QuickTime? = QuickTime.HOUR_1,
    val minutes: Int? = null,
    val time: Int? = null,
    val leadMinutes: Int? = 0,
    val vibrate: Boolean? = null,
) {
    fun due(now: Long, zone: ZoneId): Long? = when {
        quick != null -> quick.resolve(now, zone)
        minutes != null -> Schedule.inMinutes(now, minutes)
        time != null -> Schedule.withTime(null, LocalTime.of(time / 60, time % 60), now, zone)
        else -> null
    }
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(Look.of(prefs.getString("color", null), prefs.getString("mode", null)))
    val look: StateFlow<Look> = state.asStateFlow()

    private val sizeState = MutableStateFlow(EntrySize.of(prefs.getString("size", null)))
    val size: StateFlow<EntrySize> = sizeState.asStateFlow()

    fun setSize(size: EntrySize) {
        prefs.edit { putString("size", size.name) }
        sizeState.value = size
    }

    private val vibrateState = MutableStateFlow(prefs.getBoolean("vibrate", false))

    /** Gilt für alle Todos, bei denen nichts anderes gewählt ist. */
    val vibrate: StateFlow<Boolean> = vibrateState.asStateFlow()

    fun setVibrate(on: Boolean) {
        prefs.edit { putBoolean("vibrate", on) }
        // Der neue Standard soll auch für das nächste Todo gelten.
        lastPrefs.edit { remove("vibrate") }
        vibrateState.value = on
    }

    private val lastPrefs = context.getSharedPreferences("last_choice", Context.MODE_PRIVATE)

    var last: LastChoice
        get() {
            fun int(key: String, range: IntRange) = lastPrefs.getInt(key, -1).takeIf { it in range }
            val quick = QuickTime.entries.find { it.name == lastPrefs.getString("quick", null) }
            val minutes = int("minutes", 1..Int.MAX_VALUE)
            val time = int("time", 0..1439)
            return LastChoice(
                quick = quick ?: QuickTime.HOUR_1.takeIf { minutes == null && time == null }, minutes = minutes, time = time,
                leadMinutes = if (lastPrefs.contains("lead")) int("lead", 0..Limits.LEAD.toInt()) else 0,
                vibrate = if (lastPrefs.contains("vibrate")) lastPrefs.getBoolean("vibrate", false) else null,
            )
        }
        set(choice) = lastPrefs.edit {
            clear()
            choice.quick?.let { putString("quick", it.name) }
            choice.minutes?.let { putInt("minutes", it) }
            choice.time?.let { putInt("time", it) }
            // -1 = keine Erinnerung
            putInt("lead", choice.leadMinutes ?: -1)
            choice.vibrate?.let { putBoolean("vibrate", it) }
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
