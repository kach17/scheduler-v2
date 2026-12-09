package sched.engine

import java.time.LocalDateTime
import kotlin.system.exitProcess

// Tiny dependency-free harness, as in the parser: `./gradlew :engine:checks`.
private var failures = 0
private var total = 0

private fun check(name: String, block: () -> Unit) {
    total++
    try { block(); println("ok    $name") } catch (e: Throwable) { failures++; println("FAIL  $name\n        ${e.message}") }
}

fun main() {
    val now = LocalDateTime.of(2026, 12, 7, 8, 0)
    check("engine: reaches the parser (module chain)") {
        val d = Engine.describe("remind me to call mom at 5pm", now)
        if ("AddReminder" !in d) throw AssertionError(d)
    }
    println("\n${total - failures}/$total checks passed")
    if (failures > 0) exitProcess(1)
}
