package sched.engine

import sched.parser.DayPart

/** A stored row. The row is the model: there is no mapping layer between what is saved and what the engine uses. */
sealed interface Row { val key: String }

/** One flat item. Everything but id, kind and title is optional; a new optional field is how it grows. */
data class Item(
    val id: Long,
    val kind: Kind,
    val title: String,
    val start: Moment? = null,
    val minutes: Int? = null,
    val deadline: Moment? = null,
    /** Set when the item was placed inside a part of the day rather than at a time the person said. */
    val part: DayPart? = null,
    val repeat: Repeat? = null,
    val remindBefore: Int? = null,
    /** When a single item was done. A repeating item keeps this per occurrence, in a [OneOff]. */
    val done: Moment? = null,
    /** How many times it was moved on (not corrected, not snoozed): after a few, the to-do list asks instead of moving it again. */
    val moves: Int = 0,
) : Row {
    init {
        require(title.isNotBlank()) { "it needs a title" }
        require(start != null || !kind.needsTime) { "a ${kind.name} needs a time" }
        require(start != null || repeat == null) { "a repeating item needs a time" }
        require(minutes == null || minutes in 1..Moment.DAY) { "the length must be between a minute and a day" }
        require(remindBefore == null || remindBefore in 0..7 * Moment.DAY) { "the reminder must be within a week before" }
    }

    override val key get() = keyOf(id)
    val length: Int get() = minutes ?: kind.defaultMinutes

    companion object { fun keyOf(id: Long) = "i$id" }
}

/** What happened to one occurrence of a repeating item: done, skipped or moved. `at` is where the series put it. */
data class OneOff(
    val item: Long,
    val at: Moment,
    val done: Moment? = null,
    val skipped: Boolean = false,
    val movedTo: Moment? = null,
) : Row {
    init { require(done != null || skipped || movedTo != null) { "a one-off must change something" } }
    override val key get() = keyOf(item, at)

    companion object { fun keyOf(item: Long, at: Moment) = "o$item@${at.minutes}" }
}

/** One time an item happens: the item itself, or one date of a series with its one-off applied. Missed is derived, not stored. */
data class Occurrence(val item: Item, val at: Moment?, val start: Moment?, val done: Boolean, val skipped: Boolean) {
    val id: Long get() = item.id
    val open: Boolean get() = !done && !skipped
    val span: Span? get() = start?.let { Span(it, it + item.length) }
    /** This one occurrence, as a command names it. */
    val target: Target.Id get() = Target.Id(id, at)
}

/** One edit of one row, carrying what was there before, so its inverse is free. Create: before is null. Delete: after is null. */
data class Change(val before: Row?, val after: Row?) {
    init {
        require(before != null || after != null) { "a change must touch a row" }
        require(before == null || after == null || before.key == after.key) { "a change edits one row" }
    }
    val key: String get() = (before ?: after)!!.key
    fun inverse() = Change(after, before)
}

/** One entry of the Undo ring: everything one command changed. */
data class UndoEntry(val token: Long, val label: String, val changes: List<Change>)

/** What one command writes, as one transaction. `seq` is the highest id or token used so far. */
data class Commit(val changes: List<Change>, val push: UndoEntry? = null, val pop: Long? = null, val seq: Long = 0)

const val UNDO_DEPTH = 20

/** Everything that is true now. Immutable: applying a commit makes a new snapshot. */
data class Snapshot(
    val items: Map<Long, Item> = emptyMap(),
    val oneOffs: Map<String, OneOff> = emptyMap(),
    val undo: List<UndoEntry> = emptyList(),
    val settingRows: Map<String, SettingRow> = emptyMap(),
    /** Last id or Undo token handed out. Never reused, so an old Undo button cannot reach a newer change. */
    val seq: Long = 0,
) {
    val settings: Settings by lazy { Settings(settingRows.mapValues { it.value.value }) }

    fun row(key: String): Row? = when (key[0]) {
        'i' -> items[key.drop(1).toLong()]
        's' -> settingRows[key.drop(1)]
        else -> oneOffs[key]
    }
    fun oneOff(item: Long, at: Moment): OneOff? = oneOffs[OneOff.keyOf(item, at)]

    /** Applies a commit, refusing any change whose `before` is not what is stored now. */
    fun apply(c: Commit): Snapshot {
        val items = items.toMutableMap()
        val ones = oneOffs.toMutableMap()
        val sets = settingRows.toMutableMap()
        for (ch in c.changes) {
            val now = when (ch.key[0]) { 'i' -> items[ch.key.drop(1).toLong()]; 's' -> sets[ch.key.drop(1)]; else -> ones[ch.key] }
            check(now == ch.before) { "stale change to ${ch.key}" }
            when (val after = ch.after) {
                is Item -> items[after.id] = after
                is OneOff -> ones[after.key] = after
                is SettingRow -> sets[after.name] = after
                null -> when (val b = ch.before) {
                    is Item -> items.remove(b.id)
                    is OneOff -> ones.remove(b.key)
                    is SettingRow -> sets.remove(b.name)
                    null -> {}
                }
            }
        }
        var undo = undo
        c.pop?.let { t -> undo = undo.filter { it.token != t } }
        c.push?.let { undo = (undo + it).takeLast(UNDO_DEPTH) }
        return copy(items = items, oneOffs = ones, settingRows = sets, undo = undo, seq = maxOf(seq, c.seq))
    }

    /** Everything that starts inside the window, series expanded and one-offs applied, in time order. */
    fun occurrences(window: Span): List<Occurrence> {
        val out = ArrayList<Occurrence>()
        val firstDay = window.start.date
        val lastDay = window.end.date
        for (item in items.values) {
            val start = item.start ?: continue
            val repeat = item.repeat
            if (repeat == null) {
                if (start in window) out += Occurrence(item, start, start, item.done != null, false)
                continue
            }
            for (d in repeat.dates(start.date, firstDay, lastDay)) {
                val at = Moment.of(d, start.time)
                val o = oneOff(item.id, at)
                val s = o?.movedTo ?: at
                if (s in window) out += Occurrence(item, at, s, o?.done != null, o?.skipped == true)
            }
        }
        // An occurrence moved in from a day outside the window.
        for (o in oneOffs.values) {
            val to = o.movedTo ?: continue
            val item = items[o.item] ?: continue
            if (to in window && o.at.date !in firstDay..lastDay) out += Occurrence(item, o.at, to, o.done != null, o.skipped)
        }
        return out.sortedWith(compareBy<Occurrence> { it.start }.thenBy { it.item.title })
    }

    /** Tasks with no time that are not done yet. */
    fun openTasks(): List<Item> = items.values.filter { it.start == null && it.done == null }.sortedBy { it.id }
}
