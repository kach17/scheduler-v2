package sched.engine

import java.time.LocalDate
import java.time.YearMonth

/**
 * A pure view of the snapshot (and of the clock, if `usesClock`), remembered until either changes. Each surface reads the
 * same view, so they cannot disagree, and a minute tick recomputes only views that use the clock.
 */
class Derived<A, V>(private val usesClock: Boolean, private val compute: (Snapshot, Context, A) -> V) {
    private var snapshot: Snapshot? = null
    private var minute: Moment? = null
    private val cache = LinkedHashMap<A, V>()

    @Synchronized
    fun get(s: Snapshot, c: Context, arg: A): V {
        if (s !== snapshot || (usesClock && c.moment != minute)) { cache.clear(); snapshot = s; minute = c.moment }
        cache[arg]?.let { return it }
        return compute(s, c, arg).also {
            cache[arg] = it
            if (cache.size > KEPT) cache.remove(cache.keys.first())
        }
    }

    private companion object { const val KEPT = 16 }
}

/** Where a block sits across the day's width: lane `index` of `of` lanes in its group of overlapping blocks. */
data class Lane(val occurrence: Occurrence, val index: Int, val of: Int)

/** The reads, as pure functions. The engine serves them through [Derived]; checks call them directly. */
object Views {
    fun day(s: Snapshot, date: LocalDate): List<Occurrence> = s.occurrences(Span.day(date))

    fun range(s: Snapshot, from: LocalDate, to: LocalDate): List<Occurrence> =
        if (to < from) emptyList() else s.occurrences(Span(Moment.startOf(from), Moment.startOf(to.plusDays(1))))

    /** Open things per day of the month, for the month grid's marks. */
    fun month(s: Snapshot, ym: YearMonth): Map<LocalDate, Int> =
        range(s, ym.atDay(1), ym.atEndOfMonth()).filter { it.open }.groupingBy { it.start!!.date }.eachCount()

    fun next(s: Snapshot, c: Context): Occurrence? = s.occurrences(Span(c.moment, c.moment + 7 * Moment.DAY)).firstOrNull { it.open }

    /** Free stretches of the waking day at least `minutes` long, from now on if the day is today. */
    fun freeSlots(s: Snapshot, c: Context, date: LocalDate, minutes: Int): List<Span> = free(s, c, date).filter { it.minutes >= minutes }

    /**
     * Free time on `date` inside the waking day (and inside [from, to) if given), by the one placement rule every "find a time"
     * uses (BLUEPRINT: finding a time): never sooner than [LATER] minutes from now, starting on a quarter hour, and [GAP] minutes kept free
     * before and after what is already planned, so there is time to switch.
     */
    internal fun free(s: Snapshot, c: Context, date: LocalDate, from: java.time.LocalTime? = null, to: java.time.LocalTime? = null): List<Span> {
        val st = s.settings
        val soonest = Moment((c.moment.minutes + LATER + QUARTER - 1) / QUARTER * QUARTER)
        val start = maxOf(Moment.of(date, maxOf(from ?: st.dayStart, st.dayStart)), soonest)
        val end = Moment.of(date, minOf(to ?: st.dayEnd, st.dayEnd))
        if (start >= end) return emptyList()
        val busy = s.occurrences(Span(start - Moment.DAY, end)).filter { it.open && it.item.kind.blocksTime }
            .mapNotNull { it.span?.let { b -> Span(b.start - GAP, b.end + GAP) } }
        return Span(start, end).gaps(busy)
    }

    /** "Later" is at least this far from now. */
    const val LATER = 15
    /** Kept free before and after what is planned. */
    const val GAP = 10
    private const val QUARTER = 15

    /**
     * Side by side where they overlap: each group of blocks that overlap one another, directly or through a third, shares the
     * width; each block takes the first lane free at its start. Blocks without a time are left out.
     */
    fun lanes(occurrences: List<Occurrence>): List<Lane> {
        val timed = occurrences.filter { it.span != null }.sortedWith(compareBy<Occurrence> { it.start }.thenByDescending { it.item.length })
        val out = ArrayList<Lane>()
        var group = ArrayList<Pair<Occurrence, Int>>()
        var groupEnd: Moment? = null
        val laneEnds = ArrayList<Moment>()
        fun close() {
            val of = (group.maxOfOrNull { it.second } ?: -1) + 1
            group.forEach { (o, i) -> out += Lane(o, i, of) }
            group = ArrayList(); laneEnds.clear()
        }
        for (o in timed) {
            val span = o.span!!
            if (groupEnd != null && span.start >= groupEnd) close()
            val lane = laneEnds.indexOfFirst { it <= span.start }.let { if (it >= 0) it else { laneEnds += span.end; laneEnds.size - 1 } }
            laneEnds[lane] = span.end
            group += o to lane
            groupEnd = if (groupEnd == null || span.end > groupEnd) span.end else groupEnd
        }
        close()
        return out
    }

    /** Items whose title contains every word typed, as word starts. Upcoming first, then the rest. */
    fun search(s: Snapshot, text: String): List<Item> {
        val typed = words(text)
        if (typed.isEmpty()) return emptyList()
        return s.items.values.filter { item -> val title = words(item.title); typed.all { w -> title.any { it.startsWith(w) } } }
            .sortedWith(compareBy<Item> { it.start == null }.thenBy { it.start }.thenBy { it.title })
    }
}
