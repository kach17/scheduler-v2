package sched.engine

/** [Tables] in memory, for the checks and the screenshot tests: it behaves as a database would, including a write that fails halfway. */
class MemoryTables : Tables {
    private val data = HashMap<String, MutableList<Map<String, Any?>>>()
    /** Fails the next write after this many operations (0: at once); null never fails. One failure, then it writes again. */
    var failAfter: Int? = null

    override fun rows(table: String): List<Map<String, Any?>> = data[table].orEmpty().toList()

    override fun write(block: Tables.Writer.() -> Unit) {
        val copy = data.mapValuesTo(HashMap()) { it.value.toMutableList() }
        var ops = 0
        val w = object : Tables.Writer {
            fun step() { if (failAfter != null && ++ops > failAfter!!) { failAfter = null; throw IllegalStateException("write failed") } }
            override fun put(table: String, row: Map<String, Any?>) {
                step()
                val keys = Schema.ALL.first { it.name == table }.keys
                val rows = copy.getOrPut(table) { ArrayList() }
                rows.removeAll { r -> keys.all { r[it] == row[it] } }
                rows += row
            }
            override fun delete(table: String, where: Map<String, Any?>) {
                step()
                copy[table]?.removeAll { r -> where.all { (k, v) -> r[k] == v } }
            }
        }
        w.block()
        data.clear(); data.putAll(copy)
    }

    /** Breaks one stored value, to check that loading survives it. */
    fun corrupt(table: String, column: String, value: Any?) {
        val rows = data[table] ?: return
        rows[0] = rows[0] + (column to value)
    }
}
