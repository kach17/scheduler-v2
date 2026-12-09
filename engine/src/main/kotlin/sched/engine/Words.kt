package sched.engine

import sched.parser.DayPart
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Every word the engine says, in one place, so app, widget, notification and speech say the same thing. English only for now. */
object Words {
    const val UNDO = "Undo"
    const val TYPE_IT = "Type it"
    const val SET_UP = "Set up"
    const val RESTORE = "Restore"
    const val YES = "Yes"
    const val NO = "No"
    const val THIS_ONE = "This one"
    const val ALL = "All"

    const val ASK_TITLE = "What is it?"
    const val ASK_WHICH = "Which one?"
    const val ASK_SCOPE = "Just this one, or all of them?"
    const val NOT_CAUGHT = "I didn't catch that"
    const val NOTHING_CHANGED = "Okay, nothing changed"
    const val UNDONE = "Undone"
    const val NOTHING_PLANNED = "Nothing planned"
    const val NEXT = "Next"
    const val TASKS = "Tasks"
    const val MISSED = "Missed"
    const val NOW = "Now"
    const val ON = "On"
    const val OFF = "Off"
    const val SET_DAY_START = "Day starts"
    const val SET_DAY_END = "Day ends"
    const val SET_QUIET_FROM = "Quiet from"
    const val SET_QUIET_TO = "Quiet until"
    const val SET_LEAD = "Ring before appointments"
    const val SET_SNOOZE = "Snooze for"
    const val SET_NAGS = "Ring again if not answered"
    const val SECTION_DAY = "Your day"
    const val SECTION_QUIET = "Quiet hours"
    const val SECTION_REMINDERS = "Reminders"
    const val SECTION_PHONE = "On this phone"
    const val SECTION_DATA = "Your data"
    const val SETTINGS = "Settings"
    const val EXPORT = "Export"
    const val IMPORT = "Import"
    const val EXPORT_WHY = "Save everything to a file you keep"
    const val IMPORT_WHY = "Replace everything with a saved file"
    const val NOT_A_BACKUP = "that is not a saved file from this app"
    const val EXPORTED = "Saved to your file"
    const val NOT_NOW = "Not now"
    const val ALLOW = "Allow"
    const val READY = "On"
    const val REQ_MIC = "Microphone"
    const val REQ_SPEECH = "Offline speech"
    const val REQ_NOTIFY = "Notifications"
    const val REQ_ALARMS = "Exact alarms"
    const val WHY_MIC = "So you can say what to add"
    const val WHY_SPEECH = "So speech works without the internet"
    const val WHY_NOTIFY = "So reminders can reach you"
    const val WHY_ALARMS = "So reminders ring on the minute"
    const val DONE = "Done"
    const val SNOOZE = "Snooze"
    const val CHANNEL_RINGS = "Reminders"
    const val CHANNEL_NOTICES = "Results"
    const val CHANNEL_MISSED = "Missed while off"
    const val MISSED_TITLE = "Missed while your phone was off"
    // The app's own labels, kept here too so every surface uses one wording source.
    const val HOLD_TO_TALK = "Hold to talk"
    const val LISTENING = "Listening…"
    const val TALK = "Talk"
    const val TYPE = "Type"
    const val TYPE_HINT = "What should I add?"
    const val SEND = "Send"
    const val CLOSE = "Close"
    const val TODAY = "Today"
    const val SAVE = "Save"
    const val DELETE = "Delete"
    const val DISCARDED = "Discarded"
    const val ANY_TIME = "Any time"
    const val NO_TIME = "No time"
    const val DAY_LABEL = "Day"
    const val TIME_LABEL = "Time"
    const val LENGTH = "Length"
    const val WHEN = "When"
    const val REPEATS = "Repeats"
    const val NEVER = "Never"
    const val DAILY = "Daily"
    const val WEEKDAYS = "Weekdays"
    const val WEEKLY = "Weekly"
    const val MONTHLY = "Monthly"
    const val CUSTOM = "As it is"
    const val NEEDS_TITLE = "Give it a title"
    const val NEEDS_TIME = "This needs a time"
    const val PREVIOUS = "Previous"
    const val NEXT_MONTH = "Next"
    const val OPEN_MONTH = "Choose a day"
    const val DEADLINE_FIRST = "the deadline is before it starts"
    const val TITLE_TOO_LONG = "the title is too long"

    fun askWhen(date: LocalDate?, c: Context): String = when {
        date == null -> "When?"
        isNear(date, c) -> "What time ${day(date, c).lowercase()}?"
        else -> "What time on ${day(date, c)}?"
    }
    fun askMoveTo(title: String) = "Move $title to when?"
    fun askPast(m: Moment, c: Context) = "${at(m, c)} has passed. Keep it?"
    fun askDuplicate(title: String, m: Moment?, c: Context) = "You already have $title${m?.let { " " + at(it, c) } ?: ""}. Add it again?"
    fun askFull(date: LocalDate, part: DayPart?, c: Context) = "${day(date, c)}${part?.let { " " + it.name.lowercase() } ?: ""} is full. When instead?"

    fun added(item: Item, notes: List<String>, c: Context) = line("Added", item.title, whenOf(item, c), notes)
    fun saved(item: Item, notes: List<String>, c: Context) = line("Saved", item.title, whenOf(item, c), notes)
    fun moved(title: String, to: Moment, notes: List<String>, c: Context) = line("Moved", title, at(to, c), notes)
    fun deleted(title: String, one: Moment?, c: Context) = line("Deleted", title, one?.let { at(it, c) }, emptyList())
    fun done(title: String) = "Done, $title"
    fun alreadyDone(title: String) = "$title is already done"
    fun skipped(title: String, m: Moment?, c: Context) = line("Skipped", title, m?.let { at(it, c) }, emptyList())
    fun alreadySkipped(title: String) = "$title is already skipped"
    fun overlaps(title: String) = "overlaps $title"
    fun ringsAt(t: LocalTime, c: Context) = "rings at ${time(t, c)}"
    fun noTime(title: String) = "$title has no time to move"
    fun snoozed(title: String, until: Moment, c: Context) = "Snoozed, $title, until ${time(until.time, c)}"
    fun overdue(deadline: Moment, c: Context) = "Overdue since ${day(deadline.date, c)}"
    fun startsIn(minutes: Int) = "In ${minutes(minutes)}"
    fun cannotRing(r: Requirement) = "won't ring: ${r.label.lowercase()} off"
    fun setTo(label: String, value: String) = "$label: $value"
    fun unchanged(label: String) = "$label is unchanged"
    fun notAllowed(label: String) = "$label can't be set to that"
    /** The kind's name as a label: "Task", "Appointment", "Reminder". */
    fun kind(k: Kind) = k.name.replaceFirstChar { it.uppercase() }
    fun month(ym: java.time.YearMonth) = ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.year
    /** "M", "T", ... for the month grid's header. */
    fun weekdayLetter(d: java.time.DayOfWeek) = d.getDisplayName(TextStyle.NARROW, Locale.ENGLISH)
    /** The widget's count of what needs the person; nothing when nothing does. */
    fun needYou(n: Int) = when (n) { 0 -> ""; 1 -> "1 thing needs you"; else -> "$n things need you" }
    fun times(n: Int) = when (n) { 0 -> "Never"; 1 -> "Once"; 2 -> "Twice"; else -> "$n times" }
    fun imported(items: Int) = "Imported, $items ${if (items == 1) "item" else "items"}"
    fun minutes(m: Int) = when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }

    fun failure(f: Failure, detail: String): String = when (f) {
        Failure.NOTHING_HEARD -> NOT_CAUGHT
        Failure.VOICE_FAILED -> "Voice isn't working right now"
        Failure.NOT_UNDERSTOOD -> "I didn't understand that"
        Failure.INVALID -> "That doesn't work: $detail"
        Failure.NOT_FOUND -> "I can't find $detail"
        Failure.NOT_REPEATING -> "$detail doesn't repeat"
        Failure.GONE -> "That item no longer exists"
        Failure.UNDO_GONE -> "Can't undo, it has changed since"
        Failure.STORAGE_FAILED -> "Couldn't save. Nothing changed"
        Failure.PERMISSION_MISSING -> "$detail is off"
    }

    fun rangeTitle(range: Span, c: Context): String {
        val days = ChronoUnit.DAYS.between(range.start.date, range.end.date)
        return if (days <= 1) day(range.start.date, c) else if (range.start.date == c.today) "This week" else "From ${day(range.start.date, c)}"
    }
    /** When an occurrence is: "15:00", or with its day ("Thu 15:00") where the day is not already clear. Null with no time. */
    fun timeOf(o: Occurrence, c: Context, withDay: Boolean = false): String? = o.start?.let { if (withDay) at(it, c) else time(it.time, c) }

    /** One occurrence as a line: "15:00  Dentist", or "Thu 15:00  Dentist". Every list, widget and notification uses this. */
    fun entry(o: Occurrence, c: Context, withDay: Boolean = false): String = listOfNotNull(timeOf(o, c, withDay), o.item.title).joinToString("  ")

    fun list(entries: List<Occurrence>, c: Context): String =
        if (entries.isEmpty()) NOTHING_PLANNED
        else entries.take(5).joinToString(", ") { entry(it, c) } + if (entries.size > 5) ", and ${entries.size - 5} more" else ""
    fun next(o: Occurrence?, c: Context) = o?.let { "$NEXT: ${entry(it, c, withDay = true)}" } ?: NOTHING_PLANNED

    /** "Today 15:00", "Thu 15:00", "Thu 17 Dec 15:00". */
    fun at(m: Moment, c: Context) = "${day(m.date, c)} ${time(m.time, c)}"

    fun day(d: LocalDate, c: Context): String {
        val diff = ChronoUnit.DAYS.between(c.today, d)
        val wd = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        return when {
            diff == 0L -> "Today"
            diff == 1L -> "Tomorrow"
            diff == -1L -> "Yesterday"
            diff in 2..6 -> wd
            d.year == c.today.year -> "$wd ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"
            else -> "$wd ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.year}"
        }
    }

    fun time(t: LocalTime, c: Context): String = t.format(if (c.clock24) H24 else H12)

    private fun isNear(d: LocalDate, c: Context) = ChronoUnit.DAYS.between(c.today, d) in -1..1
    private fun whenOf(item: Item, c: Context): String? = item.start?.let { at(it, c) }
        ?: item.deadline?.let { d -> "due ${day(d.date, c)}" + if (d.time == END_OF_DAY) "" else " ${time(d.time, c)}" }
    private fun line(verb: String, title: String, whenText: String?, notes: List<String>) =
        (listOfNotNull(verb, title, whenText) + notes).joinToString(", ")

    private val END_OF_DAY = LocalTime.of(23, 59)
    private val H24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
}
