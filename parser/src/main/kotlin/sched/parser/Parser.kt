package sched.parser

import java.time.LocalDate
import java.time.LocalDateTime

/** Deterministic text -> [Command]. Pure: pass `now` in. Each thing a person can mean lives in its own *Intent.kt file. */
class Parser {

    /** The order is the order of precedence: put a new intent where it must win. `create` is last and takes everything left over. */
    private val intents: List<Intent> = listOf(
        UndoIntent, NextIntent, QueryIntent, AskedIntent, QuestionIntent, CompleteIntent, ShiftIntent, SkipIntent, CancelIntent, RescheduleIntent, UnsupportedIntent, OrphanCorrectionIntent, CreateIntent,
    )

    /** [keep]: the person's own words, which [Shorthand] never rewrites. */
    fun parse(text: String, now: LocalDateTime, keep: Set<String> = emptySet()): Command {
        val u = utterance(Shorthand.expand(text, keep), now) ?: return Command.Unknown(text)
        return intents.firstNotNullOf { if (it.claims(u)) it.build(u) else null }
    }

    /** Names of the specific intents whose trigger fits this sentence (not the catch-all). More than one is an overlap to be declared. */
    internal fun claimedBy(text: String, now: LocalDateTime): List<String> {
        val u = utterance(text, now) ?: return emptyList()
        return intents.filter { it !== CreateIntent && it.claims(u) }.map { it.name }
    }

    /** The sentence, cleaned, as every intent reads it; none when nothing is left of it or it is only noise. */
    private fun utterance(text: String, now: LocalDateTime): Utterance? {
        val t = Phrasing.clean(text)
        return if (t.isEmpty() || t in Phrasing.NOISE) null else Utterance(text, t, now)
    }

    /** A short answer read as a moment: "5", "tomorrow", "at 6 tonight". Empty when it names none. */
    fun moment(text: String, now: LocalDateTime): When = Extractor.reply(normalize(Shorthand.expand(text)), now).at

    /** A short answer read as a title: "buy milk" becomes "Buy milk", the speaker's capitals kept. Blank when nothing is left. */
    fun title(text: String): String = Phrasing.restoreCase(Phrasing.cleanTitle(normalize(text)).first, text).trim()

    /** The words that name an existing item, with the day they mention taken out: "today's judo", "judo on wednesday". */
    fun reference(text: String, now: LocalDateTime, keep: Set<String> = emptySet()): Reference {
        val t = normalize(Shorthand.expand(text, keep))
        val d = findDate(t, now.toLocalDate())
        val rest = (if (d == null) t else t.removeRange(d.range)).replace(POSSESSIVE, " ").squeeze()
        return Reference(rest, d?.value)
    }
}

data class Reference(val words: String, val date: LocalDate?)

private val POSSESSIVE = Regex("""^'s\b|(?<=\s)'s\b""")
