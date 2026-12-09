package sched.engine

import java.io.IOException
import java.time.LocalDateTime

/** Where now comes from. The engine never reads the system clock. */
fun interface Clock { fun now(): LocalDateTime }

/** Where the snapshot lives. `commit` is all or nothing, and throws when it could not write. */
interface Store {
    fun load(): Snapshot
    fun commit(c: Commit)
}

/** A store held in memory: for checks, and for the app until the SQLite store arrives in phase 3. */
class MemoryStore(private var snapshot: Snapshot = Snapshot()) : Store {
    /** Makes the next commit fail, to check that a failed write changes nothing. */
    var failNext = false

    override fun load() = snapshot
    override fun commit(c: Commit) {
        if (failNext) { failNext = false; throw IOException("write failed") }
        snapshot = snapshot.apply(c)
    }
}
