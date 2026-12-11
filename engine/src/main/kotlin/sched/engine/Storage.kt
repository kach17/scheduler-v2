package sched.engine


/**
 * The tables a database must provide, as plain operations on rows of named values. The app implements it with SQLite;
 * everything about what is stored, and how, stays here where it can be checked on the JVM.
 */
interface Tables {
    fun rows(table: String): List<Map<String, Any?>>
    /** Runs `block` as one transaction: all of it is written, or none. */
    fun write(block: Writer.() -> Unit)

    interface Writer {
        /** Insert, or replace the row with the same key. */
        fun put(table: String, row: Map<String, Any?>)
        /** Delete every row matching all of `where`. */
        fun delete(table: String, where: Map<String, Any?>)
    }
}

/** The database's shape. A new column is optional and added with a version bump and a migration line. */
object Schema {
    const val VERSION = 3

    class Column(val name: String, val type: String, val key: Boolean = false)

    class Table(val name: String, vararg cols: Column) {
        val columns = cols.toList()
        val keys = columns.filter { it.key }.map { it.name }
        fun createSql() = "CREATE TABLE IF NOT EXISTS $name (" +
            columns.joinToString(", ") { "${it.name} ${it.type}" + if (it.key) " NOT NULL" else "" } +
            ", PRIMARY KEY (${keys.joinToString(", ")}))"
    }

    private fun int(name: String, key: Boolean = false) = Column(name, "INTEGER", key)
    private fun text(name: String, key: Boolean = false) = Column(name, "TEXT", key)

    val ITEMS = Table("items", int("id", true), text("kind"), text("title"), int("start"), int("minutes"), int("deadline"),
        text("repeat"), int("remind_before"), int("done"), int("moves"))
    val ONE_OFFS = Table("one_offs", int("item", true), int("at", true), int("done"), int("skipped"), int("moved_to"))
    val SETTINGS = Table("settings", text("name", true), text("value"))
    val UNDO = Table("undo", int("token", true), int("idx", true), text("before"), text("after"))
    val META = Table("meta", text("name", true), text("value"))
    val ALL = listOf(ITEMS, ONE_OFFS, SETTINGS, UNDO, META)
}

/** Rows to columns and back. The stored row is the model: no other mapping exists. */
object Rows {
    fun table(row: Row): Schema.Table = when (row) {
        is Item -> Schema.ITEMS
        is OneOff -> Schema.ONE_OFFS
        is SettingRow -> Schema.SETTINGS
    }

    fun columns(row: Row): Map<String, Any?> = when (row) {
        is Item -> mapOf("id" to row.id, "kind" to row.kind.code, "title" to row.title, "start" to row.start?.minutes?.toLong(),
            "minutes" to row.minutes?.toLong(), "deadline" to row.deadline?.minutes?.toLong(),
            "repeat" to row.repeat?.text, "remind_before" to row.remindBefore?.toLong(), "done" to row.done?.minutes?.toLong(),
            "moves" to row.moves.toLong())
        is OneOff -> mapOf("item" to row.item, "at" to row.at.minutes.toLong(), "done" to row.done?.minutes?.toLong(),
            "skipped" to if (row.skipped) 1L else 0L, "moved_to" to row.movedTo?.minutes?.toLong())
        is SettingRow -> mapOf("name" to row.name, "value" to row.value)
    }

    fun key(row: Row): Map<String, Any?> = columns(row).filterKeys { it in table(row).keys }

    fun item(m: Map<String, Any?>) = Item(
        long(m, "id")!!, Kind.of(m["kind"] as String), m["title"] as String, moment(m, "start"), long(m, "minutes")?.toInt(),
        moment(m, "deadline"), (m["repeat"] as String?)?.let { Repeat.parse(it) },
        long(m, "remind_before")?.toInt(), moment(m, "done"), long(m, "moves")?.toInt() ?: 0,
    )
    fun oneOff(m: Map<String, Any?>) = OneOff(long(m, "item")!!, moment(m, "at")!!, moment(m, "done"), long(m, "skipped") == 1L, moment(m, "moved_to"))
    fun setting(m: Map<String, Any?>) = SettingRow(m["name"] as String, m["value"] as String)

    fun read(table: Schema.Table, m: Map<String, Any?>): Row = when (table) {
        Schema.ITEMS -> item(m)
        Schema.ONE_OFFS -> oneOff(m)
        Schema.SETTINGS -> setting(m)
        else -> error("no rows in ${table.name}")
    }

    /** One row as one line of text, for the Undo table. Control characters never occur in what people type, so they separate. */
    fun encode(row: Row?): String? = row?.let { r ->
        table(r).name + FIELD + columns(r).entries.joinToString(FIELD) { (k, v) ->
            k + VALUE + when (v) { null -> NULL; else -> v.toString().replace(Regex("[\u0000-\u001f]"), " ") }
        }
    }

    fun decode(text: String?): Row? = text?.let { t ->
        val parts = t.split(FIELD)
        val table = Schema.ALL.first { it.name == parts[0] }
        // A field this version does not know (from an older or newer one) is left out, so the row still reads.
        val m = parts.drop(1).mapNotNull { p ->
            val (k, v) = p.split(VALUE, limit = 2)
            val type = table.columns.firstOrNull { it.name == k }?.type ?: return@mapNotNull null
            k to if (v == NULL) null else if (type == "INTEGER") v.toLong() else v
        }.toMap()
        read(table, m)
    }

    private fun long(m: Map<String, Any?>, k: String) = (m[k] as Number?)?.toLong()
    private fun moment(m: Map<String, Any?>, k: String) = long(m, k)?.let { Moment(it.toInt()) }
    private const val FIELD = "\u001e"
    private const val VALUE = "\u001f"
    private const val NULL = "\u0000"
}

/**
 * Everything stored, as one text file the person keeps: one row per line, in the Undo table's text form, under a header with
 * its version. A file of this version or any earlier one opens; a field it does not know is ignored, so a file always opens
 * in a newer app. Bump [VERSION] when what a file holds changes.
 */
object Backup {
    private const val NAME = "scheduler-backup"
    private const val VERSION = 2

    fun write(s: Snapshot): String =
        (listOf("$NAME $VERSION") + (s.items.values + s.oneOffs.values + s.settingRows.values).map { Rows.encode(it)!! }).joinToString("\n")

    /** The rows of a saved file, or null when it is not one, is from a newer app, or is damaged: then nothing is imported. */
    fun read(text: String): List<Row>? {
        val lines = text.lines().filter { it.isNotEmpty() }
        val version = lines.firstOrNull()?.takeIf { it.startsWith("$NAME ") }?.removePrefix("$NAME ")?.toIntOrNull() ?: return null
        if (version > VERSION) return null
        return try { lines.drop(1).map { Rows.decode(it)!! } } catch (e: RuntimeException) { null }
    }
}

/**
 * The store over [Tables]. It keeps the snapshot it last wrote, so a commit writes only what changed: the changed rows,
 * the Undo entry pushed or popped, the entries pruned from the ring, and the sequence number.
 * A row that cannot be read (damaged, or from a newer version) is left out and counted in [unreadable], so one bad row
 * never stops the app from opening.
 */
class TableStore(private val db: Tables) : Store {
    private var current = Snapshot()
    override var unreadable = 0
        private set

    override fun load(): Snapshot {
        unreadable = 0
        fun <T> readAll(t: Schema.Table, read: (Map<String, Any?>) -> T) = db.rows(t.name).mapNotNull {
            try { read(it) } catch (e: RuntimeException) { unreadable++; null }
        }
        val items = readAll(Schema.ITEMS, Rows::item).associateBy { it.id }
        val ones = readAll(Schema.ONE_OFFS, Rows::oneOff).associateBy { it.key }
        val settings = readAll(Schema.SETTINGS, Rows::setting).associateBy { it.name }
        val undo = db.rows(Schema.UNDO.name).groupBy { (it["token"] as Number).toLong() }.mapNotNull { (token, rows) ->
            try {
                val sorted = rows.sortedBy { (it["idx"] as Number).toLong() }
                UndoEntry(token, sorted.map { Change(Rows.decode(it["before"] as String?), Rows.decode(it["after"] as String?)) })
            } catch (e: RuntimeException) { unreadable++; null }
        }.sortedBy { it.token }.takeLast(UNDO_DEPTH)
        val seq = db.rows(Schema.META.name).firstOrNull { it["name"] == SEQ }?.get("value")?.toString()?.toLongOrNull() ?: 0
        current = Snapshot(items, ones, undo, settings, maxOf(seq, items.keys.maxOrNull() ?: 0, undo.lastOrNull()?.token ?: 0))
        return current
    }

    override fun commit(c: Commit) {
        val next = current.apply(c)
        db.write {
            for (ch in c.changes) {
                val after = ch.after
                if (after == null) delete(Rows.table(ch.before!!).name, Rows.key(ch.before)) else put(Rows.table(after).name, Rows.columns(after))
            }
            val kept = next.undo.map { it.token }.toSet()
            for (gone in current.undo.filter { it.token !in kept }) delete(Schema.UNDO.name, mapOf("token" to gone.token))
            for (e in next.undo.filter { it.token !in current.undo.map { u -> u.token } }) e.changes.forEachIndexed { i, ch ->
                put(Schema.UNDO.name, mapOf("token" to e.token, "idx" to i.toLong(), "before" to Rows.encode(ch.before), "after" to Rows.encode(ch.after)))
            }
            if (next.seq != current.seq) put(Schema.META.name, mapOf("name" to SEQ, "value" to next.seq.toString()))
        }
        current = next
    }

    private companion object { const val SEQ = "seq" }
}
