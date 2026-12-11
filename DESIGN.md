# Design

What the code must obey. The reasoning is in the UX specification (Claude Docs). Screens are in [SCREENS.md](SCREENS.md).

## Aim
For people with ADHD. The app carries the load: time is drawn, the next thing is obvious, it assumes and says instead of asking, and nothing blames.

## Load check
A no is a defect.

| Question | Passes when |
|---|---|
| Steps to capture? | One gesture; only what is truly missing is asked |
| Choices visible? | One primary, the rest quiet |
| What must be remembered? | Nothing |
| What competes for attention? | One focus; the rest steps back |
| What happens when it goes wrong? | One calm line, one way forward |
| Same elsewhere? | Same words, place and result on every surface |

Never said anywhere: overdue, late, failed, missed, error.

## The system
**Two containers and one body. Nothing else is ever on screen.**

| Part | Owns | Grows into |
|---|---|---|
| **Top bar** | where you are, what is waiting | the month (from the title), the to-do list (from its button) |
| **Timeline** (body) | what is planned | nothing: it steps back while a container is open |
| **Dock** | everything said, and every answer | a message, a question, an answer list, the typing field, the form |

1. **Things grow from where they were asked for.** Opened from the top, they grow down from the top and lie over the day, which stays where it is. Said, typed or tapped in the day, they grow up from the dock and make room, so what they are about stays in view.
2. **One container open at a time.** The other stays at rest; the timeline steps back. What opened it closes it: a second tap on the title or the count, a tap on the day, or Back.
3. **A component shows its own state.** Busy, done, waiting and failed show in the thing that was touched.
4. **Content decides what to drop.** Each component has an order; nothing is cut off while something less important can go.
5. **Nothing moves without a cause.** Only the now-line, countdowns and progress change by themselves, once a minute.

## Moving around
One model, `Nav` (engine), for every way in and out; screens only call it. Its journeys are tables in `EngineChecks`.
1. **Closing goes back to what was there,** never further: a row's form returns to its list, the keyboard to its question.
2. **A step in a list stays in the list.** The day turns to a result only when the day is what shows it.
3. **The top bar replaces** what is open; anything else opens over what is showing.
4. **The engine owns the question.** The screen shows the engine's; closing it drops it there.
5. **The mic only where speaking is next** (the dock, a question), and pressing it never takes away what it was pressed in.
6. **Each way in lands in one place** (`Arrival`): a reminder its form, the missed list and To do the to-do list, Talk listening, the widget's lead today. None over first run; only an item's form over a form, which offers the old one back.
7. **Back after a new day or 30 minutes away,** it is today at now; a form being filled in and settings are kept.

## States
One vocabulary (`Look`), drawn once in `kit/States.kt`.

| State | Looks like |
|---|---|
| Rest | its container colour |
| Pressed | tightens, ripple, light haptic |
| Selected | solid accent |
| Changed | value in the accent |
| Just happened | one pulse |
| Needs you | warm, never red |
| Stepped back | one fade |
| Unavailable | the same fade; a press says why and offers the fix |
| Busy | the loading indicator inside the thing touched |

## Interaction
- **Touches:** tap does or opens · hold the mic to speak, slide away to cancel · tap the mic to speak until silence · asked something after you spoke, the mic listens again by itself once the question has been said, for a few seconds (a ring drains around it; silence ends it quietly; never after typing or a result, nor with a screen reader on) · hold a block to finish it (it fills as you hold) · swipe the day sideways. No other gestures.
- **Haptics:** start, tick, commit, reject. Nothing else vibrates.
- **Motion:** the theme's springs. A container grows out of what was pressed and folds back into it; when it opens, its rows come in one after another, once; a state change morphs; a refused press shakes once. Only presses bounce.
  - **Change goes the way you moved it.** A swiped day or month slides with the finger, and the title changes with it, at the halfway point, not after it settles. Tapping a later day or month slides the same way.
  - **Glides settle, never rush.** Back to now, to a block, to a day: one spring. A long way jumps close first and glides the rest.
  - **In a row, things appear sideways**: a row's neighbours make room for them.
  - **Every press looks the same**: buttons, icon buttons, rows and blocks all morph and settle.
  - **Back shows what it closes**: dragging Back shrinks it; let go and it closes. With nothing open, Back is the phone's own.
  - **The phone's animations off**: things change at once; a fill that means time still takes its time.
  - **Motion is read when drawing**: what moves every frame repaints, never rebuilds. Unchanged data is skipped, and the clock wakes on the minute.
- **Nothing is lost to the phone**: turning it, or changing its theme or text size, keeps everything where it was.
- **Nothing stale stays out**: a ring for something finished, deleted or moved later goes away by itself.
- **One way back to today**: the same Today button in the top bar and in the month, shown whenever you are away from today.
- **A fill means progress**, everywhere: a hold as it goes, a block happening now, the time left on a message's button. Nothing else fills.
- **Finding a time** (the to-do list's Later today, "later" by voice, a day with no time named, the ready answers to "When?"): never sooner than 15 minutes from now, starting on a quarter hour, with 10 minutes kept free before and after what is planned, and the whole length fitting. Nothing today fits: tomorrow, at its own time.
- **Rings:** an appointment rings at its heads-up and as it starts, never after (it has begun). A task rings "Time to start" and again until answered; a reminder rings and again until answered. A ring inside sleep hours waits for them to end, keeping its spacing. Only what can be finished has Done and Snooze.
- **Timing:** a message stays 4 s, 7 s with a button, a second more per three words past eight, plus the time to say it when spoken, stretched to the phone's accessibility "time to take action". It does not run while the app is away. The mic shows busy only after 300 ms. Tap-to-talk waits 2.5 s of silence before it ends.
- **Say each thing once.** Nothing repeats what is already on screen: a message about a result in view leaves out its time, a list about one day gives the day once, and only the status line counts down.
- **Messages:** one line, at most one button (Undo, Set up, Restore, Type it, Done), in the dock. The button's fill drains as its time runs out (4 s, or 7 s with a button), and the button goes with it. Saying or typing "undo" still takes the last change back.

## The button
One button for every labelled action (`ActionButton`), with its states in itself:

| State | Shows |
|---|---|
| Pressed | corners morph toward square, the label settles smaller, haptic (firmer for the primary) |
| Busy | the loading indicator in place of the label; the primary turns soft and takes no second press |
| Progress | the one fill, from the start edge |
| Refused | shakes once |
| In a group | round at the group's ends, tight where buttons meet |

Tones: main (the one primary), tonal, soft, warm, quiet (outlined), plain, remove. Two sizes: regular (40) in bars and rows, large (56) for a sheet's own buttons. Buttons that share a row split its width; the pressed one widens and its neighbours make room.

## Tokens
- **Theme:** Material 3 Expressive, dynamic colour, light and dark. Tests use one fixed seed.
- **Colour, by meaning:** ground · overlay (containers grown open, with a shadow) · group (blocks, rows) · accent (now-line, next, selected, the one primary) · warm (needs you) · remove (Delete only) · ink.
- **Type:** Material roles only (`Role`). The largest is a screen's or a question's own title. Emphasized for titles, the next block and large buttons; regular elsewhere. Only the next block is in large type: one happening now shows itself by its fill.
- **Space:** 4, 8, 12, 16, 24. Margin 16. Touch target 48.
- **Shapes (`Corners`):** pressed things are round · content has one radius · a grown container is square against its edge, extra-large away from it.
- **Marks:** tick = done · bell = reminder · nothing else.

## Layers
1. **Engine** decides everything.
2. **Screen models** (`Screens.kt`, `Zones.kt`, `Nav.kt`) say what each part shows and where each move goes; tested in `EngineChecks`.
3. **Kit** (`app/.../kit`) is the only place with Material, colour, shape, motion and gestures.
4. **Screens** (`app/.../ui`) draw models through the kit and decide nothing.

`tools/scan.sh` enforces 3 and 4, one Back handler, one motion, one haptic set, shapes from `Corners`, nothing drawn over the body outside the two containers, and trailing blocks on function parameters.

## Kit (closed list)
| Component | Is |
|---|---|
| Frame | top bar, timeline, dock; nothing else (the capture screen is the dock alone) |
| TopBar | title with chevron, status line, Today (when away from now), to-do button with count, settings; grows into a panel |
| Timeline, Block, NowLine | the day; a block drops its mark, then its time, and steps its title down a size, before the title is cut |
| Dock | the centred mic with the keyboard beside it and one line above (hint, words heard, or the message in a soft card with its timed button); grows into a sheet; opens into the typing field. Settings shows messages the same way |
| Rows | every row, from `RowModel`; a to-do row with its one step |
| ActionButton, ButtonRow | the one button; buttons sharing a row (a sheet's Actions, a question's Answers) |
| Tap | every tappable thing that is not a button |
| Appear, Swap | the one motion |
| CaptureFrame | the capture screen: the dock alone at the bottom edge, the home screen showing through |
| CentredScreen, Hero | a short screen as one centred group with its action at the foot (the permission screen); its one large shape |
| LayerScreen | a long screen of its own with a collapsing title (settings) |
| Dialogs, DayCell, Txt, Glyph, Empty | pickers, a month day, text, icons, the one empty line |

## Proof
`Screenshots.kt` draws SCREENS.md's states with the real screen and engine. Early on: light at normal size, plus one dark and one largest-font shot of the busiest day, and the medium widget. `-Pshots=all` draws every state in light, dark and largest font, for milestones.
