# Screens

Each part: what it shows, its states (each a screenshot), and what it never does. Rules are in [DESIGN.md](DESIGN.md).

## Top bar
- **Title:** the day in view with a chevron; tap grows the month from it.
- **Status line:** "Dentist in 25 min", "Free until 17:45", "Gym, ends in 20 min", "Nothing else today". Another day: "3 things".
- **Today:** appears when on another day or scrolled away from now; takes you back to now.
- **To do:** a list icon with a count of things with no time now. Neutral; warm only while something from earlier needs a decision. Tap grows the list from it:
  - **Earlier:** timed things that passed unfinished, "Call mom, was 09:00", with one step: Later today.
  - **Anytime:** tasks with no time.
  - A row opens its form. Empty: the button is hidden.
- **Settings:** with a dot while something needs setting up.
- **States:** rest · away (Today shown) · to-do warm · list open · month open.
- **Never:** a message, a second row.

## Timeline
- Waking hours only, 1.5 dp per minute, hour labels in quiet ink, a gap above the first hour. Today opens at now.
- **Now-line** behind the blocks, its dot in front.
- **Block:** the title wraps to two lines before anything is cut; the mark goes first, then the countdown, then the time. Next is tinted with its countdown; running fills as it goes (the status line says when it ends); done leaves the day; past unfinished moves to Earlier. Overlaps sit side by side.
- Tap a block: its form. Hold: finish. Tap empty time: a new block grows there and the form opens.
- Steps back while a container is open; while editing, the edited block stays in front.
- **Empty day:** the status line says it; the body stays clear.
- **States:** before · during · free · empty · another day.

## Dock
- **Rest:** keyboard and mic; "Hold to talk" until the first add.
- **Listening:** the latest words on one line; the mic follows the voice; slide away to cancel.
- **Busy:** the loading indicator in the mic.
- **Message:** the reply, with at most one button whose outline drains. Then a small Undo until the next change. Results ("Added, Dentist, Thu 15:00"), failures ("I didn't catch that", Type it), hints ("Hold a block to finish it", once), and a reminder while the app is open ("Call mom, now", Done).
- **Question:** grows up with the question and up to three answers, the first the primary; mic and keyboard stay. Unclear twice: typing opens.
- **Answer:** grows up into a list ("what's on tomorrow").
- **Typing:** opens into a field; send replaces the mic once there is text.
- **Form:** grows up into Title, Date, Time, More (Repeats, Heads-up, Kind, Delete). Buttons: unchanged Done · changed Cancel, Save · new Cancel, Add. A missing field is warm in place. Closed with changes: "Discarded", Restore.
- **States:** rest · listening · busy · message · question · answer · typing · form new · form changed.

## Settings
A screen of its own; its messages and Undo use the dock's bar at its foot. Setup rows (only while something is not allowed) · Sleep hours · Heads-up · Ring again · Spoken replies · Theme · Save a copy · Restore a copy · "Everything stays on this phone."

## First run
One screen, "Before you start": a row for each permission the phone has not allowed (microphone, speech pack if missing, notifications), each with its icon and reason. A tap asks the phone; the row is busy while it does and shows a tick once allowed. Start is always there and nothing is required: what is skipped is offered again where it is needed and in Settings.

## Widget
The top bar and the next items, in clock times (a widget cannot redraw every minute): title, status, to-do count, mic. Medium adds the next item, large the one after. Small: status and mic. Tapping a part opens where it points.

## Notification
Title, time, Done, Snooze 10 min. Done turns into "Done", Undo. Phone was off: one notification listing what is in Earlier.
