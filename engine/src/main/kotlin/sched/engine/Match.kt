package sched.engine

/**
 * Which item the words mean (BLUEPRINT: meaning): the one matcher, for a command's target and for what is said about an item.
 * Plain rules, no model: each spoken word scores against each title word (the same word or one of its forms, a word's start,
 * words joined or split, one slip of spelling on a longer word), an item scores by how well the words cover it, and a margin
 * decides: clearly ahead acts, close asks which, too weak finds nothing. Every number is here, named.
 */
internal object Match {
    /** A word's start, either way ("dent" for "Dentist", "meetings" for "meeting"). */
    const val START = 0.9f
    /** Two words said as one or one as two ("check up" for "Checkup"). */
    const val JOINED = 0.9f
    /** Spelling this close counts as a slip ("dentest" for "dentist"); only for words this long, so "gym" is never "gem". */
    const val NEAR = 0.88f
    const val NEAR_LETTERS = 5
    /** Enough to act on; the best must be this far ahead of the next, or it asks which. */
    const val ACT = 0.75f
    const val MARGIN = 0.15f
    /** The title covered counts only when at least this much of what was said belongs to it ("dentist thing", not "gym bag"). */
    const val OWNED = 0.5f

    /** How well a spoken word [w] stands for a title word [d], 0 to 1. */
    fun word(w: String, d: String): Float = when {
        w == d || forms(w, d) -> 1f
        w.startsWith(d) || d.startsWith(w) -> START
        else -> near(w, d)
    }

    /** The same word, or a slip of spelling: what an item's own words need ("pills" for "pill", "dentest" for "dentist"). */
    fun same(w: String, d: String): Boolean = w == d || forms(w, d) || near(w, d) > 0f

    /**
     * How well [said] names a title with these [own] words: the better of the words said covered by the title, and (when at least
     * half of what was said belongs to it) the title covered by the words said. Order matters only for words joined or split.
     */
    fun score(said: List<String>, own: List<String>): Float {
        if (said.isEmpty() || own.isEmpty()) return 0f
        val saidCovered = covered(said, own)
        val ownCovered = if (saidCovered >= OWNED) covered(own, said, spoken = false) else 0f
        return maxOf(saidCovered, ownCovered)
    }

    /** What the margin decides among scored candidates. [prefer]: context that breaks an exact tie, strongest first. */
    sealed interface Pick<out T> {
        data class One<T>(val it: T) : Pick<T>
        data class Many<T>(val options: List<T>) : Pick<T>
        data object None : Pick<Nothing>
    }

    fun <T> pick(scored: List<Pair<T, Float>>, prefer: List<(T) -> Boolean> = emptyList()): Pick<T> {
        val best = scored.maxOfOrNull { it.second } ?: return Pick.None
        if (best < ACT) return Pick.None
        val close = scored.filter { it.second > best - MARGIN }
        if (close.size == 1) return Pick.One(close[0].first)
        // Only an exact tie is broken by context (what just rang, what is on screen, ...); anything merely close is asked.
        val top = close.filter { it.second == best }.map { it.first }
        if (top.size == close.size) for (p in prefer) top.singleOrNull(p)?.let { return Pick.One(it) }
        return Pick.Many(close.map { it.first })
    }

    /** The average over [from] of each word's best match in [to], with words joined or split matched as one. */
    private fun covered(from: List<String>, to: List<String>, spoken: Boolean = true): Float {
        val best = FloatArray(from.size)
        fun score(a: String, b: String) = if (spoken) word(a, b) else word(b, a)
        for (i in from.indices) best[i] = to.maxOf { score(from[i], it) }
        // Two words of one side said as one word of the other: "work out" for "Workout", "checkup" for "Check up".
        for (i in 0 until from.size - 1) {
            val joined = from[i] + from[i + 1]
            if (to.any { score(joined, it) >= 1f }) { best[i] = maxOf(best[i], JOINED); best[i + 1] = maxOf(best[i + 1], JOINED) }
        }
        for (j in 0 until to.size - 1) {
            val joined = to[j] + to[j + 1]
            for (i in from.indices) if (score(from[i], joined) >= 1f) best[i] = maxOf(best[i], JOINED)
        }
        return best.average().toFloat()
    }

    /** A slip of spelling on a longer word: Jaro-Winkler similarity, which weighs a shared start as names are misheard. */
    private fun near(a: String, b: String): Float {
        if (a.length < NEAR_LETTERS || b.length < NEAR_LETTERS) return 0f
        val s = jaroWinkler(a, b)
        return if (s >= NEAR) s else 0f
    }

    /** "called" for "call", "pills" for "pill", "calling" for "call": a word in another form. */
    private fun forms(w: String, d: String): Boolean = pastOf(w, d) ||
        w == d + "s" || w == d + "es" || d == w + "s" || d == w + "es" ||
        w == d + "ing" || (d.endsWith("e") && w == d.dropLast(1) + "ing") || (d.isNotEmpty() && w == d + d.last() + "ing")

    /** "called" for "call", "watered" for "water", "tidied" for "tidy", "stopped" for "stop". */
    fun pastOf(w: String, d: String): Boolean = d.isNotEmpty() &&
        (w == d + "ed" || (d.endsWith("e") && w == d + "d") || (d.endsWith("y") && w == d.dropLast(1) + "ied") || w == d + d.last() + "ed")

    private fun jaroWinkler(a: String, b: String): Float {
        if (a == b) return 1f
        val window = (maxOf(a.length, b.length) / 2 - 1).coerceAtLeast(0)
        val aHit = BooleanArray(a.length)
        val bHit = BooleanArray(b.length)
        var matches = 0
        for (i in a.indices) {
            for (j in maxOf(0, i - window)..minOf(b.length - 1, i + window)) {
                if (bHit[j] || a[i] != b[j]) continue
                aHit[i] = true; bHit[j] = true; matches++; break
            }
        }
        if (matches == 0) return 0f
        var k = 0
        var swaps = 0
        for (i in a.indices) {
            if (!aHit[i]) continue
            while (!bHit[k]) k++
            if (a[i] != b[k]) swaps++
            k++
        }
        val m = matches.toFloat()
        val jaro = (m / a.length + m / b.length + (m - swaps / 2f) / m) / 3f
        val prefix = a.zip(b).takeWhile { it.first == it.second }.size.coerceAtMost(4)
        return jaro + prefix * 0.1f * (1f - jaro)
    }
}
