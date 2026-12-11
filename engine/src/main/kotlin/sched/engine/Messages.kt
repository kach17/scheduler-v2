package sched.engine

/**
 * The message on show (BLUEPRINT: interruptions): one at a time, and the newest replaces it at once, so a message is never late
 * and Undo always means the latest change. A ring replaces it too: it is the one message that cannot wait. While something is
 * open the newest waits, alone, and its time starts when it is shown; one that no longer holds is dropped ([settle]). A hint
 * comes only when nothing is on show.
 */
data class Messages(val current: Shown? = null, private val made: Int = 0) {
    /**
     * A message. [spoken]: it is also being said, so its time includes the saying. [id]: each one its own. [where]: what was
     * open when it came, so the form says only its own replies. [ring]: something ringing, shown wherever a message can be.
     */
    data class Shown(val notice: Notice, val spoken: Boolean, val id: Int, val where: Mode = Mode.Day, val ring: Boolean = false)

    fun add(notice: Notice, spoken: Boolean = false, where: Mode = Mode.Day, ring: Boolean = false): Messages =
        Messages(Shown(notice, spoken, made + 1, where, ring), made + 1)

    /** Only when nothing is on show, so a hint never covers a message. Null: not now. */
    fun hint(notice: Notice): Messages? = if (current == null) add(notice) else null

    /** The one on show has had its time. */
    fun gone(id: Int): Messages = if (current?.id == id) copy(current = null) else this

    /** One that no longer holds goes: a ring for something since finished, skipped or deleted. */
    fun settle(holds: (Notice) -> Boolean): Messages = if (current == null || holds(current.notice)) this else copy(current = null)
}
