# Blueprint

The whole app on one page: its parts, the rules that cut across them, the piece of code that carries each rule, the check
that keeps it true, and what does not follow yet. A part never makes its own rule; a rule changes here, for every part.
Each rule is written once, here; [SCREENS.md](SCREENS.md) says what each part shows, [DESIGN.md](DESIGN.md) how it looks,
[ARCHITECTURE.md](ARCHITECTURE.md) the engine's pipeline.

## 1. The parts

| Part | Owns | Grows into |
|---|---|---|
| **Top bar** | where you are, what is waiting | the top panel: the month (from the title), the to-do list (from its count) |
| **Timeline** | the day, every hour, one day to a page | nothing: it steps back while something is open |
| **Dock** | everything said, every answer | a sheet (a question, an answer list, the form, typing on the keyboard) |
| **Settings, first run** | a screen of their own | — |
| **Capture** | the dock alone over the home screen | as the dock |
| **Widget, notifications, shortcuts** | ways in, drawn by the phone | — |

Things grow from where they were asked for · one container open at a time · a component shows its own state · content
decides what to drop · nothing moves without a cause.

## 2. The rules

**holds** · **partial**: the owner exists, some parts still do their own · **open**: no owner yet. A check is a scan line
(`scan:`) or an engine or parser check (`check:`); `tools/blueprint.py` fails if a named check does not exist. Code cites a
rule by its name (`BLUEPRINT: messages`).

### Engine-wide

| Rule | Says | Carried by | Checks | Status |
|---|---|---|---|---|
| **meaning** | the engine decides what anything means; screens decide nothing; one matcher finds which item words mean, and of the recognizer's guesses the engine acts on the first unless it means nothing; a first guess that would add a near-duplicate of one of theirs asks; the parser's shorthand never rewrites the person's own words | `Engine.handle`, `Match`, `Vocabulary`, `Shorthand` | check: engine · check: items first · check: match · check: guesses · check: misheard · check: vocabulary | holds |
| **effects** | what the phone does is data; one runner does it, through one door | `Output`, `Runner`, `Phone` | scan: one runner · scan: one door to the phone · check: outputs | holds |
| **thread** | one writer, off the main thread; screens read finished snapshots | `Writer` | scan: one writer | holds |
| **data** | one fact, one place; what is old is let go; caches are only caches | engine tables, `Memory` | scan: every stored field is read · scan: one memory · check: lifetimes | holds |
| **words** | every word in `Words`, said once, never blaming | `Words` | check: words · scan: every word a person reads is in Words · scan: resource strings say what Words says | holds |
| **time** | wall clock, no zone; time maths in `Time.kt`, wording in `Words`; the day turns for words in the middle of the night: in the small hours "tomorrow" is the coming morning, and the result names its day | `Moment`, `minuteOfDay`, `smallHours` | check: time · check: small hours | holds |
| **setup** | what the phone must allow is one table; asked at the press, fixed from one row | `Requirement` | check: requirements | holds |
| **alerting** | a ring is the one thing that sounds: over what is on screen, the phone's sound and a vibration; it waits out sleep hours; only what can be finished has Done and Snooze; notices and the missed list arrive quietly | `Plan`, `Notifications.channels` | check: rings · check: plan · scan: only a ring sounds | holds |

### Moving around

| Rule | Says | Carried by | Checks | Status |
|---|---|---|---|---|
| **moving around** | detail below | `Nav`, `Arrival` | check: moving around · scan: moving around goes through Nav | holds |
| **question** | the engine owns the open question; the screen shows it; closing drops it | `Engine.asking`, `Input.Drop` | check: question | holds |
| **mic** | only where speaking is next (dock, question); pressing it keeps what it was pressed in | `Zones.hasMic` | check: zones | holds |

### Surfaces

| Rule | Says | Carried by | Checks | Status |
|---|---|---|---|---|
| **containers** | everything that opens keeps one contract: it grows from what opened it and returns into it; Back previews it toward its edge and closes it; a tap outside closes it; it drags back toward its edge to close (a sheet down, a panel up, the capture dock down), with a tick where letting go closes it, settling back from the finger short of it; a screen reader is told it opened | `Modifier.container`, `Edge`, `BackToClose`, `Grown` | scan: one container contract · scan: one Back rule · scan: only the two containers come over the day | holds |
| **motion** | detail below | `Appear`, `Swap`, `Slide`, `Through`, `LocalReturn`, `rememberGlide`, `resizes`, `Motion.settle`, `Motion.press` | scan: one way to appear and swap · scan: sizes change one way, unclipped and unbouncing · scan: only presses bounce · scan: motion is read when drawing | holds |
| **messages** | every reply is one Message: one card, at most one timed button, announced politely, wherever it shows; times below | `message()`, the kit's card | scan: one message · check: messages stay long enough to read and no longer | holds |
| **interruptions** | one message at a time, and the newest replaces it at once (a ring too), so none is late and Undo means the latest change; a change made where it shows (a settings row) says nothing; while a sheet is open the newest waits, alone, and its time starts when shown; the form says only its own replies and a ring; one that no longer holds (its item finished, skipped or deleted) is dropped; a ring is never lost, the phone's notification carries it too | `Messages`, `Engine.holds` | check: interruptions | holds |
| **time running out** | anything that drains (a message, Undo, the answer ring, a hold) runs on one real-time clock | `runFor`, `rememberDrain` | scan: one clock for time running out | holds |
| **presses** | every press looks, feels and sounds the same | `Tap`, `rememberPress` | scan: one press | holds |
| **gestures** | one table says what each place takes and which wins; what is a hold, how long finishing takes and how far a drag goes are set once; every drag (a container, a message, the month, the mic slid off) follows the one rule: it follows the finger, ticks at the point, acts past it and springs back short of it | `Gesture`, `Feel`, `Pull` | scan: every gesture is in the one table · scan: gesture thresholds come from Feel | holds |
| **haptics** | start, tick, commit, reject; nothing else vibrates | `rememberHaptics` | scan: one haptic vocabulary | holds |
| **hints** | each hint once, from one table, never over a message; guidance fades: anything that teaches says in the table when it stops | `Hint`, `Messages.hint` | check: hints · scan: one hint table | holds |
| **intent** | feedback in proportion to what was meant: accidental, cancelled or empty input says nothing beyond a shake; nothing heard once is silent, twice offers the keyboard; "never mind" and a "no" close the question and say nothing | `Engine.handle`, `Listening` | check: engine | holds |
| **late is dropped** | a result after its moment does not act: a recognizer's call after a cancel or a newer press, a reply after the person moved on (said, but the screen does not turn); pressing the mic stops anything being said aloud | `Voice`, `Listening`, `Screen`, `Speaker.hush` | check: interruptions | partial: the app half has no check |
| **empty and busy** | an empty place says so in one quiet line; busy shows in the thing touched, only after 300 ms | `Empty`, `BusyOr` | scan: busy shows one way | partial: empty has no check |

### Care

| Rule | Says | Carried by | Checks | Status |
|---|---|---|---|---|
| **accessibility** | every tappable thing has a label and a 48 dp target; opening tells a screen reader what opened; results are announced once | `Modifier.container`, the kit's card, `Tap` | `Accessibility` screen test (CI, holds the build back) | partial: moving focus into what opens and back to what opened it is not built; it needs a phone with TalkBack to get right |
| **surviving** | after Android closes the app: where you were, a form being filled in and typed text come back; answer lists and questions do not (they may be stale) | `Nav.saved`, `FormDraft.saved`, `Screen.saved` | check: surviving | holds |
| **away and back** | a new day, or 30 minutes away, comes back at today and now; a form and settings are kept; short switches (a message, the phone's settings) keep your place | `Nav.resume` | check: moving around | holds |
| **privacy** | nothing leaves the phone but a copy the person saves | manifest, `data_extraction_rules.xml`, `Backup` | scan: nothing leaves the phone through Android's backup · check: backup | holds |
| **threads** | the main thread draws and reacts; the engine's thread computes, stores, loads and reads files; a step that fails there is kept and answered, never fatal (ARCHITECTURE.md, Contracts) | `Writer`, `Reads`, `DebugWatch` | scan: the disk is storage's · StrictMode in debug builds | holds |
| **lifetimes** | everything held has an owner and ends with it; nothing global holds a screen; composing has no side effects (ARCHITECTURE.md, Contracts) | `Origin`, `rememberLatest`, `Changing`, `Crashes` | scan: screens compose without side effects · LeakCanary in debug builds | holds |
| **performance** | reads come from caches; the screen's data is worked out off the main thread, each piece replaced only when it differs, so a change redraws only what it changed; the days beside the one in view are prepared ahead; what moves every frame repaints, never rebuilds; cost follows what is happening, not what exists: nothing is tracked per item per frame, a place is asked for at the press and while something opens or closes; the phone measures time to the first full screen | `Derived`, `Reads`, `Origin`, `reportFullyDrawn` | check: derived · scan: motion is read when drawing · scan: places are asked for, not tracked · the `Rebuilds` screen test (CI, holds the build back) | partial: smoothness not measured in CI |

### Keeping it true

| Rule | Says | Carried by | Checks | Status |
|---|---|---|---|---|
| **layers** | engine → screen models → kit → screens, each using only the one below; only the kit touches Material, colour, shape, motion, gestures | modules, kit | scan: module boundaries · scan: screens use only the kit · scan: only the kit imports Material | holds |
| **look** | tokens, sizes, shapes, shadows and type only from the kit, read only where Compose can | `Ink`, `Space`, `Measure`, `Corners`, `Lift`, `Role`, `Look` | scan: shapes come from Corners · scan: shadows come from Lift · scan: sizes come from dimens · scan: theme tokens read only where Compose can | holds |
| **proof** | the journeys, accessibility and the rebuild budgets are checked on the real screen and hold the build back; on request ("with screenshots"), every state is drawn, and every specified motion drawn frame by frame through its change, and compared with the last run that drew them | `Journeys`, `Accessibility`, `Rebuilds`, `Screenshots`, `Motions`, `shots_diff.py` | the CI steps "Screen rules" and "Compare screenshots" | holds |
| **citations** | code cites rules by name and docs by section, and every one exists | — | scan: every rule and section cited exists · scan: every check the blueprint names exists | holds |

### Detail

**moving around.** Closing goes back to what was there, never further: a row's form to its list, the keyboard to its
question. A step in a list stays in the list; the day turns to a result only when the day shows it. The top bar replaces
what is open; anything else opens over what shows. Each way in lands in one place: a reminder its form, the missed list and
To do the to-do list, Talk listening, the widget's lead today; nothing over first run, only an item's form over a form, which
offers the old one back.

**motion.** The theme's springs, and a motion for each relation. What you press becomes what it opens (the container
transform): a block or a row turns into its form and back, wherever it is by then, a saved block at its new time; a button's
sheet or panel grows from it and folds back into it; with nothing on the screen to return into, it folds to its edge. Neighbours slide (days, months); a
screen of its own comes forward in depth and goes back the same way (settings); the same surface glides (back to now).
Change on the day shows as movement, however it was made (said, the form, Undo): a block whose time changed slides there and
its neighbours make room, a new one grows in where it lands, one that went folds away where it was; Undo plays it back. Every
way of closing runs the same reverse, Back's preview shrinks toward where it came from, and an interrupted motion turns back
from where it is. Leaving is quicker than coming and never bounces; coming back, a thing returns from where it first grew;
its rows come in one after another, once per opening. A state change morphs; a refused press shakes
once; only presses bounce: a size changes smoothly and is never clipped, so shadows and rings stay whole. Change goes the way you moved: a day or month slides with the finger, the title changing at
halfway. Glides settle, never rush: one spring; a long way jumps close first. In a row, things appear sideways. With the
phone's animations off, things change at once, but a fill that means time still takes its time.

**touches.** Tap does or opens. Hold the mic to speak, slide off to cancel; tap it to speak until silence. Asked something
after you spoke, the mic listens by itself once the question is said (a ring drains; silence ends it quietly; never after
typing or a result, nor with a screen reader on). Hold a block to finish it; it fills as you hold. A fill means progress,
and nothing else fills.

**messages.** One line, at most one button (Undo, Set up, Restore, Type it, Done). It stays 4 s, 7 s with a button, a second
more per three words past eight, plus the time to say it when spoken, stretched to the phone's "time to take action"; not
while the app is away. The button goes when its fill has drained; "undo" said or typed still works. Nothing repeats what is
on screen.

**finding a time.** Never sooner than 15 minutes from now, on a quarter hour, 10 minutes kept free around what is planned,
the whole length fitting; nothing today fits, tomorrow at its own time.

## 3. Every part against the surface rules

Engine-wide rules hold app-wide; these are the rules each part carries itself. ✓ follows · ✗ its own way · — not there.

| Part | Container | Motion | Back preview | Closes by | Messages | Focus | Survives |
|---|---|---|---|---|---|---|---|
| Top panel | ✓ top | ✓ grows from its button, swaps month ↔ to-do in place, returns from where it grew | ✓ | ✓ drag up (settles), tap the day, its button, Back | ✓ the dock under it says them | ✗ told, not moved | ✓ |
| Sheet | ✓ bottom | ✓ | ✓ | ✓ drag (settles), tap the day, Back | ✓ the form says its own, in the card above its buttons | ✗ told, not moved | ✓ the form |
| Typing | ✓ bottom | ✓ | ✓ | ✓ hiding the keyboard, tap the day, Back | ✓ | ✓ field focused | ✓ typed text |
| Settings | ✓ whole | ✓ comes and goes through | ✓ | ✓ back arrow, Back | ✓ the card | ✗ heading only | ✓ |
| First run | ✓ whole | ✓ | ✓ | ✓ Start | — | ✗ heading only | ✓ |
| Capture | ✓ bottom | ✓ grows up, folds away before the window closes | ✓ | ✓ drag down (settles), tap outside, Back | ✓ | ✗ told, not moved | — a moment |
| Dock, timeline | `Frame` | ✓ | — | — | ✓ | ✓ | ✗ scroll (opens at its start) |
| To-do rows | in the panel | ✓ once per opening | — | — | — | — | — |

## 4. The pieces

Components are made only of these; screens only of components.

| Piece | Carries | Is |
|---|---|---|
| **Look** | colour, space, size, shape, type, state | `Theme.kt`, `Text.kt`, `States.kt` |
| **Motion** | everything that moves on its own: the springs and every named motion (the catalogue below); the one real-time clock for anything that drains | `Motion.kt` |
| **Gestures** | everything that moves with the finger: the gesture table, `Feel`, the four haptics, a press and the one hold, the one drag rule, Back and its preview | `Gestures.kt` |
| **Tap** | everything tappable that is not a button, made of a press, a hold and the motion's pulse | `Press.kt` |
| **Container** | the containers rule; each keeps its own shape by its edge (bottom sheet, top panel, whole screen, over the home screen) | `Container.kt` |
| **Message** | one card, its button, its life; the line it waits in | the kit's card, `message()`, `Messages` |

**The motion catalogue** (pick from it; anything new is added here first). Only `Motion.kt` and `Gestures.kt` use the animation tools themselves.

| Meaning | Motion | Function |
|---|---|---|
| comes and goes | fades and unfolds; leaves quicker | `Appear` |
| a button opens something | it grows from what was pressed, and folds back into it | `Appear(grow)`, `Swap(grow)`, `Origin`, `marksOrigin` |
| an item becomes its detail | the block or row turns into its form, and back wherever it is by then (the framework's shared element) | `becomes`, `SharedSpace` |
| one thing replaced in place | fade and resize | `Swap` |
| next or previous in an order | slides the way it went | `Slide` |
| into a place of its own and out | depth: forward in, back out | `Through` |
| same surface, elsewhere | one glide, jumping close first | `rememberGlide`, `glide` |
| change on a list or the day | arrives, moves, folds away | `Changing`, `movesTo` |
| just happened | one pulse | `pulseOn` |
| refused | one shake | `shake` |
| a list opening | rows one after another, once | `staggerIn` |
| size in place | smooth, never clipped | `resizes` |
| a colour, a fade, a turn | settles, never snaps | `rememberTone`, `rememberFade`, `rememberTurn` |
| the voice | followed, still when animations are off | `rememberVoice` |
| time running out | drains on the real clock | `rememberDrain`, `runFor` |
| pressed | corners tighten, content settles, a shared row widens | `rememberPress`, `settles`, `rememberCorner`, `rememberWiden` |
| held to finish | fills, ticks, commits | `rememberHold` |
| dragged | follows, ticks at the point, acts or springs back | `rememberPull`, `rememberDragClose` |
| Back | previews toward where it came from | `BackToClose` |
| **Saved** | where you were, the form draft, typed text | `Nav.saved`, `FormDraft.saved`, `Screen.saved` |
| **Engine shapes** | what each part shows, where each move goes, every word and hint | `Zones`, `Nav`, `RowModel`, `FormModel`, `DayModel`, `Words`, `Hint`, `Time.kt` |

**Components, as compositions** (the closed list; nothing else is drawn):

| Component | Made of |
|---|---|
| Frame, TopBar | Look, Press, Motion (the title slides by day) |
| Top panel, Sheet, LayerScreen, CentredScreen, CaptureFrame | Container by its edge, Motion |
| Timeline, Block | Look, Press (tap, hold to finish), Timed (the hold), Motion (glide), Gestures |
| Dock, TypingSheet | Message, MicButton, GlyphButton, Container (on the capture screen, typing), Motion |
| MicButton | Press, Gestures (the mic), Timed (the answer ring), Look |
| Rows, Group, ActionButton, ButtonRow, Answers, GlyphButton | Press, Look, Motion (rows once per opening) |
| Dialogs, MonthPanel, Txt, Empty, Busy, Hero | Look, Press, Motion |

## 5. Done more than once

Nothing known. The last round merged the five containers into one contract, three message renderings into one card, four
draining clocks into one, the hand-written minute of the day into `minuteOfDay`, each hint's own flag into one table, and
`States.kt`'s 24 helpers into the pieces above. A duplicate found later goes here, with the piece it becomes.

## 6. Journeys

Each is walked on the real screen and engine in `Journeys` (CI holds the build on it), and its engine half in the journey
tables of `EngineChecks`: settle the to-do list · a question closed · a reminder rings after a change · the widget's mic ·
opening at night · Android closes the app and it comes back.

## 7. Still open

1. **accessibility**: move focus into what opens and back to what opened it, tried on a phone with TalkBack.
2. **empty**: a check that an empty place says so in one quiet line.
3. **performance**: opening and swiping measured in CI (frame times), beyond the rebuild counts.
4. **the timeline's scroll** across Android closing the app.

## 8. Adding something

A new part fills its row in 3 from the pieces in 4. A cell that no rule can fill means the rule changes here first. A new
rule is a row in 2 with its piece and its check.
