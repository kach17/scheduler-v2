package sched.parser

/**
 * Typed shorthand and a recognizer's slips of this app's own words, rewritten before any rule reads the sentence: "tmrw" is
 * tomorrow, "thurs 3pm" is Thursday, "6p" is 6pm, "at for" is at four. Not a spelling checker: only words a schedule's sentences
 * use, and each only where it can mean one thing (a weekday's short form beside a time or after "on", a number word's sound-alike
 * where a time goes). The person's own words ([keep]: those of their titles) are never touched.
 */
object Shorthand {
    fun expand(text: String, keep: Set<String> = emptySet()): String {
        val glued = text
            .replace(AT_SIGN, " at ").replace(AMPERSAND, " and ").replace(WITH, "with ")
            .replace(AM_PM) { "${it.groupValues[1]}${it.groupValues[2].lowercase()}m" }
        val tokens = glued.trim().split(SPACE)
        val out = ArrayList<String>(tokens.size)
        for ((i, token) in tokens.withIndex()) {
            val (core, tail) = split(token)
            val w = core.lowercase()
            val before = tokens.getOrNull(i - 1)?.let { split(it).first.lowercase() }
            val after = tokens.getOrNull(i + 1)?.let { split(it).first.lowercase() }
            val day = w.removeSuffix("'s")
            out += when {
                w.isEmpty() || w in keep -> token
                w in WORDS -> WORDS.getValue(w) + tail
                // "Thursday's afternoon": the day, without the possessive that would end up in the title. Only before a part of
                // the day: "today's judo" names an item, and stays as said.
                w.endsWith("'s") && (day in DAY_WORDS || day in DAYS.values) && after in PARTS -> day + tail
                // Alone (the answer to "When?") it can only be the day. "sat", "sun" and "wed" are words too: "sat at" is not a day.
                w in DAYS && (tokens.size == 1 || before in DAY_BEFORE || after != null && (if (w in WORDS_TOO) TIME_AFTER_STRICT else TIME_AFTER).matches(after)) ->
                    DAYS.getValue(w) + tail
                w in SLIPS && ((before in TIME_BEFORE && (after == null || TIME_AFTER.matches(after))) || after in AMPM) -> SLIPS.getValue(w) + tail
                else -> token
            }
        }
        return out.joinToString(" ")
    }

    /**
     * Said in the small hours, before the person has slept: the coming day is still "tomorrow" to them, so it is read as the
     * calendar's today ("tomorrow at 9" at 01:30 is 09:00 this morning), and "the day after tomorrow" as tomorrow.
     */
    fun smallHours(text: String): String = text.replace(TOMORROWS) { m ->
        val w = m.value.lowercase()
        when {
            w.endsWith("day after tomorrow") -> "tomorrow"
            w.endsWith("night") -> "tonight"
            m.groupValues[1].isNotEmpty() -> "this ${m.groupValues[1].lowercase()}"
            else -> "today"
        }
    }

    /** One pass, so "the day after tomorrow" becomes tomorrow and is not read again as today. */
    private val TOMORROWS = Regex("""(?i)\b(?:the )?day after tomorrow\b|\btomorrow (morning|afternoon|evening)\b|\btomorrow night\b|\btomorrow\b""")

    /** A token's word and what trails it ("thurs," is "thurs" and ","). */
    private fun split(token: String): Pair<String, String> {
        val end = token.indexOfLast { it.isLetterOrDigit() } + 1
        return token.substring(0, end) to token.substring(end)
    }

    /** Always one meaning. */
    private val WORDS = mapOf(
        "tmrw" to "tomorrow", "tmr" to "tomorrow", "tmw" to "tomorrow", "tmrrw" to "tomorrow", "2moro" to "tomorrow", "2morrow" to "tomorrow",
        "tdy" to "today", "tonite" to "tonight", "2nite" to "tonight", "appt" to "appointment",
    )

    /** A weekday's short form: a day only beside a time or after a day's lead word, so "I sat down" or "Sun lounger" stay. */
    private val DAYS = mapOf(
        "mon" to "monday", "tue" to "tuesday", "tues" to "tuesday", "wed" to "wednesday", "weds" to "wednesday",
        "thu" to "thursday", "thur" to "thursday", "thurs" to "thursday", "fri" to "friday", "sat" to "saturday", "sun" to "sunday",
    )
    private val DAY_WORDS = setOf("today", "tomorrow", "tonight")
    private val WORDS_TOO = setOf("sat", "sun", "wed")
    private val PARTS = setOf("morning", "afternoon", "evening", "night")
    private val DAY_BEFORE = setOf("on", "next", "this", "every", "by", "until", "till", "from", "before", "after", "last")

    /** A recognizer writes a number word as its sound-alike; only where a time goes ("at for", "for pm") is it the number. */
    private val SLIPS = mapOf("for" to "four", "to" to "two", "too" to "two", "won" to "one", "ate" to "eight")
    private val TIME_BEFORE = setOf("at", "by", "until", "till", "around", "from")
    private val AMPM = setOf("am", "pm")

    /** What can follow a day or a time: a number, am or pm, a part of the day, or a day. */
    private val TIME_AFTER = Regex("""\d.*|am|pm|at|morning|afternoon|evening|night|tonight|noon|thirty|fifteen|forty-five|o'clock|oclock|today|tomorrow|${Lex.WD}""")
    private val TIME_AFTER_STRICT = Regex("""\d.*|am|pm|morning|afternoon|evening|night|noon""")

    private val SPACE = Regex("""\s+""")
    private val AT_SIGN = Regex("""\s*@\s*""")
    private val AMPERSAND = Regex("""\s*&\s*""")
    private val WITH = Regex("""(?i)\bw/\s*""")
    /** "6p", "6:30a": the hour with a bare a or p. Only joined to the digits, so "3 a day" stays. */
    private val AM_PM = Regex("""(?i)\b(\d{1,2}(?::\d{2})?)([ap])\b""")
}
