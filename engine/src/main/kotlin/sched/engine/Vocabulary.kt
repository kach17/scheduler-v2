package sched.engine

import java.time.LocalDate

/**
 * Which words exist, in two layers (BLUEPRINT: meaning): the parser's own (days, times, shorthand: [sched.parser.Shorthand]) and
 * the person's, from their titles. The person's outrank the parser's: shorthand never rewrites one of them ("Sun" in "Sun
 * lounger" stays), and the recognizer is asked to favour them.
 */
internal object Vocabulary {
    /** The words of the person's open titles: never rewritten by the parser's shorthand. */
    fun yours(s: Snapshot): Set<String> = s.items.values.filter { it.done == null }.flatMapTo(HashSet()) { words(it.title) }

    /** The titles the recognizer is asked to favour: what is open in the coming week and the to-do list, at most [FAVOURED]. */
    fun favoured(s: Snapshot, today: LocalDate): List<String> {
        val week = s.occurrences(Span.days(today, 7)).filter { it.open }.map { it.item.title }
        val todo = s.items.values.filter { it.start == null && it.done == null }.map { it.title }
        return (week + todo).distinct().take(FAVOURED)
    }

    private const val FAVOURED = 50
}
