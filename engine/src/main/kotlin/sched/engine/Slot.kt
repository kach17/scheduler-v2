package sched.engine

import sched.parser.When
import sched.parser.normalize
import java.time.LocalDateTime

/** An answer to the open question: words, or a tapped option. */
sealed interface Answer {
    data class Said(val text: String) : Answer
    data class Picked(val index: Int) : Answer
}

/**
 * One thing a command still needs: its question, its options if any, and how to read an answer. A value it reads goes back to
 * the command through [Command.fill]; null means the answer did not fit.
 */
abstract class Slot(val question: String) {
    open val options: List<String> get() = emptyList()
    abstract fun read(answer: Answer, now: LocalDateTime): Any?
}

class TitleSlot : Slot(Words.ASK_TITLE) {
    override fun read(answer: Answer, now: LocalDateTime): String? =
        (answer as? Answer.Said)?.let { parser.title(it.text) }?.takeIf { it.isNotBlank() }
}

/** Which item: free words, matched against titles when the command runs again. */
class TargetSlot : Slot(Words.ASK_WHICH) {
    override fun read(answer: Answer, now: LocalDateTime): Target? =
        (answer as? Answer.Said)?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { Target.Named(it) }
}

/** When: said in any words, or one of a few ready times ([ready], from [suggestions]) tapped. */
class WhenSlot(question: String, private val ready: List<Pair<String, When>> = emptyList()) : Slot(question) {
    override val options get() = ready.map { it.first }

    override fun read(answer: Answer, now: LocalDateTime) = when (answer) {
        is Answer.Picked -> ready.getOrNull(answer.index)?.second
        is Answer.Said -> parser.moment(answer.text, now)?.takeUnless { it.isEmpty }
    }
}

class Choice<T : Any>(val label: String, val value: T, val words: Set<String>)

/** A few options: tapped, or said ("yes", "the second one", "mom"). The option sharing most words with the answer wins. */
class ChoiceSlot<T : Any>(question: String, val choices: List<Choice<T>>) : Slot(question) {
    override val options get() = choices.map { it.label }

    override fun read(answer: Answer, now: LocalDateTime): T? = when (answer) {
        is Answer.Picked -> choices.getOrNull(answer.index)?.value
        is Answer.Said -> {
            val said = words(answer.text)
            val scored = choices.map { it to (it.words intersect said).size }
            val best = scored.maxOfOrNull { it.second } ?: 0
            scored.filter { it.second == best && best > 0 }.singleOrNull()?.first?.value
        }
    }

    companion object {
        fun yesNo(question: String) = ChoiceSlot(question, listOf(
            Choice(Words.YES, true, setOf("yes", "yeah", "yep", "sure", "ok", "okay", "keep", "add", "do", "please", "right", "correct")),
            Choice(Words.NO, false, setOf("no", "nope", "don't", "dont", "not", "leave")),
        ))

        fun scope() = ChoiceSlot(Words.ASK_SCOPE, listOf(
            Choice(Words.THIS_ONE, Scope.ONE, setOf("this", "just", "only", "once", "single")),
            Choice(Words.ALL, Scope.ALL, setOf("all", "every", "everything", "series", "whole", "them")),
        ))

        /** Which of several matching items: by a word of its title, or first, second, third. */
        fun which(options: List<Occurrence>, c: Context) = ChoiceSlot(Words.ASK_WHICH, options.take(ORDINALS.size).mapIndexed { i, o ->
            Choice(listOfNotNull(o.item.title, o.start?.let { Words.at(it, c) }).joinToString(", "),
                Target.Id(o.id, o.at), words(o.item.title) - FILLER + ORDINALS[i])
        })

        private val ORDINALS = listOf(setOf("first", "1st", "1"), setOf("second", "2nd", "2"), setOf("third", "3rd", "3"))
    }
}

/** Said while a question is open, these drop the question instead of answering it. */
val DISMISS = setOf("never mind", "nevermind", "cancel", "stop", "forget it", "cancel that")

internal fun words(text: String): Set<String> = normalize(text).split(' ').filter { it.isNotEmpty() }.toSet()

/** Words that say nothing about which item is meant. */
internal val FILLER = setOf("my", "the", "a", "an", "to", "of", "for", "that", "please", "with", "appointment", "meeting", "event", "task", "todo", "reminder", "one")
internal val PRONOUNS = setOf("it", "that", "this", "them")
