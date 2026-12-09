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
    fun freeSlots(s: Snapshot, c: Context, date: LocalDate, minutes: Int): List<Span> {
        val st = s.settings
        val from = maxOf(Moment.of(date, st.dayStart), if (date == c.today) c.moment else Moment.startOf(date))
        val to = Moment.of(date, st.dayEnd)
        if (from >= to) return emptyList()
        val busy = s.occurrences(Span(from - Moment.DAY, to)).filter { it.open && it.item.kind.blocksTime }.mapNotNull { it.span }
        return Span(from, to).gaps(busy).filter { it.minutes >= minutes }
    }

    /** Items whose title contains every word typed, as word starts. Upcoming first, then the rest. */
    fun search(s: Snapshot, text: String): List<Item> {
        val typed = words(text)
        if (typed.isEmpty()) return emptyList()
        return s.items.values.filter { item -> val title = words(item.title); typed.all { w -> title.any { it.startsWith(w) } } }
            .sortedWith(compareBy<Item> { it.start == null }.thenBy { it.start }.thenBy { it.title })
    }
}
