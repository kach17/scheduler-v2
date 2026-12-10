package sched.engine

import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * A typed setting: its stored key, its label, its default and what values are allowed. Which settings the person sees, and in
 * what order, is the settings screen model's decision ([SettingsModel]): a setting existing does not put it on screen.
 */
sealed class Setting<T : Any>(val key: String, val label: String, val default: T) {
    abstract fun read(stored: String): T?
    open fun write(value: T): String = value.toString()
    open fun allows(value: T): Boolean = true
    abstract fun show(value: T, c: Context): String

    /** A stretch of the day from one time to another, which may run past midnight. */
    class Hours(key: String, label: String, default: Stretch) : Setting<Stretch>(key, label, default) {
        override fun read(stored: String): Stretch? {
            val parts = stored.split('-')
            if (parts.size != 2) return null
            return try { Stretch(LocalTime.parse(parts[0]), LocalTime.parse(parts[1])) } catch (e: DateTimeParseException) { null }
        }
        override fun write(value: Stretch) = "${value.from}-${value.to}"
        override fun show(value: Stretch, c: Context) = Words.stretch(value.from, value.to, c)
    }

    /** A length in minutes, offered as a few `choices`. */
    class Minutes(key: String, label: String, default: Int, val choices: List<Int>) : Setting<Int>(key, label, default) {
        override fun read(stored: String) = stored.toIntOrNull()?.takeIf { it in choices }
        override fun allows(value: Int) = value in choices
        override fun show(value: Int, c: Context) = Words.before(value)
    }

    class Switch(key: String, label: String, default: Boolean) : Setting<Boolean>(key, label, default) {
        override fun read(stored: String) = stored.toBooleanStrictOrNull()
        override fun show(value: Boolean, c: Context) = if (value) Words.ON else Words.OFF
    }

    /** One of a few words, each its own label. */
    class Choice(key: String, label: String, default: String, val choices: List<String>) : Setting<String>(key, label, default) {
        override fun read(stored: String) = stored.takeIf { it in choices }
        override fun allows(value: String) = value in choices
        override fun show(value: String, c: Context) = value
    }

    companion object {
        /** Nothing is planned and nothing rings inside it; the waking day is the rest. */
        val SLEEP = Hours("sleep", Words.SET_SLEEP, Stretch(LocalTime.of(23, 0), LocalTime.of(7, 0)))
        /** How long before an appointment it rings, unless the item says otherwise. */
        val LEAD = Minutes("lead", Words.SET_LEAD, 15, listOf(0, 5, 10, 15, 30, 60))
        /** An unanswered ring comes back [Settings.NAGS] more times, [NAG_GAP] minutes apart. */
        val RING_AGAIN = Switch("ring.again", Words.SET_RING_AGAIN, true)
        val SPOKEN = Switch("spoken", Words.SET_SPOKEN, true)
        val THEME = Choice("theme", Words.SET_THEME, Words.THEME_SYSTEM, listOf(Words.THEME_SYSTEM, Words.THEME_LIGHT, Words.THEME_DARK))
        val ALL: List<Setting<*>> = listOf(SLEEP, LEAD, RING_AGAIN, SPOKEN, THEME)
    }
}

/** From one time of day to another; past midnight when `to` is not after `from`. */
data class Stretch(val from: LocalTime, val to: LocalTime) {
    operator fun contains(t: LocalTime) = when {
        from == to -> false
        from < to -> t >= from && t < to
        else -> t >= from || t < to
    }
}

/** One stored setting. A row like any other, so changing a setting is undoable. */
data class SettingRow(val name: String, val value: String) : Row {
    override val key get() = keyOf(name)
    companion object { fun keyOf(name: String) = "s$name" }
}

/** Typed access to the stored settings, with defaults for anything never set or stored broken. */
class Settings(private val stored: Map<String, String> = emptyMap()) {
    operator fun <T : Any> get(s: Setting<T>): T = stored[s.key]?.let { s.read(it) } ?: s.default

    val sleep get() = this[Setting.SLEEP]
    /** The waking day: from the end of sleep to its start (to the end of the day when sleep starts after midnight). */
    val dayStart: LocalTime get() = sleep.to
    val dayEnd: LocalTime get() = if (sleep.from > sleep.to) sleep.from else LocalTime.of(23, 59)
    val quietTo: LocalTime get() = sleep.to
    /** How many times an unanswered ring comes back. */
    val nags get() = if (this[Setting.RING_AGAIN]) NAGS else 0

    fun isQuiet(t: LocalTime) = t in sleep

    companion object { const val NAGS = 3 }
}

/** Change one setting, from the settings screen. */
data class Configure<T : Any>(val setting: Setting<T>, val value: T) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution {
        if (!setting.allows(value)) return Resolution.Fail(Failure.INVALID, Words.notAllowed(setting.label))
        val before = s.settingRows[setting.key]
        val after = SettingRow(setting.key, setting.write(value))
        if (before == after || (before == null && value == setting.default)) return Resolution.Say(Words.unchanged(setting.label))
        return Resolution.Apply(listOf(Change(before, after)), Words.setTo(setting.label, setting.show(value, c)))
    }
}

/** What the phone must allow for a feature to work. The app reports which are met; each has one way to fix it. */
enum class Requirement(val label: String, val why: String) {
    MICROPHONE(Words.REQ_MIC, Words.WHY_MIC),
    SPEECH_PACK(Words.REQ_SPEECH, Words.WHY_SPEECH),
    NOTIFICATIONS(Words.REQ_NOTIFY, Words.WHY_NOTIFY),
    EXACT_ALARMS(Words.REQ_ALARMS, Words.WHY_ALARMS);

    val fix: Button get() = Button.SetUp(this)
}

data class RequirementStatus(val requirement: Requirement, val met: Boolean)

/**
 * What the phone says about itself: which requirements are met, and whether it shows a 24-hour clock (every surface follows
 * the phone's own choice). Implemented by the app; the engine never asks Android itself.
 */
interface Device {
    fun has(r: Requirement): Boolean
    val clock24: Boolean get() = true

    /** Everything allowed, 24-hour clock: for checks and anywhere no phone is involved. */
    object Allowing : Device { override fun has(r: Requirement) = true }
}
