package sched.engine

/** What a need looks at (its scene): the snapshot, now, and the occurrences around now, expanded once for all needs. */
class Scene(val snapshot: Snapshot, val now: Moment, val context: Context) {
    val settings: Settings get() = snapshot.settings
    /** From a week back to the end of tomorrow. */
    val around: List<Occurrence> = snapshot.occurrences(Span(now - 7 * Moment.DAY, Moment.startOf(now.date.plusDays(2))))
}

/**
 * One reason an item needs the person, with how much it matters. `reason` says why for one occurrence, or null.
 * Attention is the union of all needs, one entry per occurrence, heaviest first. A new reason is one more object here.
 */
interface Need {
    val weight: Int
    /** It is still on the person's list: past and not done. These are counted together as one thing to look at. */
    val waiting: Boolean get() = false
    fun candidates(look: Scene): List<Occurrence> = look.around
    fun reason(o: Occurrence, look: Scene): String?
}

/** Its time is over and nobody said done. Not stored: worked out from the kind's rule each time. */
object Missed : Need {
    override val weight = 100
    override val waiting = true
    override fun reason(o: Occurrence, look: Scene): String? {
        val at = o.item.kind.missedAt(o, look.settings) ?: return null
        return if (o.open && at <= look.now) Words.MISSED else null
    }
}

/** A deadline has passed and it is not done. Includes tasks with no time. */
object Overdue : Need {
    override val weight = 90
    override val waiting = true
    override fun candidates(look: Scene) = look.snapshot.items.values
        .filter { it.deadline != null && it.done == null && it.repeat == null }
        .map { Occurrence(it, it.start, it.start, false, false) }
    override fun reason(o: Occurrence, look: Scene): String? {
        val d = o.item.deadline ?: return null
        return if (d < look.now) Words.overdue(d, look.context) else null
    }
}

/** Happening now, or starting within a quarter of an hour. */
object Now : Need {
    override val weight = 80
    override fun reason(o: Occurrence, look: Scene): String? {
        val span = o.span ?: return null
        if (!o.open) return null
        return when {
            look.now in span -> Words.NOW
            span.start > look.now && span.start - look.now <= 15 -> Words.startsIn(span.start - look.now)
            else -> null
        }
    }
}

/** Two things planned at once, still ahead today or tomorrow. */
object Overlap : Need {
    override val weight = 50
    override fun reason(o: Occurrence, look: Scene): String? {
        val span = o.span ?: return null
        if (!o.open || !o.item.kind.blocksTime || span.end <= look.now) return null
        val other = firstOverlap(span, o.id, look.around) ?: return null
        return Words.overlaps(other.item.title)
    }
}

val NEEDS: List<Need> = listOf(Missed, Overdue, Now, Overlap)

/**
 * What needs the person, heaviest first, at most [limit] entries; `total` counts them all, `waiting` those still on their list.
 * Every surface shows this same list.
 */
data class Attention(val entries: List<Entry>, val total: Int, val waiting: Int = 0, val waitingEntries: List<Entry> = emptyList()) {
    data class Entry(val occurrence: Occurrence, val reason: String, val weight: Int, val waiting: Boolean = false)

    companion object {
        const val LIMIT = 5

        fun of(look: Scene, limit: Int = LIMIT): Attention {
            val best = LinkedHashMap<Pair<Long, Moment?>, Entry>()
            for (need in NEEDS) for (o in need.candidates(look)) {
                val reason = need.reason(o, look) ?: continue
                val key = o.id to o.at
                if ((best[key]?.weight ?: -1) < need.weight) best[key] = Entry(o, reason, need.weight, need.waiting)
            }
            val all = best.values.sortedWith(compareByDescending<Entry> { it.weight }.thenBy { it.occurrence.start })
            val waiting = all.filter { it.waiting }
            return Attention(all.take(limit), all.size, waiting.size, waiting)
        }
    }
}
