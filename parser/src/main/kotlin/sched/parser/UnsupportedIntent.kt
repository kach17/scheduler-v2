package sched.parser

/**
 * Commands the app does not do yet. Said out loud they must come back as "didn't understand" (and be logged), not become a task
 * titled "Snooze that": the capture bar keeps everything said, so a wrong guess would pile up junk.
 * Add a verb here only when it can never be the start of a real task.
 */
internal val UnsupportedIntent = Intent("unsupported", { UNSUPPORTED.containsMatchIn(it.t) }) { Command.Unknown(it.text) }

private val UNSUPPORTED = Regex(
    """^(?:rename\b.+\bto\b|(?:extend|shorten|lengthen)\b|(?:set|start)(?: me)? (?:a |an )?timer\b|timer for\b|stop\b.+\bseries$)""",
)

/**
 * A correction with nothing just made to correct ("actually Thursday"): a change to the item in focus, if there is one. It
 * never becomes a task titled "No".
 */
internal val OrphanCorrectionIntent = Intent("correction", { Correction.moment(it.text, it.now) != null }) { u ->
    Command.Open(null, Said(emptyList(), Status.CHANGE, strong = false, asks = false, at = Correction.moment(u.text, u.now)!!))
}
