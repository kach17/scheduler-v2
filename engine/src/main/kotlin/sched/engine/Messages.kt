package sched.engine

/**
 * The messages waiting to be shown (BLUEPRINT: interruptions): one at a time, each for its full time, in the order they came,
 * reminders too. The first is the one on show; while something is open it waits, and its time starts when it is shown. The
 * same message again is not queued twice (again as the one on show, its time starts again); one that no longer holds is
 * dropped ([settle]). A hint comes only when nothing waits.
 */
data class Messages(val queue: List<Shown> = emptyList(), private val made: Int = 0) {
    /** A message in line. [spoken]: it is also being said, so its time includes the saying. [id]: each one its own. */
    data class Shown(val notice: Notice, val spoken: Boolean, val id: Int)

    val current: Shown? get() = queue.firstOrNull()

    fun add(notice: Notice, spoken: Boolean = false): Messages {
        val fresh = Shown(notice, spoken, made + 1)
        return when {
            // The same again as the one on show (a second "undo"): it starts its time again.
            current?.let { same(it.notice, notice) } == true -> Messages(listOf(fresh) + queue.drop(1), made + 1)
            queue.drop(1).any { same(it.notice, notice) } -> this
            else -> Messages(queue + fresh, made + 1)
        }
    }

    /** Only when nothing else waits, so a hint never covers a message. Null: not now. */
    fun hint(notice: Notice): Messages? = if (queue.isEmpty()) add(notice) else null

    /** The one on show has had its time. */
    fun gone(id: Int): Messages = if (current?.id == id) copy(queue = queue.drop(1)) else this

    /** What no longer holds leaves the line: a ring for something since finished, skipped or deleted. */
    fun settle(holds: (Notice) -> Boolean): Messages = queue.filter { holds(it.notice) }.let { if (it.size == queue.size) this else copy(queue = it) }

    private fun same(a: Notice, b: Notice) = a.text == b.text && a.button == b.button
}
