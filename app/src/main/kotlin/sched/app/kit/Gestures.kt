package sched.app.kit

/**
 * Every gesture the app takes, where it is taken, and what wins when two could (BLUEPRINT: gestures). Each handler in the code
 * names its row (`Gesture: NAME`); tools/scan.sh fails on a handler that names none, or a row no handler names.
 */
enum class Gesture(val where: String, val wins: String) {
    TAP("anything pressed: buttons, rows, blocks, the title, the count", "a hold, once the press passes 250 ms on what can be held"),
    HOLD("anything that can be finished, wherever it shows (a block, a to-do row, a row of an answer): it fills over 700 ms, then finishes", "a scroll that moved before the hold began"),
    MIC("the mic: press to listen, let go after a hold to send, tap to listen until silence, slide off to cancel", "everything: the mic keeps the finger until it lifts"),
    TAP_EMPTY("empty time on the timeline: a new block there", "a block under the finger takes the tap"),
    TAP_DAY_TO_CLOSE("the day while something is open over it: closes that", "everything on the day: nothing under it acts"),
    TAP_OUTSIDE("the capture screen around the dock: closes it", "the dock and what it grew into"),
    SWIPE_DAY("the day, sideways: the next or previous day", "a vertical scroll that started first"),
    SWIPE_MONTH("the month, sideways: the next or previous month", "a day tapped"),
    SCROLL("the timeline, a sheet's list, the top panel, a screen of its own", "a sideways swipe that started first"),
    DRAG_CLOSE("a container back toward its edge: a sheet's handle down, a panel's handle up, the capture dock down; past two touch heights a tick, and letting go closes it; short of it, it settles back", "the container's own scroll, which only its content takes"),
    SWIPE_MESSAGE("a message, sideways: past two touch heights it goes, short of it it settles back", "its button takes a tap"),
    BACK("Back from the edge: previews what is open and closes it", "every other gesture"),
    PRESS_ORIGIN("any press, passively: where it lands is where what it opens grows from", "nothing: it takes nothing from the press"),
}

/**
 * The numbers the gestures share, set once (BLUEPRINT: gestures): what counts as a hold, how long a hold takes to finish
 * something, and how far a drag goes before letting go acts. Nothing else decides these.
 */
object Feel {
    /** A press shorter than this is a tap; longer, a hold: the mic's hold-to-send and a block's hold to finish alike. */
    const val HOLD_AFTER_MS = 250L
    /** How long a hold takes to finish something, once it has begun. */
    const val FINISH_MS = 700
    /** How far, in touch heights, a drag goes before letting go acts: closing a container, swiping a message away. */
    const val DRAG_TOUCHES = 2f
    /** Holding the mic this long in silence is hesitating: the one moment the line says how to cancel. */
    const val HESITATE_MS = 1_000L
}
