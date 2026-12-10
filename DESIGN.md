# Design

The one place the look and the rules live. The reasoning is in the UX specification (Claude Docs); this file is what the code must obey. Screens are in [SCREENS.md](SCREENS.md).

## The aim
The app is for people with ADHD. It carries the load so the person does not have to: time is drawn, the next thing is obvious, the app assumes and says instead of asking, and nothing blames.

## The load check
Every screen, state and change answers these. A no is a defect, and where it can be counted it is a test.

| Question | Passes when | Checked by |
|---|---|---|
| Steps to capture, and does it ask what it could assume? | One gesture; only what is truly missing; defaults are said, not asked | screen-model tests |
| Choices visible at once? | At most three, one primary | test: per sheet, ≤ 3 actions, exactly 1 primary |
| What must the person remember? | Nothing: every list says when there is more, nothing hides off-screen | screenshot at largest font |
| What competes for attention? | One focus; the rest steps aside or goes quiet | `Zones` table test |
| What happens when it goes wrong? | One calm line, one way forward | failure-list test |
| Does it behave the same elsewhere? | Same words, place and result on every surface | one wording file, scans |

Words never used on any surface: overdue, late, failed, missed (use "still on your list"), error.

## Layers
1. **Engine**: knows everything, decides outcomes. Unchanged by design work.
2. **Screen models** (`engine/.../Screens.kt`, plain Kotlin, beside the `Zones` table, tested in `EngineChecks`): pick what each screen shows from the engine. Screens draw a model and decide nothing.
3. **Kit** (`app/.../kit`): the only components. Screens never set colour, type, shape, padding values or click handling.
4. **Tokens**: `Theme.kt` and `res/values` (shared with the widget).

`tools/scan.sh` (run by CI and `tools/check.sh`) fails when a screen (`app/.../ui`) uses `MaterialTheme.`, `Color(`, `clickable`, `pointerInput`, the system clock, raw `Text(` or a dp literal; when Material is imported outside the kit; when Back is handled outside the shell; or when anything appears or swaps other than through `Appear` and `Swap`.

## Tokens
**Theme.** Material 3 Expressive, the phone's dynamic colours, light and dark following the phone or the Theme setting. The screen root paints Ground and keeps clear of the system bars. Screenshot tests use one fixed seed.

**Colour, by meaning only.**
| Role | Material role | Used for |
|---|---|---|
| Ground | surface | the screen |
| Overlay | surfaceContainerLow, with a shadow and the day dimmed behind | everything that comes over the screen: sheets, the dock's bar, the month, a list from a pill |
| Group | surfaceContainer | grouped rows, blocks |
| Accent | primary / primaryContainer | the now-line, the next item, the selected day, the one primary button. Nothing else |
| Warm | tertiaryContainer | still on your list, setup needed |
| Remove | error | the Delete label only |
| Ink | onSurface / onSurfaceVariant | text and quiet text |

**Type**, Material roles only: day title `headlineSmall`; next item `titleLarge` emphasized; block and row `titleMedium`; body `bodyLarge`; status and quiet lines `bodyMedium` in quiet ink; group labels `labelLarge` in quiet ink (never accent).

**Space** 4, 8, 12, 16, 24. Screen margin 16. Touch target 48. **Motion**: the theme's springs; a thing leaves the way it came; sizes and colours settle; per minute only the now-line and countdowns change.

**Shapes**: three, by what a thing is, never by its state (`Corners`).
| Kind | Shape | Things |
|---|---|---|
| Pressed | fully round | buttons, pills, the chip, the mic, the dock's bar, days, icon buttons |
| Holds content | one radius (large); rows in a group tighten where they meet | blocks, row groups, fields, the notice |
| Comes over the screen | extra-large corners away from its edge, square against it | sheets (from the bottom), the month and pill lists (from the top bar) |
A held thing tightens while pressed, whatever its kind, and a component that changes state morphs into it (see Interactions). Its resting shape is still its kind's.

**Surfaces**: two levels. Content sits on the ground (blocks, rows). Overlays come over it in the one overlay tone with a shadow, and the day dims behind them.

**Marks**: an icon means one thing everywhere. The tick means done; the bell marks a reminder (a moment, not a stretch of time); appointments and tasks carry no mark.

## States
One vocabulary for every element: the engine's `Look`. How each looks is decided once, in `kit/States.kt`, so a selected block, a selected day and a selected choice are the same thing to the eye. A new element says which of these it can be in; a new state is added here first.

| State | Look, everywhere | Examples |
|---|---|---|
| Rest | its container colour, normal text | any row, block, pill |
| Pressed | the shape tightens while held, ripple, light haptic | everything tappable (`Tap`), buttons, switches |
| Selected | solid accent, on-accent text | the block whose form is open, the slot a new item takes, the chosen day, the chosen option |
| Changed | the value in the accent | an edited form row |
| Just happened | one short pulse (grows and settles), colours unchanged | a block just added, moved or undone |
| Needs you | warm container, never red | still on your list, a missing title or time, setup |
| Stepped back | one fade | past and done blocks, past days, days outside the month |
| Behind focus | one dim | the day behind anything open over it: a sheet, a panel, the keyboard, the mic |
| Unavailable | the same fade; a press still says why and offers the fix | the mic without permission or speech |
| Busy | the loading indicator inside the thing that was touched (see Interactions) | the mic after release, a button while it works |

Colours that change settle instead of snapping. Red belongs to Delete alone.

## Behaviour
Each rule lives in one place, so a new element gets it without code of its own.

| Rule | Where it lives |
|---|---|
| Things come and go one way: fade and unfold, leave the way they came. One thing replacing another uses the same motion | `Appear`, `Swap` (scan: no other animation of appearing) |
| Back closes what is on top, one layer at a time; on the day it leaves the app | `Screen.close`, the shell's one Back handler (scan) |
| While something is open over the day, a tap on the timeline closes it and does nothing else | `Zones.tapCloses`, `Frame` (checked in `EngineChecks`) |
| Things open where they were tapped: from the top bar or a pill, a panel drops down under the bar; from the bottom or the timeline, a sheet rises from the bottom edge | `TopPanel`, `Sheet`, `Mode.Reading.fromTop` in `Zones` (checked) |
| The bottom holds one surface at a time: the dock, or a sheet in its place; typing is the dock opening into a field. A sheet that waits for an answer keeps the keyboard and the mic at its foot | `Bar`, `Dock`, `TypingBar`, `Swap`, `Zones.bottom` |
| Nothing on one screen is said twice: a sheet's heading never repeats what its rows or the top bar say | `FormModel.visible`, `SettingsModel.visible` (checked) |
| Closing a form with changes offers them back | `Screen.close` |
| Every row works the same: it shows its value and state; a tap opens its picker, toggles, expands or acts; the pick goes back through the row as one `Effect` | `RowModel`, `Picker`, `Picked`, `Effect` (engine); `Rows` (one host for every screen) |
| A sheet has one primary, by what it does, never by its words | `FormAction` |
| A change scrolls its block into view and pulses it; the chip glides today back to now | `TimelineSurface` (`focus`, `home`) |
| Where there is nothing, one quiet line | `Empty` |
| Time arithmetic (lengths across midnight, the next quarter hour) is the engine's | `gapOf`, `nextQuarter` |

## Interactions
A component shows its own state, progress and outcome on the thing that was touched, through the five beats of the UX spec (response, busy, result, undo, failure). Each kind of touch means one thing everywhere. Neighbours make room or step back when one of them acts. Every choice below names what it serves: **B** the brief's principles, **L** the load rules, **S** the UX spec's grammar and decisions.

**Two limits that come before any effect**
- *Nothing moves without a cause* (L: distraction). Motion answers a touch, a voice or a change of state. Nothing idles, breathes or loops; the only things that change by themselves are the now-line, the countdowns and the progress of what is happening, once a minute.
- *Nothing has to be discovered* (L: nothing to remember; S: recognition over recall). A gesture beyond a tap is labelled where it applies until it has been used once, and every gesture is also a named action for a screen reader.

**Touch vocabulary**
| Touch | Means | Where | Serves |
|---|---|---|---|
| Tap | do it, or open it | everywhere | B predictable |
| Hold the mic | speak; let go to send | the mic | B capture faster than forgetting; S decision 3 |
| Tap the mic | speak until silence | the mic | S decision 3 (people who cannot hold) |
| Slide away while holding | cancel; nothing is said | the mic | S add by voice |
| Hold, with progress | finish it: the quick second action on the same thing, so it does not compete with tap-to-open | a block (tasks and reminders) | B make starting and finishing easy; S decision 2 |
| Swipe sideways | turn the day | the day | S decision 10 |
No other gestures: no long-press menus, hidden swipes on items, double taps or drags. Holding is never friction: a hold exists only where one target needs two actions; anything weighty is a tap with Undo (L: Undo instead of "are you sure").

**Haptic vocabulary**: start (a hold or the mic begins), tick (progress along a hold), commit (it happened), reject (refused or cancelled). Nothing else vibrates (S rule 2: response).

**Motion vocabulary**: the theme's spring motion scheme; spatial springs for size, position and shape, effect springs for colour and fade. A thing that changes state morphs into it; a thing that opens grows out of what was tapped; a refused press shakes once (B motion explains where things come from). With the phone's reduced-motion setting everything settles at once and the state stays readable.

**Busy**: Material's loading indicator inside the thing that was touched, only when it takes noticeable time (S rule 2: busy, where the person is looking). Measurable progress is a progress bar inside that thing, still, updated as it moves (no animated waves: L nothing moves without a cause).

**Each component, ideally**
| Component | States, shown in itself | Touches | Neighbours | Serves |
|---|---|---|---|---|
| Mic | idle: round, accent, the hold label beside it until the first add · pressed: morphs, start haptic · listening: its shape follows the voice level · sliding away: turns to cancel (a cross) before the finger lifts · after release: loading indicator inside · result: springs back, commit haptic · refused or unavailable: shakes, faded while unavailable, the notice says why with Set up | hold, tap (a short press is tap-to-talk, so there is no "too short"), slide away | the dock widens to show the words and the keyboard button gives way; the day dims; chip and notice step aside; a result pulses its block | B capture; S add by voice, decisions 3, 12, 13; L failure gives one way forward |
| Dock | always there on the day, same place, never hidden or collapsed · listening · typing | keyboard opens the field in the same bar | | B predictable, capture faster than forgetting |
| Typing bar | the dock opened into a field · empty: the mic in the end slot · with text: send there, the one primary | type; send by the button or the keyboard key | the question it answers sits just above | B one primary; S one voice session |
| Block | rest · next: tinted, countdown under three hours · running: fills by its elapsed time, "ends in" · selected while its form is open · just happened: one pulse (after a change, or when it rings with the app open: Done and Snooze stay on the notification, the one place for them) · stepped back · finishing: fills as held · done: a tick morphs in, then it leaves the day | tap opens its form; hold finishes a task or reminder (labelled "Hold to finish" on the first one until used once) | the status line, the pill and the widget update with it; the notice says Done with Undo | B time visible, starting easy; S decision 2; L only the now-line and progress tick |
| Form | the title and rows; changed rows in the accent; a missing field warm in place · saving: busy inside the primary only if slow | tap a row to pick; one primary | the block it belongs to stays selected above it; on save the sheet goes, the block pulses, the notice says Saved with Undo | L one primary, nothing to remember; S add by touch |
| Question | the question; up to three answers as a connected button group, the first the primary; the mic and keyboard at its foot · unclear twice: the keyboard opens | tap an answer, or say it | the day dims; a tap on it drops the question | S rule 1 asking, decision 15; L one question at a time |
| Notice | one line, at most one button · its remaining time drains along its edge · then the small Undo row until the next change | its one button | the chip stays above it | S rule 3, decisions 1, 4; L time blindness |
| Pill | a count, warm when it waits for you · pulses when the count changes · shrinks away at zero | tap opens its list, unfolding from the top under it | | L missed shows as a count; B one focus |
| Top panel (month, a pill's list) | unfolds from the top bar, under what was tapped | tap a day or a row; a tap on the dimmed day or Back closes it | the day dims | S look elsewhere, decision 11; B motion explains |
| Date title | the day in view and the status line under it, changing only when the minute does | tap opens the month; swipe the day | | B time visible; S decision 10 |
| Chip | back to now; its arrow points the way, up or down | tap glides back | stays above the notice | S decision 4 |
| Empty time | | tap: the new item grows out of the point tapped and the form rises | | B starting easy |
| Settings row | its value; a dialog for more than three choices · switch rows toggle in place · setup row: warm, says what is wrong, waits inside while the phone answers, folds away once granted | tap | the settings button's dot goes with the last setup row | L few settings, nothing that needs no action shown |
| Restore a copy | a row; restoring is busy inside it | tap; the notice offers Undo | | L Undo instead of "are you sure" |
| First run | one step; Allow waits inside itself while the phone asks, then the next step comes in | tap Allow or Not now | | L no setup before value; S first run |
Connected button groups answer a question only. Settings and the form keep one rule for every choice: a row that shows its value (B one way to do one thing; L at most three choices visible).

**Stock and custom**: Material 3 Expressive's own part wherever one exists: the floating toolbar (dock and typing), connected button groups (questions), the loading indicator, the switch, shape morphing (`MaterialShapes`, `Morph`) for the mic and state changes, the expressive motion scheme. Custom only where none exists, each with its reason: the timeline (no stock day view), the top panel (no stock top sheet), the notice (the snackbar has no place for its draining time), the hold-to-finish fill (part of `Tap`, not a new part), the connected answers (stock buttons in a connected row with the group's spacing; this Material version's button group cannot hold a primary and quiet ones together).

## Kit (closed list)
Adding one needs a line here saying why.

| Component | It always |
|---|---|
| Tap | every tappable thing that is not a button: the shared press, haptic, state look and pulse |
| Appear, Swap | the one motion for coming, going and replacing |
| Frame | every screen: top, body, bottom area in one column; the body ends above the bottom area, so nothing covers anything. Layer screens use it too |
| TopBar | day title with a chevron (opens month), one status line, settings button with a dot while setup is needed |
| Block | mark (only a bell or a tick), title, time; height is its length. A `Look`, plus next (accent tint, countdown) and running (progress fill, "ends in"); too short for two lines, the countdown joins the title |
| NowLine | accent line and dot; moves each minute |
| Pill | a warm or quiet count with one tap target (still on your list, without a time) |
| Dock | keyboard and mic in the bar; hold label until the first add; becomes the listening bar with the words; opens into the typing field |
| Notice | one line, at most one button (Undo, Set up, Restore), 6 s or 10 s; then a small Undo row until the next change |
| Chip | back to today; above the notice, both can show |
| Sheet | rises from the bottom edge in the dock's place; handle, title (or only a spoken one), sized by content, scrolls past its room, rises with the keyboard; swipe, Back or a tap outside closes |
| TopPanel | drops from the top bar: the month, a list from a pill |
| Bar | the round container of the dock and of typing |
| Row | label, value or chevron, in a `Look`; in a Group with segmented corners. Switch row is one control. Screens draw rows only through `Rows`, from `RowModel`s |
| Buttons | one row per sheet: Cancel left, the one primary right; Delete is a quiet red text button |
| Field | one line, sentence case, marks a missing value in place |
| Dialogs | choice list, date picker, time steps (start, then end) with the dial/keyboard toggle |
| DayCell | number, selected or today look, 0–3 busy dots, past dimmed |
| Txt / Glyph / Chevron | a type role and an ink; one icon set, one size; the chevron points forward, down or up by name |
| Empty | the one line where there is nothing |

## Proof
`app/src/test/.../Screenshots.kt` renders every state in SCREENS.md with the real screen on the real engine (Robolectric), in light, dark and the largest font; CI uploads them as the `screenshots` artifact. Once a set is approved it is committed as the reference, and a difference then needs approving. Nothing reaches the owner before its screenshots have been looked at.
