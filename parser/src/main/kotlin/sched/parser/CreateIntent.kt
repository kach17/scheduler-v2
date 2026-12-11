package sched.parser

/**
 * Everything no clear rule claimed. Said as a new thing ("add", "remind me to", "schedule"), it is one; otherwise it is an open
 * sentence, carrying the new item it would be, and the engine looks first for an item it is about. Last in the list.
 */
internal val CreateIntent = Intent("create", { true }) { u ->
    val body = Phrasing.body(u.t)
    val ex = Extractor.run(body, u.now)
    val rel = if (ex.at.time == null) RELATIVE.find(ex.rest) else null
    val relative = rel?.let { Relative(it.groupValues[2] == "after", it.groupValues[3], Phrasing.restoreCase(Phrasing.cleanTitle(it.groupValues[1]).first, u.text)) }
    val made = create(u, body, ex).withRelative(relative)
    val explicit = (REMINDER.containsMatchIn(u.t) || EXPLICIT.containsMatchIn(u.t)) && !Statements.again(u.t)
    // "after judo" says when, not what: it is not what the sentence is about.
    if (explicit) made else Command.Open(made, Statements.describe(body, if (rel == null) ex else ex.copy(rest = rel.groupValues[1])))
}

private fun Command.withRelative(r: Relative?): Command = if (r == null) this else when (this) {
    is Command.CreateTask -> copy(relative = r)
    is Command.CreateAppointment -> copy(relative = r)
    is Command.AddReminder -> copy(relative = r)
    else -> this
}

/** "cook food after judo": what, then after or before which other thing. Only when no clock time was said. */
private val RELATIVE = Regex("""^(.+?)\s+(after|before)\s+(?:(?:the|my|our)\s+)?([a-z][\w' -]*)$""")

/** "did I take my pills", "have I called mom": a question about an item, answered by the engine. Before other questions. */
internal val AskedIntent = Intent("asked", { Statements.asks(it.t) }) { u ->
    val body = Phrasing.body(u.t)
    val ex = Extractor.run(body, u.now)
    Command.Open(null, Statements.describe(body, ex))
}

private fun create(u: Utterance, body: String, ex: Extracted): Command {
    val t = u.t
    val (title0, kindWord) = Phrasing.cleanTitle(ex.rest)
    val title = Phrasing.restoreCase(title0, u.text)

    // A reminder, an appointment or a repeating item needs a real time: "morning" gives it a default, marked as assumed.
    fun withPartTime() = if (ex.at.time == null && ex.part != null) ex.at.merge(When(null, ex.part.defaultTime, true)) else ex.at

    if (REMINDER.containsMatchIn(t) || REMINDER.containsMatchIn(body)) return Command.AddReminder(title, withPartTime(), ex.recurrence)

    val isAppointment = Vocab.APPT_WORD.containsMatchIn(t) ||
        (BOOK_VERB.containsMatchIn(t) && ex.at.time != null)
    if (isAppointment) {
        val name = title.ifBlank { (kindWord ?: "appointment").replaceFirstChar { it.uppercase() } }
        return Command.CreateAppointment(name, withPartTime(), ex.duration, ex.recurrence)
    }
    return if (ex.recurrence != null) Command.CreateTask(title, ex.duration, withPartTime(), ex.deadline, ex.recurrence)
    else Command.CreateTask(title, ex.duration, ex.at, ex.deadline, null, ex.part)
}

private val EXPLICIT = Regex("""^(?:add|create|schedule|book|set up|put|new|another|plan|pencil in|block)\b""")
private val REMINDER = Regex("""^(?:remind me|(?:set|add|make|create|put|new)(?: me)?(?: (?:an?|the|my))?(?: new)? reminder|reminders? (?:to|for|about|that)|(?:don'?t|do not) let me forget)\b""")
private val BOOK_VERB = Regex("""^(?:schedule|book|set up|mark|block|pencil in)\b""")
