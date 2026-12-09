package sched.engine

import sched.parser.Parser
import java.time.LocalDateTime

/**
 * Phase 0 placeholder. It proves the chain app -> engine -> parser and that the app cannot reach the parser directly.
 * Phase 1 replaces it with the real engine: handle(input), attention(now), reconcile(now).
 */
object Engine {
    private val parser = Parser()

    fun describe(text: String, now: LocalDateTime): String = parser.parse(text, now).toString()
}
