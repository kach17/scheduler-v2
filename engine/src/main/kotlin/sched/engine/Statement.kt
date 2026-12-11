package sched.engine

import sched.parser.Said
import sched.parser.Status
import sched.parser.Verbs
import sched.parser.When

/**
 * Items first (README): a sentence no clear rule claimed. When it covers one of the person's items' own words it is about that
 * item, and what else it says decides the change: done, cancelled, skipped, later, a new time, or a question about it. One
 * question when that is unclear. Only a sentence that names nothing on the list, and is not plainly a report, becomes a new
 * item ([create]). A sentence of status words alone ("done", "later") is about the item in focus.
 */
data class Statement(val create: Command?, val said: Said, val target: Target.Id? = null) : Command {
    enum class Answer { NEW, CHANGE }

    override fun fill(value: Any): Command = when (value) {
        is Target.Id -> copy(target = value)
        Answer.NEW -> create ?: this
        Answer.CHANGE -> target?.let { Move(it, Motion.To(said.at)) } ?: this
        else -> this
    }

    override fun resolve(s: Snapshot, c: Context): Resolution {
        val found = target?.let { t -> s.items[t.id]?.let { Anchor.One(occurrence(s, c, it, t.at, null), false, emptyList()) } ?: Anchor.None }
            ?: anchor(s, c, said.words, open = said.status == null && !said.asks)
        if (said.asks) return when (found) {
            is Anchor.One -> Resolution.Say(Words.doneYet(found.occ, c))
            is Anchor.Many -> Resolution.NeedInfo(ChoiceSlot.which(found.options, c), this)
            Anchor.None -> Resolution.Say(Words.notFound(phrase))
        }
        val status = said.status ?: Status.DONE.takeIf { found is Anchor.One && found.past }
            ?: return plain(found, s, c)
        return when (found) {
            is Anchor.One -> change(status, found.occ, c).resolve(s, c)
            is Anchor.Many -> Resolution.NeedInfo(ChoiceSlot.which(found.options, c), this)
            Anchor.None -> when {
                said.words.isEmpty() -> focus(s, c, status)?.let { change(status, it, c).resolve(s, c) } ?: whichStarted(s, c)
                said.strong -> Resolution.Say(Words.notFound(phrase))
                else -> create?.resolve(s, c) ?: Resolution.Say(Words.notFound(phrase))
            }
        }
    }

    /** The words that name something, for "Couldn't find …": no verbs, no numbers. */
    private val phrase get() = said.words.filter { it !in Verbs.BASE && it.any(Char::isLetter) }.ifEmpty { said.words }.joinToString(" ")

    /** No status: a new time moves the item named; anything more is either a new thing or one question. */
    private fun plain(found: Anchor, s: Snapshot, c: Context): Resolution {
        val one = found as? Anchor.One ?: return create?.resolve(s, c) ?: Resolution.Fail(Failure.NOT_UNDERSTOOD)
        val title = one.occ.item.title
        val start = one.occ.start
        // Said again at the time it already has: the same thing captured twice, which the new item's own check asks about.
        val again = start != null && !said.at.isEmpty && (said.at.time ?: start.time) == start.time && (said.at.date ?: start.date) == start.date
        return when {
            again && create != null -> create.resolve(s, c)
            one.extra.isEmpty() && !said.at.isEmpty && !said.details -> Move(one.occ.target, Motion.To(said.at)).resolve(s, c)
            // Its own action on something else ("buy flowers for mom" beside "Call mom") is a new thing.
            create != null && one.extra.any { it in Verbs.BASE && it !in ABOUT_IT } -> create.resolve(s, c)
            create == null -> Move(one.occ.target, Motion.To(said.at)).resolve(s, c)
            else -> Resolution.NeedInfo(newOrMove(title), copy(target = one.occ.target))
        }
    }

    /** What a status does to one occurrence. Cancelled or skipped: this one of a series, or a single item (with Undo). */
    private fun change(status: Status, occ: Occurrence, c: Context): Command {
        val t = occ.target
        return when (status) {
            Status.DONE -> Complete(t)
            Status.CANCEL, Status.SKIP -> if (occ.item.repeat != null) Skip(t, occ.start?.date) else Delete(t)
            Status.LATER -> when {
                !said.at.isEmpty -> Move(t, Motion.To(said.at))
                occ.start != null && alertOf(occ) <= c.moment -> Snooze(t)
                else -> Move(t, Motion.To(When()))
            }
            Status.CHANGE -> Move(t, Motion.To(said.at))
        }
    }

    /**
     * The item in focus: the one that just rang, else the one happening now. A correction ("tomorrow instead") also means the
     * one last touched; "done" alone never guesses that far, it asks.
     */
    private fun focus(s: Snapshot, c: Context, status: Status): Occurrence? =
        c.rang?.let { r -> s.items[r.id]?.let { occurrence(s, c, it, r.at, null) } }
            ?: s.occurrences(Span.day(c.today)).firstOrNull { o -> o.open && o.span?.let { c.moment >= it.start && c.moment < it.end } == true }
            ?: c.last.takeIf { status == Status.CHANGE }?.let { s.items[it] }?.let { occurrence(s, c, it, null, null) }

    /** Nothing in focus: which of today's things that have started, the one last touched first, then the latest. */
    private fun whichStarted(s: Snapshot, c: Context): Resolution {
        val started = s.occurrences(Span.day(c.today)).filter { it.open && it.start != null && it.start <= c.moment }
            .sortedWith(compareBy<Occurrence> { it.id != c.last }.thenByDescending { it.start })
        return if (started.isEmpty()) Resolution.Fail(Failure.NOT_UNDERSTOOD) else Resolution.NeedInfo(ChoiceSlot.which(started, c), this)
    }
}

/** Verbs that say how an item goes rather than name another action: "start gym" is still about the gym. */
private val ABOUT_IT = setOf("start", "begin", "finish", "do", "go", "have", "make")

/** What a sentence's words point at among the person's items. */
internal sealed interface Anchor {
    /** One item. [past]: a word is its own verb in the past ("called" for "Call mom"). [extra]: words that are not its own. */
    data class One(val occ: Occurrence, val past: Boolean, val extra: List<String>) : Anchor
    data class Many(val options: List<Occurrence>) : Anchor
    data object None : Anchor
}

/**
 * An item is named when the sentence covers its own words (by [Match.same]: a form of the word, or a slip of spelling): its title
 * without filler or, where it has any, its common verbs ("Take pills" needs "pills"). The most specific match wins; equal ones prefer what is open today. [open]: only open items
 * count, so a plain mention of something already done is a new thing.
 */
internal fun anchor(s: Snapshot, c: Context, said: List<String>, open: Boolean): Anchor {
    if (said.isEmpty()) return Anchor.None
    val matched = s.items.values.mapNotNull { item ->
        val title = words(item.title).filter { it !in FILLER }
        val own = title.filter { it !in Verbs.BASE }.ifEmpty { title }
        if (own.isEmpty() || !own.all { d -> said.any { w -> Match.same(w, d) } }) return@mapNotNull null
        val occ = occurrence(s, c, item, null, null)
        if (open && !occ.open) return@mapNotNull null
        own.size to Anchor.One(occ, said.any { w -> title.any { Match.pastOf(w, it) } }, said.filter { w -> w !in FILLER && title.none { Match.same(w, it) } })
    }
    val best = matched.maxOfOrNull { it.first } ?: return Anchor.None
    val top = matched.filter { it.first == best }.map { it.second }
    val pick = top.filter { it.occ.open && it.occ.start?.date == c.today }.ifEmpty { top.filter { it.occ.open } }.ifEmpty { top }
    return pick.singleOrNull() ?: Anchor.Many(pick.map { it.occ }.sortedWith(compareBy<Occurrence> { it.start == null }.thenBy { it.start }))
}


/** The one question when words could be a new thing or one of the person's items moved: "A new one, or move Gym?". */
internal fun newOrMove(title: String) = ChoiceSlot(Words.askNewOrChange(title), listOf(
    Choice(Words.ADD_NEW, Statement.Answer.NEW, setOf("new", "add", "another", "second")),
    Choice(Words.moveItem(title), Statement.Answer.CHANGE, setOf("move", "change", "that", "it") + words(title)),
))

/**
 * A recognizer's first guess would add [create] at [at], while another of its guesses names the person's item [target]: one
 * question, so a misheard name never becomes a near-duplicate. Add new keeps the first guess as said; Move moves theirs.
 */
internal data class NewOrMove(val create: Command, val target: Target.Id, val at: When, val title: String) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution = Resolution.NeedInfo(newOrMove(title), this)
    override fun fill(value: Any): Command = when (value) {
        Statement.Answer.NEW -> create
        Statement.Answer.CHANGE -> Move(target, Motion.To(at))
        else -> this
    }
}
