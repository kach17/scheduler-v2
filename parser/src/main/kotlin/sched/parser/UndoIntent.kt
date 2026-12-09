package sched.parser

/** "undo", "undo that", "take that back". First in the list, so it never becomes a task titled "Undo". */
internal val UndoIntent = Intent("undo", { UNDO.matches(it.t) }) { Command.Undo }

private val UNDO = Regex("""^(?:undo(?: (?:that|it|the last one))?|take (?:that|it) back)$""")
