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
| Raised | surfaceContainerLow | sheets, the dock |
| Group | surfaceContainer | grouped rows, blocks |
| Accent | primary / primaryContainer | the now-line, the next item, the selected day, the one primary button. Nothing else |
| Warm | tertiaryContainer | still on your list, setup needed |
| Remove | error | the Delete label only |
| Ink | onSurface / onSurfaceVariant | text and quiet text |

**Type**, Material roles only: day title `headlineSmall`; next item `titleLarge` emphasized; block and row `titleMedium`; body `bodyLarge`; status and quiet lines `bodyMedium` in quiet ink; group labels `labelLarge` in quiet ink (never accent).

**Space** 4, 8, 12, 16, 24. Screen margin 16. Touch target 48. **Shape**: blocks large, sheets extra-large top corners, grouped rows segmented by position, buttons fully round. **Motion**: the theme's springs; a thing leaves the way it came; sizes and colours settle; per minute only the now-line and countdowns change.

## States
One vocabulary for every element: the engine's `Look`. How each looks is decided once, in `kit/States.kt`, so a selected block, a selected day and a selected choice are the same thing to the eye. A new element says which of these it can be in; a new state is added here first.

| State | Look, everywhere | Examples |
|---|---|---|
| Rest | its container colour, normal text | any row, block, pill |
| Pressed | the shape tightens while held, ripple, light haptic | everything tappable (`Tap`), buttons, switches |
| Selected | solid accent, on-accent text, rounder | the block whose form is open, the slot a new item takes, the chosen day, the chosen option |
| Changed | the value in the accent | an edited form row |
| Just happened | one short pulse (grows and settles), colours unchanged | a block just added, moved or undone |
| Needs you | warm container, never red | still on your list, a missing title or time, setup |
| Stepped back | one fade | past and done blocks, past days, days outside the month |
| Behind focus | one dim | the timeline while the form or the mic has the focus |
| Unavailable | the same fade; a press still says why and offers the fix | the mic without permission or speech |
| Busy | one indicator where the person is looking | not used yet |

Colours that change settle instead of snapping. Red belongs to Delete alone.

## Behaviour
Each rule lives in one place, so a new element gets it without code of its own.

| Rule | Where it lives |
|---|---|
| Things come and go one way: fade and unfold, leave the way they came. One thing replacing another uses the same motion | `Appear`, `Swap` (scan: no other animation of appearing) |
| Back closes what is on top, one layer at a time; on the day it leaves the app | `Screen.close`, the shell's one Back handler (scan) |
| While something is open over the day, a tap on the timeline closes it and does nothing else | `Zones.tapCloses`, `Frame` (checked in `EngineChecks`) |
| Closing a form with changes offers them back | `Screen.close` |
| Every row works the same: it shows its value and state; a tap opens its picker, toggles, expands or acts; the pick goes back through the row as one `Effect` | `RowModel`, `Picker`, `Picked`, `Effect` (engine); `Rows` (one host for every screen) |
| A sheet has one primary, by what it does, never by its words | `FormAction` |
| A change scrolls its block into view and pulses it; the chip glides today back to now | `TimelineSurface` (`focus`, `home`) |
| Where there is nothing, one quiet line | `Empty` |
| Time arithmetic (lengths across midnight, the next quarter hour) is the engine's | `gapOf`, `nextQuarter` |

## Kit (closed list)
Adding one needs a line here saying why.

| Component | It always |
|---|---|
| Tap | every tappable thing that is not a button: the shared press, haptic, state look and pulse |
| Appear, Swap | the one motion for coming, going and replacing |
| Frame | every screen: top, body, bottom area in one column; the body ends above the bottom area, so nothing covers anything. Layer screens use it too |
| TopBar | day title with a chevron (opens month), one status line, settings button with a dot while setup is needed |
| Block | glyph, title, time; height is its length. States: normal, next (accent tint, countdown), running (progress fill, "ends in"), open (solid accent), new (ghost) |
| NowLine | accent line and dot; moves each minute |
| Pill | a warm or quiet count with one tap target (still on your list, without a time) |
| Dock | keyboard and mic; hold label until the first add; becomes the listening bar with the words |
| Notice | one line, at most one button (Undo, Set up, Restore), 6 s or 10 s; then a small Undo row until the next change |
| Chip | back to today; above the notice, both can show |
| Sheet | handle, title, sized by content, scrolls past its room, rises with the keyboard; swipe, Back or a tap outside closes |
| Row | label, value or chevron, in a `Look`; in a Group with segmented corners. Switch row is one control. Screens draw rows only through `Rows`, from `RowModel`s |
| Buttons | one row per sheet: Cancel left, the one primary right; Delete is a quiet red text button |
| Field | one line, sentence case, marks a missing value in place |
| Dialogs | choice list, date picker, time steps (start, then end) with the dial/keyboard toggle |
| DayCell | number, selected or today look, 0–3 busy dots, past dimmed |
| Txt / Glyph / Chevron | a type role and an ink; one icon set, one size; the chevron points forward, down or up by name |
| Empty | the one line where there is nothing |

## Proof
`app/src/test/.../Screenshots.kt` renders every state in SCREENS.md with the real screen on the real engine (Robolectric), in light, dark and the largest font; CI uploads them as the `screenshots` artifact. Once a set is approved it is committed as the reference, and a difference then needs approving. Nothing reaches the owner before its screenshots have been looked at.
