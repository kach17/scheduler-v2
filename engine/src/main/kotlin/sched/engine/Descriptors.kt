package sched.engine

import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * A typed setting: its stored key, its label, its default and what values are allowed. The settings screen is drawn from
 * [Setting.ALL], so a new setting is one more object here and nothing else.
 */
sealed class Setting<T : Any>(val key: String, val label: String, val default: T) {
    abstract fun read(stored: String): T?
    open fun write(value: T): String = value.toString()
    open fun allows(value: T): Boolean = true
    abstract fun show(value: T, c: Context): String

    class Time(key: String, label: String, default: LocalTime) : Setting<LocalTime>(key, label, default) {
        override fun read(stored: String) = try { LocalTime.parse(stored) } catch (e: DateTimeParseException) { null }
        override fun show(value: LocalTime, c: Context) = Words.time(value, c)
    }

    class Minutes(key: String, label: String, default: Int, val range: IntRange) : Setting<Int>(key, label, default) {
        override fun read(stored: String) = stored.toIntOrNull()?.takeIf { it in range }
        override fun allows(value: Int) = value in range
        override fun show(value: Int, c: Context) = Words.minutes(value)
    }

    class Count(key: String, label: String, default: Int, val range: IntRange) : Setting<Int>(key, label, default) {
        override fun read(stored: String) = stored.toIntOrNull()?.takeIf { it in range }
        override fun allows(value: Int) = value in range
        override fun show(value: Int, c: Context) = value.toString()
    }

    class Switch(key: String, label: String, default: Boolean) : Setting<Boolean>(key, label, default) {
        override fun read(stored: String) = stored.toBooleanStrictOrNull()
        override fun show(value: Boolean, c: Context) = if (value) Words.ON else Words.OFF
    }

    companion object {
        val DAY_START = Time("day.start", Words.SET_DAY_START, LocalTime.of(7, 0))
        val DAY_END = Time("day.end", Words.SET_DAY_END, LocalTime.of(22, 0))
        val QUIET_FROM = Time("quiet.from", Words.SET_QUIET_FROM, LocalTime.of(22, 0))
        val QUIET_TO = Time("quiet.to", Words.SET_QUIET_TO, LocalTime.of(7, 0))
        val LEAD = Minutes("lead", Words.SET_LEAD, 15, 0..Moment.DAY)
        val SNOOZE = Minutes("snooze", Words.SET_SNOOZE, 10, 1..120)
        val NAGS = Count("nags", Words.SET_NAGS, 3, 0..10)
        val CLOCK_24 = Switch("clock24", Words.SET_CLOCK_24, true)
        val ALL: List<Setting<*>> = listOf(DAY_START, DAY_END, QUIET_FROM, QUIET_TO, LEAD, SNOOZE, NAGS, CLOCK_24)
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

    val dayStart get() = this[Setting.DAY_START]
    val dayEnd get() = this[Setting.DAY_END]
    val quietFrom get() = this[Setting.QUIET_FROM]
    val quietTo get() = this[Setting.QUIET_TO]
    val clock24 get() = this[Setting.CLOCK_24]

    fun isQuiet(t: LocalTime) = if (quietFrom <= quietTo) t >= quietFrom && t < quietTo else t >= quietFrom || t < quietTo
}

/** Change one setting, from the settings screen. */
data class Configure<T : Any>(val setting: Setting<T>, val value: T) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution {
        if (!setting.allows(value)) return Resolution.Fail(Failure.INVALID, Words.notAllowed(setting.label))
        val before = s.settingRows[setting.key]
        val after = SettingRow(setting.key, setting.write(value))
        if (before == after || (before == null && value == setting.default)) return Resolution.Apply(emptyList(), Words.unchanged(setting.label))
        return Resolution.Apply(listOf(Change(before, after)), Words.setTo(setting.label, setting.show(value, c)))
    }
}

/** What the phone must allow for a feature to work. The app reports which are met; each has one way to fix it. */
enum class Requirement(val label: String, val why: String) {
    MICROPHONE(Words.REQ_MIC, Words.WHY_MIC),
    SPEECH_PACK(Words.REQ_SPEECH, Words.WHY_SPEECH),
    NOTIFICATIONS(Words.REQ_NOTIFY, Words.WHY_NOTIFY),
    EXACT_ALARMS(Words.REQ_ALARMS, Words.WHY_ALARMS);

    val fix: Button get() = Button.SetUp(name)
}

data class RequirementStatus(val requirement: Requirement, val met: Boolean)

/** Which requirements are met right now. Implemented by the app; the engine never asks Android itself. */
fun interface Permissions { fun has(r: Requirement): Boolean }
