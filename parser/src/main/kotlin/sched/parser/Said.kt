package sched.parser

/** What a sentence says happened to something, or should: the five ways people report on an item. */
enum class Status { DONE, CANCEL, SKIP, LATER, CHANGE }

/**
 * A sentence described, not decided (README: items first). The parser cannot see the person's items, so for a sentence no clear
 * rule claims it hands the engine its parts, and the engine decides with the items in hand: a change to one of them, or a new
 * one. [words]: what is left once time, filler and status words are taken out, past tenses in their base form ("took" ->
 * "take"). [strong]: it is plainly a report or a question about something, never a plan ("took my pills", "dentist
 * cancelled", "did I call mom"), so it never becomes a new item. [asks]: "did I…?", "have I…?". [details]: it says how long,
 * how often or by when, which only a new item would need.
 */
data class Said(val words: List<String>, val status: Status?, val strong: Boolean, val asks: Boolean, val at: When, val details: Boolean = false)

internal object Statements {
    /** Describes a sentence: `rest` is what the extractor left once the time was taken out. */
    fun describe(t: String, ex: Extracted): Said {
        val rest = ex.rest
        val at = ex.at
        val asks = asks(t)
        val found = if (asks) emptyList() else STATUS.entries.mapNotNull { (status, words) -> words.find(t)?.let { status to it.value } }
        val status = found.firstOrNull()?.first
        val strongWord = found.any { (_, w) -> STRONG.matches(w) }
        val words = (if (asks) ASKS.replace(rest, "") else rest).let { s -> STATUS.values.fold(s) { acc, r -> r.replace(acc, " ") } }
            .split(' ').filter { it.isNotEmpty() }.map { it.trim('\'', ',', '.') }.filter { it.isNotEmpty() }
        val past = words.any { it in IRREGULAR }
        val content = words.map { IRREGULAR[it] ?: it }.filter { it !in Vocab.FILLER && it !in GLUE }
        val details = ex.duration != null || ex.recurrence != null || ex.deadline != null
        return Said(content, status ?: (if (past) Status.DONE else null), strongWord || past || asks, asks, at, details)
    }

    fun asks(t: String) = ASKS.containsMatchIn(t)

    /** A request to be reminded again, said like a new reminder ("remind me again in 10 minutes"): about the ringing thing. */
    fun again(t: String) = AGAIN.containsMatchIn(t)

    /**
     * Each status and the words that say it, anywhere in the sentence. Earlier entries win: "cancelled" before "done". The
     * existing intents keep their fast paths ("mark X done", "skip X"); everything else is read from here.
     */
    private val STATUS: Map<Status, Regex> = linkedMapOf(
        Status.CANCEL to Regex("""\b(?:cancel+ed|called off|(?:don'?t|do not|no longer) need(?: to)?|not needed|not happening|isn'?t happening|is not happening|can'?t make(?: it)?|cannot make(?: it)?|forget(?: about)?|never ?mind|scrap(?:ped)?)\b"""),
        Status.SKIP to Regex("""\b(?:skipping|skipped|not going(?: to)?|not today|^no)\b"""),
        Status.LATER to Regex("""\b(?:snooze|later|not now|remind me again|again(?= in\b))\b"""),
        Status.CHANGE to Regex("""\b(?:instead|actually|moved|rescheduled)\b"""),
        Status.DONE to Regex("""\b(?:done|finished|completed|did|ticked off|checked off)\b"""),
    )

    /** Words that make a sentence a report, never a plan: with nothing on the list to match, it is not added either. */
    private val STRONG = Regex("""cancel+ed|called off|.*need.*|.*happening|can'?t make.*|cannot make.*|never ?mind|forget.*|scrap.*|snooze|done|finished|completed|did|ticked off|checked off|remind me again|again""")

    private val ASKS = Regex("""^(?:did|have|has|had)\s+(?:i|you|we)\s+(?:already\s+)?""")
    private val AGAIN = Regex("""^remind me again\b|^again in\b|\bsnooze\b""")

    /** Words that hold a sentence together but name nothing: "dentist is at 2 now" is about the dentist. */
    private val GLUE = setOf(
        "i", "i've", "i'm", "we", "that's", "thats", "there", "you", "it", "it's", "its", "is", "are", "was", "were", "be", "been", "am", "have", "has", "had",
        "at", "on", "in", "now", "just", "already", "really", "all", "then", "and", "so", "ok", "okay", "yes", "make", "change", "set",
        "this", "that", "them", "with", "about", "going", "go", "not", "no",
    )

    /**
     * Common verbs whose past tense is not "-ed", to their base form: "took my pills" is about "Take pills". Only forms that are
     * never also the present ("read", "put", "set" are left out). A regular "-ed" is matched by the engine against the item's
     * own verb, since only the item can say "called" belongs to "Call mom".
     */
    val IRREGULAR: Map<String, String> = mapOf(
        "took" to "take", "taken" to "take", "bought" to "buy", "went" to "go", "gone" to "go", "got" to "get", "gotten" to "get",
        "did" to "do", "made" to "make", "paid" to "pay", "sent" to "send", "ate" to "eat", "eaten" to "eat", "drank" to "drink",
        "drunk" to "drink", "wrote" to "write", "written" to "write", "gave" to "give", "given" to "give", "saw" to "see", "seen" to "see",
        "met" to "meet", "brought" to "bring", "caught" to "catch", "fed" to "feed", "found" to "find", "left" to "leave",
        "ran" to "run", "rang" to "ring", "sold" to "sell", "spoke" to "speak", "spoken" to "speak", "swam" to "swim", "taught" to "teach",
        "told" to "tell", "thought" to "think", "threw" to "throw", "thrown" to "throw", "woke" to "wake", "wore" to "wear", "won" to "win",
        "drove" to "drive", "driven" to "drive", "flew" to "fly", "kept" to "keep", "slept" to "sleep", "built" to "build", "sat" to "sit",
        "stood" to "stand", "began" to "begin", "begun" to "begin", "chose" to "choose", "forgot" to "forget", "hung" to "hang",
    )
}

/** Common verbs in their base form: what a title's action is, so the engine can tell "pills" from "take" in "Take pills". */
object Verbs {
    val BASE: Set<String> = Statements.IRREGULAR.values.toSet() + setOf(
        "call", "phone", "text", "email", "message", "ring", "book", "check", "clean", "wash", "cook", "water", "fix", "pick", "walk",
        "visit", "finish", "start", "submit", "order", "read", "study", "practice", "practise", "prepare", "review", "file", "print",
        "return", "renew", "collect", "deliver", "post", "mail", "plan", "pack", "charge", "change", "buy", "pay", "do", "have",
        "put", "set", "clear", "tidy", "sort", "empty", "fill", "open", "close", "move", "help", "ask", "reply", "answer", "watch",
        "listen", "play", "learn", "work", "train", "exercise", "stretch", "shower", "brush", "iron", "vacuum", "hoover", "mop", "dust",
    )
}
