package sched.engine

import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * A typed setting: its stored key, its label, its default and what values are allowed. The settings screen is drawn from
 * [Setting.ALL], so a new setting is one more object here and nothing else.
 */
sealed class Setting<T : Any>(val key: String, val label: String, val section: Section, val default: T) {
    abstract fun read(stored: String): T?
    open fun write(value: T): String = value.toString()
    open fun allows(value: T): Boolean = true
    abstract fun show(value: T, c: Context): String

    /** Where a setting is shown, in this order. */
    enum class Section(val label: String) { DAY(Words.SECTION_DAY), QUIET(Words.SECTION_QUIET), REMINDERS(Words.SECTION_REMINDERS) }

    class Time(key: String, label: String, section: Section, default: LocalTime) : Setting<LocalTime>(key, label, section, default) {
        override fun read(stored: String) = try { LocalTime.parse(stored) } catch (e: DateTimeParseException) { null }
        override fun show(value: LocalTime, c: Context) = Words.time(value, c)
    }

    /** A whole number, offered as a few `choices`; `minutes` says whether it reads as a length or a count. */
    class Number(key: String, label: String, section: Section, default: Int, val choices: List<Int>, private val minutes: Boolean) :
        Setting<Int>(key, label, section, default) {
        private val range = choices.min()..choices.max()
        override fun read(stored: String) = stored.toIntOrNull()?.takeIf { it in range }
        override fun allows(value: Int) = value in range
        override fun show(value: Int, c: Context) = if (minutes) Words.minutes(value) else Words.times(value)
    }

    companion object {
        val DAY_START = Time("day.start", Words.SET_DAY_START, Section.DAY, LocalTime.of(7, 0))
        val DAY_END = Time("day.end", Words.SET_DAY_END, Section.DAY, LocalTime.of(22, 0))
        val QUIET_FROM = Time("quiet.from", Words.SET_QUIET_FROM, Section.QUIET, LocalTime.of(22, 0))
        val QUIET_TO = Time("quiet.to", Words.SET_QUIET_TO, Section.QUIET, LocalTime.of(7, 0))
        val LEAD = Number("lead", Words.SET_LEAD, Section.REMINDERS, 15, listOf(0, 5, 10, 15, 30, 60, 120), minutes = true)
        val SNOOZE = Number("snooze", Words.SET_SNOOZE, Section.REMINDERS, 10, listOf(5, 10, 15, 30, 60), minutes = true)
        val NAGS = Number("nags", Words.SET_NAGS, Section.REMINDERS, 3, listOf(0, 1, 2, 3, 5), minutes = false)
        val ALL: List<Setting<*>> = listOf(DAY_START, DAY_END, QUIET_FROM, QUIET_TO, LEAD, SNOOZE, NAGS)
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
