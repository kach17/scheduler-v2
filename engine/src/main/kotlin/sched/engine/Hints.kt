package sched.engine

/**
 * Every hint the app gives, from this one table (BLUEPRINT: hints): what it says, the flag that remembers it was learned,
 * and when it stops. A hint never covers a message ([Messages.hint]).
 */
enum class Hint(val words: String, val key: String, val until: String) {
    HOLD_TO_TALK(Words.HOLD_TO_TALK, "learned", "the first change made: then it is known"),
    FINISH(Words.HINT_FINISH, "hintedFinish", "said once, the first time a block that can be finished is on screen"),
    SLIDE_OFF(Words.SLIDE_OFF_TO_CANCEL, "slidOff", "on the line only after a silent second of holding the mic; never once the person has slid off"),
}
