package sched.engine

import java.time.LocalDateTime

/** Where now comes from. The engine never reads the system clock. */
fun interface Clock { fun now(): LocalDateTime }

/** Where the snapshot lives. `commit` is all or nothing, and throws when it could not write. */
interface Store {
    fun load(): Snapshot
    fun commit(c: Commit)
}
