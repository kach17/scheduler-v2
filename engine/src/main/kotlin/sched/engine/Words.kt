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
    const val UNDONE = "Undone"
    const val NOTHING_PLANNED = "Nothing planned"
    const val NEXT = "Next"
    const val TASKS = "Tasks"
    const val MISSED = "From earlier"
    const val NOW = "Now"
    const val ON = "On"
    const val OFF = "Off"
    const val SET_SLEEP = "Sleep hours"
    const val SET_LEAD = "Heads-up"
    const val SET_RING_AGAIN = "Ring again"
    const val SET_SPOKEN = "Spoken replies"
    const val SET_THEME = "Theme"
    const val THEME_SYSTEM = "System"
    const val THEME_LIGHT = "Light"
    const val THEME_DARK = "Dark"
    const val WHY_SLEEP = "Nothing is planned or rings then"
    const val WHY_LEAD = "Before appointments"
    const val WHY_RING_AGAIN = "Up to 3 more times, 10 min apart"
    const val WHY_SPOKEN = "After you speak"
    const val GROUP_SETUP = "Needs setting up"
    const val GROUP_DAY = "Your day"
    const val GROUP_APP = "The app"
    const val GROUP_DATA = "Your data"
    const val ON_THIS_PHONE = "Everything stays on this phone"
    const val SETTINGS = "Settings"
    const val SETTINGS_SETUP = "Settings, something needs setting up"
    const val EXPORT = "Save a copy"
    const val IMPORT = "Restore a copy"
    const val EXPORT_WHY = "Everything, to a file you keep"
    const val IMPORT_WHY = "Replaces everything with the file"
    const val NOT_A_BACKUP = "that is not a saved file from this app"
    const val EXPORTED = "Saved to your file"
    fun unreadable(n: Int) = if (n == 1) "1 saved entry couldn't be read" else "$n saved entries couldn't be read"
    const val ALLOW = "Allow"
    const val START = "Start"
    const val FIRST_RUN = "Before you start"
    const val CHANGE_LATER = "Anything you skip can be set up later in Settings"
    const val REQ_MIC = "Microphone"
    const val REQ_SPEECH = "Offline speech"
    const val REQ_NOTIFY = "Notifications"
    const val REQ_ALARMS = "Exact alarms"
    const val WHY_MIC = "So you can say what to add"
    const val WHY_SPEECH = "So speech works without the internet"
    const val WHY_NOTIFY = "So reminders can reach you"
    const val WHY_ALARMS = "So reminders ring on the minute"
    const val DONE = "Done"
    const val SNOOZE = "Snooze 10 min"
    const val CHANNEL_RINGS = "Reminders"
    const val CHANNEL_NOTICES = "Results"
    const val CHANNEL_MISSED = "While your phone was off"
    const val MISSED_TITLE = "While your phone was off"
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
    const val ADD = "Add"
    const val CANCEL = "Cancel"
    const val TITLE = "Title"
    const val DATE = "Date"
    const val TIME = "Time"
    const val MORE = "More"
    const val KIND = "Kind"
    const val HEADS_UP = "Heads-up"
    /** Nothing is left today, planned or not: one line for every case, on the status line and the widget. */
    const val FREE = "You're free!"
    /** After the app closed unexpectedly: what happened is on the phone, and sharing it helps fix it. */
    const val CRASHED = "The app closed unexpectedly last time. Share what happened, so it can be fixed?"
    const val SHARE = "Share"
    /** A step failed inside the app; it was kept to be fixed, and the app carries on. */
    const val WENT_WRONG = "Something went wrong. Try again"
    const val NOT_NOW = "Not now"
    const val TODO = "To do"
    const val EARLIER = "Earlier"
    const val ANYTIME = "Anytime"
    const val LATER_TODAY = "Later today"
    const val TOMORROW = "Tomorrow"
    const val HINT_FINISH = "Hold a block to finish it"
    const val LET_GO = "Let it go"
    const val FULL_DAY = "today is now full"
    const val MOVE_ALL = "Move all to tomorrow"
    const val ASK_SETTLE = "Decide"
    const val BACK = "Back"
    const val OK = "OK"
    const val STEP_NEXT = "Next"
    const val STARTS = "Starts"
    const val ENDS = "Ends"
    const val AT = "At"
    const val BEDTIME = "Bedtime"
    const val WAKE_UP = "Wake up"
    const val NEW_ITEM = "New"
    const val FINISH = "Finish"
    const val LET_GO_TO_CANCEL = "Let go to cancel"
    const val SLIDE_OFF_TO_CANCEL = "Slide off to cancel"
    const val DELETE = "Delete"
    const val DISCARDED = "Discarded"
    const val ANY_TIME = "Any time"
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

    /** With `seen`, the result is on screen (its day turned to, its block pulsing), so the line leaves out when: it is in view. */
    fun added(item: Item, notes: List<String>, c: Context, seen: Boolean = false) = line("Added", item.title, whenOf(item, c).takeUnless { seen }, notes)
    fun saved(item: Item, notes: List<String>, c: Context, seen: Boolean = false) = line("Saved", item.title, whenOf(item, c).takeUnless { seen }, notes)
    fun moved(title: String, to: Moment, notes: List<String>, c: Context, seen: Boolean = false) = line("Moved", title, at(to, c).takeUnless { seen }, notes)
    fun deleted(title: String, one: Moment?, c: Context) = line("Deleted", title, one?.let { at(it, c) }, emptyList())
    fun done(title: String) = "Done, $title"
    fun alreadyDone(title: String) = "$title is already done"
    fun notFound(words: String) = if (words.isBlank()) "Couldn't find that" else "Couldn't find $words"
    /** "did I take my pills": done, or not yet with when it is. */
    fun doneYet(o: Occurrence, c: Context) = if (o.done) "Yes, ${o.item.title} is done"
        else listOfNotNull("Not yet: ${o.item.title}", o.start?.let { at(it, c) }).joinToString(", ")
    fun askNewOrChange(title: String) = "A new one, or move $title?"
    const val ADD_NEW = "Add new"
    fun moveItem(title: String) = "Move $title"
    fun skipped(title: String, m: Moment?, c: Context) = line("Skipped", title, m?.let { at(it, c) }, emptyList())
    fun alreadySkipped(title: String) = "$title is already skipped"
    fun overlaps(title: String) = "overlaps $title"
    fun ringsAt(t: LocalTime, c: Context) = "rings at ${time(t, c)}"
    fun noTime(title: String) = "$title has no time to move"
    fun snoozed(title: String, until: Moment, c: Context) = "Snoozed, $title, until ${time(until.time, c)}"
    fun overdue(deadline: Moment, c: Context) = "Was due ${day(deadline.date, c).lowercase().takeIf { isNear(deadline.date, c) } ?: day(deadline.date, c)}"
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
    /** The to-do button, for a screen reader: "To do, 3". */
    fun todo(n: Int) = "$TODO, $n"
    /** An Earlier row's old time: "was 09:00", "was Mon 09:00". */
    fun was(m: Moment, c: Context) = "was " + if (m.date == c.today) time(m.time, c) else at(m, c)
    /** Something moved on again and again: one plain question, no blame. */
    fun askSettle(moves: Int) = "Moved $moves times. Tomorrow, or let it go?"
    fun movedAll(n: Int) = if (n == 1) "Moved 1 to tomorrow" else "Moved $n to tomorrow"
    /** A reminder ringing while the app is open. */
    fun ringing(title: String) = "$title, now"
    /** A task's ring: starting is the hard part, so the words are about starting. */
    fun timeToStart(title: String) = "Time to start: $title"
    /** How full a day is, for the month's spoken days. */
    fun things(n: Int) = when (n) { 0 -> NOTHING_PLANNED; 1 -> "1 thing"; else -> "$n things" }
    /** Another day's status line: how it starts. */
    fun first(title: String, t: LocalTime, c: Context) = "First: $title at ${time(t, c)}"
    /**
     * How what is on now or next is said, by the status line and the widget alike, [left] minutes before it ends or starts:
     * on now, "ends in 20 min", or "until 14:00" further off; next, "in 20 min", "now" at the very start, nothing further off.
     */
    fun note(n: NowNext, left: Int, c: Context): String? = when {
        n.running && left <= 0 -> "ends now"
        n.running -> if (left <= DayModel.SOON_MINUTES) "ends in ${minutes(left)}" else "until ${time(n.end, c)}"
        left <= 0 -> "now"
        left <= DayModel.SOON_MINUTES -> "in ${minutes(left)}"
        else -> null
    }
    /** The status line under today: "Gym, ends in 20 min", "Gym until 14:00", "Gym in 20 min", "Free until 11:00". */
    fun status(n: NowNext, c: Context): String {
        val note = note(n, n.left, c)
        return when {
            n.running && n.left <= DayModel.SOON_MINUTES -> "${n.block.title}, $note"
            note != null -> "${n.block.title} $note"
            else -> "Free until ${time(n.block.occurrence.start!!.time, c)}"
        }
    }
    /** A ring's heading before its thing starts: "Dentist in 15 min". */
    fun startsSoon(title: String, m: Int) = "$title in ${minutes(m)}"
    /** "23:00 – 07:00". */
    fun stretch(from: LocalTime, to: LocalTime, c: Context) = "${time(from, c)} – ${time(to, c)}"
    /** A lead time: "15 min before", "At the time". */
    fun before(m: Int) = if (m == 0) "At the time" else "${minutes(m)} before"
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

    /** When an occurrence is, as a block shows it: "17:45–18:30" for something that takes time, "17:45" for a reminder. */
    fun span(o: Occurrence, c: Context): String {
        val sp = o.span ?: return ANY_TIME
        return if (o.item.kind.blocksTime) "${time(sp.start.time, c)}–${time(sp.end.time, c)}" else time(sp.start.time, c)
    }

    /** One occurrence as a line: "15:00  Dentist", or "Thu 15:00  Dentist". Every list, widget and notification uses this. */
    fun entry(o: Occurrence, c: Context, withDay: Boolean = false): String = listOfNotNull(timeOf(o, c, withDay), o.item.title).joinToString("  ")

    fun list(entries: List<Occurrence>, c: Context): String =
        if (entries.isEmpty()) NOTHING_PLANNED
        else entries.take(5).joinToString(", ") { entry(it, c) } + if (entries.size > 5) ", and ${entries.size - 5} more" else ""
    fun next(o: Occurrence?, c: Context) = o?.let { "$NEXT: ${entry(it, c, withDay = true)}" } ?: NOTHING_PLANNED

    /** "Today 15:00", "Thu 15:00", "Thu 17 Dec 15:00". */
    fun at(m: Moment, c: Context) = "${day(m.date, c)} ${time(m.time, c)}"

    /** The date itself, "Thu 10 Dec": the day title on today, where "Today" would say nothing. */
    fun date(d: LocalDate): String =
        "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}"

    /** The day title: the date on today, the near word or the date on any other day. */
    fun dayTitle(d: LocalDate, c: Context): String = if (d == c.today) date(d) else day(d, c)

    /** A day by its weekday alone ("Tue"): where "tomorrow" would be read two ways. */
    fun weekday(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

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

    internal fun isNear(d: LocalDate, c: Context) = ChronoUnit.DAYS.between(c.today, d) in -1..1
    private fun whenOf(item: Item, c: Context): String? = item.start?.let { at(it, c) }
        ?: item.deadline?.let { d -> "due ${day(d.date, c)}" + if (d.time == END_OF_DAY) "" else " ${time(d.time, c)}" }
    private fun line(verb: String, title: String, whenText: String?, notes: List<String>) =
        (listOfNotNull(verb, title, whenText) + notes).joinToString(", ")

    private val END_OF_DAY = LocalTime.of(23, 59)
    private val H24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
}
