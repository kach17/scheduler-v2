package sched.engine

import sched.parser.When
import java.time.LocalDate
import java.time.LocalTime

/*
 * Screen models: what each screen shows, picked from the engine for the person's load (DESIGN.md, Load check). A screen
 * draws one of these and decides nothing. Being plain data, each load rule that can be counted is a check (EngineChecks).
 */

// ------------------------------------------------------------------------------------------------ Day

/** How a block looks: the next thing stands out, one happening now shows its progress, past and done ones step back. */
enum class BlockState { NORMAL, NEXT, RUNNING, DONE, PAST }

/** One item on the timeline. `start` and `minutes` place it; `lane` of `lanes` sets it beside what overlaps it. */
data class BlockModel(
    val occurrence: Occurrence,
    val title: String,
    val time: String,
    val glyph: String,
    val state: BlockState,
    val start: Int,
    val minutes: Int,
    val lane: Int,
    val lanes: Int,
    /** How much of one happening now has passed, 0 to 1. */
    val progress: Float?,
    /** It can be finished by holding it (a task or a reminder still open). */
    val finishable: Boolean = false,
)

/** Minutes of a day, from (inclusive) to (exclusive), such as the hours asleep. */
data class Band(val from: Int, val to: Int)

/**
 * What is on now, or else the next thing, today, and how many minutes are [left] until it ends (on now) or starts. The status
 * line and the widget's first line both say it from here, with the same words ([Words.note]).
 */
data class NowNext(val block: BlockModel, val running: Boolean, val left: Int) {
    /** When it changes next: its end while it is on, otherwise its start. */
    val turns: Moment get() = block.occurrence.span!!.let { if (running) it.end else it.start }
    /** Its end, for "until 14:00". */
    val end: LocalTime get() = block.occurrence.span!!.end.time
}

/** The end of a day, after midnight: the next day and its first thing, one tap to turn to it. */
data class Ending(val label: String, val detail: String)

/** It can be finished (by holding it, wherever it shows): a task or a reminder still open. Never an appointment. */
val Occurrence.finishable: Boolean get() = open && item.kind.finishable

/**
 * One day, all of its hours to midnight. Today shows only what is still ahead: done things disappear, past ones leave (anything
 * not done moves to the to-do list's Earlier), and the hours start at the hour now is in. Sleep hours are drawn as quiet
 * [sleep] bands, never hidden: what is planned there sits where it is, and empty time there can be tapped like any other.
 * A day opens at [opensAt]: waking, or what is planned before it; today at now. An empty day draws nothing extra: the status
 * line says it.
 */
data class DayModel(
    val date: LocalDate,
    val today: Boolean,
    val title: String,
    val status: String,
    /** The first hour drawn; the day runs to midnight. */
    val fromHour: Int,
    val opensAt: Int,
    val sleep: List<Band>,
    val blocks: List<BlockModel>,
    /** Minutes since midnight of now, on today only. An empty day has no extra line: the status line says it. */
    val now: Int?,
    /** Every day ends: the next day at its foot, so the day has an end and the next is one tap away. */
    val ending: Ending,
    /** On today: what is on now or next, if anything. */
    val nowNext: NowNext? = null,
) {
    companion object {
        /** What is on or next is counted down in minutes when it is this close; further off, it is said by the clock. */
        const val SOON_MINUTES = 60

        /** How a day other than today starts: its first open thing, or that nothing is planned. */
        private fun first(s: Snapshot, c: Context, date: LocalDate) =
            Views.day(s, date).firstOrNull { !it.skipped && it.span != null && it.open }?.let { Words.first(it.item.title, it.start!!.time, c) } ?: Words.NOTHING_PLANNED

        /** The hours asleep on a date, from the sleep setting: two bands when bedtime is before midnight, one when after. */
        fun sleepOf(sleep: Stretch): List<Band> {
            val bed = sleep.from.minuteOfDay
            val wake = sleep.to.minuteOfDay
            return when {
                bed == wake -> emptyList()
                bed > wake -> listOf(Band(0, wake), Band(bed, Moment.DAY))
                else -> listOf(Band(bed, wake))
            }.filter { it.to > it.from }
        }

        fun of(s: Snapshot, c: Context, date: LocalDate): DayModel {
            val today = date == c.today
            val now = c.moment
            val all = Views.day(s, date).filter { !it.skipped && it.span != null }
            val shown = if (today) all.filter { !it.done && it.span!!.end > now } else all
            val running = if (today) shown.filter { now in it.span!! } else emptyList()
            val next = if (today) shown.firstOrNull { it.start!! > now } else null

            val blocks = Views.lanes(shown).map { lane ->
                val o = lane.occurrence
                val span = o.span!!
                val state = when {
                    o.done -> BlockState.DONE
                    o in running -> BlockState.RUNNING
                    o == next -> BlockState.NEXT
                    !today && date < c.today -> BlockState.PAST
                    else -> BlockState.NORMAL
                }
                BlockModel(
                    o, o.item.title, Words.span(o, c), o.item.kind.glyph, state,
                    span.start.minutes - Moment.startOf(date).minutes, minOf(span.minutes, Moment.DAY), lane.index, lane.of,
                    if (state == BlockState.RUNNING) (now - span.start).toFloat() / span.minutes else null,
                    o.finishable,
                )
            }

            val nowNext = blocks.firstOrNull { it.state == BlockState.RUNNING }?.let { NowNext(it, true, it.occurrence.span!!.end - now) }
                ?: blocks.firstOrNull { it.state == BlockState.NEXT }?.let { NowNext(it, false, it.occurrence.start!! - now) }
            val status = when {
                !today -> first(s, c, date)
                nowNext == null -> Words.FREE
                else -> Words.status(nowNext, c)
            }

            // Every hour is drawn; today from the hour now is in. Another day opens at waking, or earlier if something is planned.
            val st = s.settings
            val nowMinute = if (today) now.time.minuteOfDay else null
            val from = nowMinute?.let { it / 60 } ?: 0
            val wake = st.dayStart.minuteOfDay
            val opensAt = if (today) from * 60 else minOf(wake, blocks.minOfOrNull { it.start } ?: wake)
            val sleep = sleepOf(st.sleep).map { Band(maxOf(it.from, from * 60), it.to) }.filter { it.to > it.from }
            // In the small hours "tomorrow" would mean the coming morning to the person, so the next day is named by its weekday.
            val after = date.plusDays(1)
            val ending = Ending(if (today && smallHours(c.now, st.sleep)) Words.weekday(after) else Words.day(after, c), first(s, c, after))
            return DayModel(date, today, Words.dayTitle(date, c), status, from, opensAt, sleep, blocks, nowMinute, ending, nowNext)
        }
    }
}

// ------------------------------------------------------------------------------------------------ To do

/** One step that settles an Earlier row: its label and the command it runs. */
data class Step(val label: String, val command: Command)

/** One row of the to-do list: the occurrence (a tap opens its form), its title, a quiet line, and its one step, if any. */
data class ToDoRow(val occurrence: Occurrence, val title: String, val detail: String?, val step: Step?)

/**
 * Everything with no time now, behind the top bar's one button (SCREENS.md, Top bar). Earlier: timed things that passed
 * unfinished, each with one step, and [all] (one step for the whole pile) once there are a few. Anytime: tasks with no time.
 * The button shows `count`, and is warm only while Earlier is not empty: that is the one thing that waits for a decision.
 */
data class ToDoModel(val earlier: List<ToDoRow>, val anytime: List<ToDoRow>, val all: Step? = null) {
    val count: Int get() = earlier.size + anytime.size
    val warm: Boolean get() = earlier.isNotEmpty()

    companion object {
        /** After this many moves, Earlier asks instead of moving it again. */
        const val ASK_AFTER = 3
        /** From this many in Earlier, the whole pile gets one step. */
        const val PILE = 3

        fun of(s: Snapshot, c: Context, attention: Attention = Attention.of(Scene(s, c.moment, c))): ToDoModel {
            fun slot(minutes: Int) = Views.freeSlots(s, c, c.today, minutes).firstOrNull()?.start
            val earlier = attention.waitingEntries.map { e ->
                val o = e.occurrence
                val was = o.start?.let { Words.was(it, c) } ?: e.reason
                val target = o.target
                // A timed thing moves to the first free time later today, or to its own time tomorrow when today is full. A
                // deadline with no time is settled in its form: moving it would give it a time it never had.
                val free = slot(o.item.length)
                val step = when {
                    o.start == null -> null
                    o.item.repeat == null && o.item.moves >= ASK_AFTER -> Step(Words.ASK_SETTLE, Settle(target, o.item.moves))
                    free != null -> Step(Words.LATER_TODAY, Move(target, Motion.To(When(free.date, free.time))))
                    else -> Step(Words.TOMORROW, Move(target, Motion.To(When(c.today.plusDays(1)))))
                }
                ToDoRow(o, o.item.title, was, step)
            }
            val shown = earlier.map { it.occurrence.id }.toSet()
            val anytime = s.openTasks().filter { it.id !in shown }.map { item ->
                ToDoRow(Occurrence(item, null, null, false, false), item.title, null, null)
            }
            val pile = earlier.filter { it.occurrence.start != null }
            val all = if (pile.size >= PILE) Step(Words.MOVE_ALL, MoveAll(pile.map { it.occurrence.target })) else null
            return ToDoModel(earlier, anytime, all)
        }
    }
}

// ------------------------------------------------------------------------------------------------ Form

/** What the one form holds. Plain data: the form draws it, the app saves it as one command. */
data class FormDraft(
    val id: Long?,
    /** For a repeating item: which occurrence was opened. */
    val at: Moment?,
    val kind: Kind,
    val title: String,
    val date: LocalDate,
    val time: LocalTime?,
    val minutes: Int?,
    val repeat: Repeat?,
    val deadline: Moment?,
    val remindBefore: Int?,
    val done: Boolean = false,
) {
    /** What stops it being saved, marked in place on the form. */
    fun problem(): String? = when {
        title.isBlank() -> Words.NEEDS_TITLE
        time == null && (kind.needsTime || repeat != null) -> Words.NEEDS_TIME
        else -> null
    }

    fun fields() = Fields(kind, title.trim(), time?.let { Moment.of(date, it) }, minutes, deadline, repeat, remindBefore)

    /** The item it edits, as a command names it; none while it is new. */
    val target: Target.Id? get() = id?.let { Target.Id(it, at) }

    /** The length it will have: the one given, or its kind's. Said on the form, never asked. */
    val length: Int get() = minutes ?: kind.defaultMinutes

    /** Kept across Android closing the app (BLUEPRINT: surviving): plain text, read back by [restore]. */
    fun saved(): Map<String, String> = listOfNotNull(
        id?.let { "id" to "$it" }, at?.let { "at" to "${it.minutes}" }, "kind" to kind.code, "title" to title, "date" to "$date",
        time?.let { "time" to "$it" }, minutes?.let { "minutes" to "$it" }, repeat?.let { "repeat" to it.text },
        deadline?.let { "deadline" to "${it.minutes}" }, remindBefore?.let { "remindBefore" to "$it" }, "done" to "$done",
    ).toMap()

    companion object {
        /** A form kept by [saved]; null if it cannot be read, so a broken one is dropped, never half restored. */
        fun restore(m: Map<String, String>): FormDraft? = try {
            FormDraft(
                m["id"]?.toLong(), m["at"]?.let { Moment(it.toInt()) }, Kind.of(m.getValue("kind")), m.getValue("title"),
                LocalDate.parse(m.getValue("date")), m["time"]?.let(LocalTime::parse), m["minutes"]?.toInt(), m["repeat"]?.let(Repeat::parse),
                m["deadline"]?.let { Moment(it.toInt()) }, m["remindBefore"]?.toInt(), m["done"] == "true",
            )
        } catch (e: RuntimeException) { null }

        /** A tap on empty time: that time, a task of its usual length, the title to type. */
        fun new(date: LocalDate, time: LocalTime?) = FormDraft(null, null, Kind.TASK, "", date, time, Kind.TASK.defaultMinutes, null, null, null)

        /** An existing item; one with no time takes `day` as its date until it is given one. */
        fun of(o: Occurrence, day: LocalDate) = FormDraft(
            o.id, if (o.item.repeat != null) o.at else null, o.item.kind, o.item.title, o.start?.date ?: day,
            o.start?.time, o.item.minutes, o.item.repeat, o.item.deadline, o.item.remindBefore, o.done,
        )
    }
}

// ------------------------------------------------------------------------------------------------ Rows, shared by every screen

/**
 * The state a thing is in, one vocabulary for every element (DESIGN.md, States). The kit decides how each looks, once, so a
 * selected block, a selected day and a selected choice look the same.
 */
enum class Look { REST, SELECTED, CHANGED, JUST_HAPPENED, NEEDS_YOU, STEPPED_BACK, UNAVAILABLE }

/** What tapping a row opens. The app has one host that draws each kind. */
sealed interface Picker {
    /** Times in steps (start then end, bedtime then wake-up); the second starts at the first plus `gap` minutes. */
    data class Times(val titles: List<String>, val first: LocalTime, val gap: Int) : Picker
    data class Choice(val title: String, val options: List<String>, val selected: Int) : Picker
    data class Date(val initial: LocalDate) : Picker
    data class Switch(val on: Boolean) : Picker
    /** Opens more rows in place: the form's More. */
    data class Expand(val open: Boolean) : Picker
    /** Does something at once: a fix, saving a copy. */
    data object Action : Picker
}

/** What the person picked, from whichever picker it was. */
sealed interface Picked {
    data class Times(val times: List<LocalTime>) : Picked
    data class Choice(val index: Int) : Picked
    data class Date(val date: LocalDate) : Picked
    data class Switch(val on: Boolean) : Picked
    data object Press : Picked
}

/** What a pick does. The app carries out each kind in one place. */
sealed interface Effect {
    data class Draft(val draft: FormDraft) : Effect
    data class Run(val command: Command) : Effect
    data class Fix(val requirement: Requirement) : Effect
    data object ToggleMore : Effect
    data object Export : Effect
    data object Import : Effect
}

/**
 * One row, the same for the form and for settings: its label, what it holds now, a quiet line, its state, what it opens, and
 * what a pick does. A new row anywhere is one more of these; the app draws and wires them all the same way.
 */
class RowModel(
    val key: String,
    val label: String,
    val value: String?,
    val detail: String?,
    val look: Look,
    val picker: Picker,
    val pick: (Picked) -> Effect,
)

data class RowGroup(val label: String?, val rows: List<RowModel>)



// ------------------------------------------------------------------------------------------------ Form

/** What a form button does; its label is in the model. */
enum class FormAction(val label: String) { ADD(Words.ADD), SAVE(Words.SAVE), DONE(Words.DONE), CLOSE(Words.CLOSE), CANCEL(Words.CANCEL) }

/**
 * The form as drawn: the title, a few rows, and one row of buttons with exactly one primary. Closed, it is Title, Date, Time
 * and More; More opens in place with the rarely used ones.
 */
data class FormModel(
    /** Told to a screen reader when the form opens; not drawn, since the Date row already says the day. */
    val spoken: String,
    val title: String,
    val titleProblem: String?,
    val rows: List<RowModel>,
    val moreOpen: Boolean,
    val primary: FormAction,
    /** The quieter button beside it, if any: Cancel while something changed, Done on what can still be finished. */
    val secondary: FormAction?,
    val canDelete: Boolean,
) {
    /** Every button the sheet shows: Delete only while More is open. */
    val actions: List<String> get() = listOfNotNull(secondary?.label, primary.label) + if (moreOpen && canDelete) listOf(Words.DELETE) else emptyList()

    /** Every word the form draws, for the check that nothing on it is said twice. */
    val visible: List<String> get() = rows.flatMap { listOfNotNull(it.label, it.value, it.detail) } + actions + listOfNotNull(titleProblem)

    companion object {
        fun of(draft: FormDraft, opened: FormDraft, moreOpen: Boolean, tried: Boolean, c: Context): FormModel {
            val problem = if (tried) draft.problem() else null
            fun look(changed: Boolean, needs: Boolean = false) = if (needs) Look.NEEDS_YOU else if (changed) Look.CHANGED else Look.REST
            fun edit(change: (FormDraft) -> FormDraft) = Effect.Draft(change(draft))

            val time = draft.time?.let { t ->
                if (draft.kind.blocksTime) Words.stretch(t, t.plusMinutes(draft.length.toLong()), c) else Words.time(t, c)
            } ?: Words.ANY_TIME
            val presets = Repeat.Preset.entries.filter { it != Repeat.Preset.AS_IT_IS || Repeat.Preset.of(draft.repeat) == it }
            val leads = Setting.LEAD.choices
            val rows = buildList {
                if (draft.repeat == null) add(RowModel(
                    "date", Words.DATE, Words.day(draft.date, c), null, look(draft.date != opened.date), Picker.Date(draft.date),
                ) { p -> edit { it.copy(date = (p as Picked.Date).date) } })
                add(RowModel(
                    "time", Words.TIME, time, problem.takeIf { it == Words.NEEDS_TIME },
                    look(draft.time != opened.time || draft.minutes != opened.minutes, problem == Words.NEEDS_TIME),
                    Picker.Times(if (draft.kind.blocksTime) listOf(Words.STARTS, Words.ENDS) else listOf(Words.AT), draft.time ?: nextQuarter(c.now.toLocalTime()), draft.length),
                ) { p ->
                    val t = (p as Picked.Times).times
                    edit { it.copy(time = t[0], minutes = t.getOrNull(1)?.let { end -> gapOf(t[0], end).takeIf { g -> g > 0 } } ?: it.minutes) }
                })
                add(RowModel("more", Words.MORE, null, null, Look.REST, Picker.Expand(moreOpen)) { Effect.ToggleMore })
                if (moreOpen) {
                    add(RowModel(
                        "repeats", Words.REPEATS, Repeat.Preset.of(draft.repeat).label, null, look(draft.repeat != opened.repeat),
                        Picker.Choice(Words.REPEATS, presets.map { it.label }, presets.indexOf(Repeat.Preset.of(draft.repeat))),
                    ) { p -> edit { it.copy(repeat = presets[(p as Picked.Choice).index].repeat(it.date, it.repeat)) } })
                    add(RowModel(
                        "heads-up", Words.HEADS_UP, Words.before(draft.remindBefore ?: 0), null, look(draft.remindBefore != opened.remindBefore),
                        Picker.Choice(Words.HEADS_UP, leads.map(Words::before), leads.indexOf(draft.remindBefore ?: 0)),
                    ) { p -> edit { it.copy(remindBefore = leads[(p as Picked.Choice).index]) } })
                    add(RowModel(
                        "kind", Words.KIND, Words.kind(draft.kind), null, look(draft.kind != opened.kind),
                        Picker.Choice(Words.KIND, Kind.ALL.map(Words::kind), Kind.ALL.indexOf(draft.kind)),
                    ) { p -> edit { it.copy(kind = Kind.ALL[(p as Picked.Choice).index]) } })
                }
            }
            // Opened only to look, the way out is the primary: finishing is never what a stray tap does. Done sits beside it on
            // what can still be finished; an appointment is never finished.
            val (primary, secondary) = when {
                draft.id == null -> FormAction.ADD to FormAction.CANCEL
                draft != opened -> FormAction.SAVE to FormAction.CANCEL
                draft.done || !draft.kind.finishable -> FormAction.CLOSE to null
                else -> FormAction.CLOSE to FormAction.DONE
            }
            return FormModel(Words.day(draft.date, c), draft.title, problem.takeIf { it == Words.NEEDS_TITLE }, rows, moreOpen, primary, secondary, draft.id != null)
        }
    }
}

// ------------------------------------------------------------------------------------------------ Settings

/** Settings as shown: what needs setting up only while it does, then a few rows, each showing its value. */
data class SettingsModel(val groups: List<RowGroup>, val footer: String) {
    /** Every word settings draws, for the check that nothing on it is said twice. */
    val visible: List<String> get() = groups.flatMap { g -> listOfNotNull(g.label) + g.rows.flatMap { listOfNotNull(it.label, it.value, it.detail) } } + footer

    companion object {
        fun of(settings: Settings, requirements: List<RequirementStatus>, c: Context, unreadable: Int = 0): SettingsModel {
            fun <T : Any> configure(s: Setting<T>, v: T) = Effect.Run(Configure(s, v))
            fun switch(s: Setting.Switch, why: String?) = RowModel(s.key, s.label, null, why, Look.REST, Picker.Switch(settings[s])) { p ->
                configure(s, (p as Picked.Switch).on)
            }
            val sleep = settings.sleep
            val lead = Setting.LEAD
            val unmet = requirements.filter { !it.met }.map { st ->
                RowModel("fix:${st.requirement.name}", st.requirement.label, Words.SET_UP, st.requirement.why, Look.NEEDS_YOU, Picker.Action) { Effect.Fix(st.requirement) }
            }
            val groups = buildList {
                if (unmet.isNotEmpty()) add(RowGroup(Words.GROUP_SETUP, unmet))
                add(RowGroup(Words.GROUP_DAY, listOf(
                    RowModel(Setting.SLEEP.key, Setting.SLEEP.label, Setting.SLEEP.show(sleep, c), Words.WHY_SLEEP, Look.REST,
                        Picker.Times(listOf(Words.BEDTIME, Words.WAKE_UP), sleep.from, gapOf(sleep.from, sleep.to))) { p ->
                        val t = (p as Picked.Times).times
                        configure(Setting.SLEEP, Stretch(t[0], t[1]))
                    },
                    RowModel(lead.key, lead.label, lead.show(settings[lead], c), Words.WHY_LEAD, Look.REST,
                        Picker.Choice(lead.label, lead.choices.map(Words::before), lead.choices.indexOf(settings[lead]))) { p ->
                        configure(lead, lead.choices[(p as Picked.Choice).index])
                    },
                    switch(Setting.RING_AGAIN, Words.WHY_RING_AGAIN),
                )))
                val theme = Setting.THEME
                add(RowGroup(Words.GROUP_APP, listOf(
                    switch(Setting.SPOKEN, Words.WHY_SPOKEN),
                    RowModel(theme.key, theme.label, settings[theme], null, Look.REST,
                        Picker.Choice(theme.label, theme.choices, theme.choices.indexOf(settings[theme]))) { p ->
                        configure(theme, theme.choices[(p as Picked.Choice).index])
                    },
                )))
                add(RowGroup(Words.GROUP_DATA, listOf(
                    RowModel("export", Words.EXPORT, null, Words.EXPORT_WHY, Look.REST, Picker.Action) { Effect.Export },
                    RowModel("import", Words.IMPORT, null, Words.IMPORT_WHY, Look.REST, Picker.Action) { Effect.Import },
                )))
            }
            // Nothing is lost silently: entries that could not be read are said, once, where the data is.
            return SettingsModel(groups, listOfNotNull(Words.ON_THIS_PHONE, Words.unreadable(unreadable).takeIf { unreadable > 0 }).joinToString(". "))
        }
    }
}
