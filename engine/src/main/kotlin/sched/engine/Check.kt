package sched.engine

/** What a check says about a proposed change. */
sealed interface Verdict {
    data object Pass : Verdict
    /** It goes ahead, and the notice says this too ("overlaps Lunch"). */
    data class Note(val text: String) : Verdict
    /** It waits for a yes. `code` is how an accepted question is remembered when the command runs again. */
    data class Confirm(val code: String, val question: String) : Verdict
    /** It cannot go ahead. */
    data class Block(val failure: Failure, val detail: String = "") : Verdict
}

/** Something put at a time by a proposed change: a new or edited item, or one moved occurrence. */
class Placed(val item: Item, val start: Moment?, val isNew: Boolean, val timeChanged: Boolean)

class Proposal(val snapshot: Snapshot, val context: Context, val changes: List<Change>) {
    val placed: List<Placed> = changes.mapNotNull { ch ->
        when (val after = ch.after) {
            is Item -> Placed(after, after.start, ch.before == null, ch.before == null || (ch.before as Item).start != after.start)
            is OneOff -> snapshot.items[after.item]?.takeIf { after.movedTo != (ch.before as OneOff?)?.movedTo && after.movedTo != null }
                ?.let { Placed(it, after.movedTo, false, true) }
            is SettingRow, null -> null
        }
    }
}

/** One rule a change must pass. They run in order: the first Block or unanswered Confirm stops the chain, Notes add up. */
fun interface Check { fun check(p: Proposal): Verdict }

object Valid : Check {
    override fun check(p: Proposal): Verdict {
        for (x in p.placed) {
            val start = x.start
            val deadline = x.item.deadline
            if (start != null && deadline != null && deadline < start) return Verdict.Block(Failure.INVALID, Words.DEADLINE_FIRST)
            if (x.item.title.length > 120) return Verdict.Block(Failure.INVALID, Words.TITLE_TOO_LONG)
        }
        return Verdict.Pass
    }
}

object Past : Check {
    override fun check(p: Proposal): Verdict {
        val x = p.placed.firstOrNull { it.timeChanged && it.item.repeat == null && it.start != null && it.start < p.context.moment }
            ?: return Verdict.Pass
        return Verdict.Confirm("past", Words.askPast(x.start!!, p.context))
    }
}

/** The same thing captured twice: ADHD capture repeats itself, so ask before adding a second. */
object Duplicate : Check {
    override fun check(p: Proposal): Verdict {
        for (x in p.placed.filter { it.isNew }) {
            val twin = p.snapshot.items.values.firstOrNull {
                it.id != x.item.id && it.done == null && it.title.equals(x.item.title, ignoreCase = true) && it.start == x.start
            }
            if (twin != null) return Verdict.Confirm("duplicate", Words.askDuplicate(twin.title, twin.start, p.context))
        }
        return Verdict.Pass
    }
}

/** A clash does not stop anything: it is added and the notice says what it overlaps. */
object Clash : Check {
    override fun check(p: Proposal): Verdict {
        for (x in p.placed.filter { it.timeChanged && it.item.kind.blocksTime }) {
            val start = x.start ?: continue
            val span = Span(start, start + x.item.length)
            val other = p.snapshot.occurrences(Span(start - Moment.DAY, span.end)).firstOrNull {
                it.id != x.item.id && it.open && it.item.kind.blocksTime && it.span!!.overlaps(span)
            }
            if (other != null) return Verdict.Note(Words.overlaps(other.item.title))
        }
        return Verdict.Pass
    }
}

/** An alert inside quiet hours waits until they end; say so when it is set. */
object Quiet : Check {
    override fun check(p: Proposal): Verdict {
        val settings = p.snapshot.settings
        for (x in p.placed.filter { it.timeChanged && it.item.kind.alerts }) {
            val alert = (x.start ?: continue) - (x.item.remindBefore ?: 0)
            if (settings.isQuiet(alert.time)) return Verdict.Note(Words.ringsAt(settings.quietTo, p.context))
        }
        return Verdict.Pass
    }
}

/** Something that should ring was set while the phone cannot ring: say so, so a silent reminder is never a surprise. */
object CanRing : Check {
    override fun check(p: Proposal): Verdict {
        if (p.placed.none { it.timeChanged && it.item.kind.alerts && it.start != null }) return Verdict.Pass
        val off = p.context.unmet.firstOrNull { it == Requirement.NOTIFICATIONS || it == Requirement.EXACT_ALARMS } ?: return Verdict.Pass
        return Verdict.Note(Words.cannotRing(off))
    }
}

/** The order is the order they run in. A new rule is one more object here. */
val CHECKS: List<Check> = listOf(Valid, Past, Duplicate, Clash, Quiet, CanRing)
