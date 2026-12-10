# Screens

Each part: what it shows, its states (each a screenshot), and what it never does. Rules are in [DESIGN.md](DESIGN.md). Each thing is said once: nothing repeats what is already on screen.

## Top bar
- **Title:** the day in view with a chevron: the date on today ("Thu 10 Dec"), "Tomorrow" or the date on other days. Tap grows the month from it.
- **Status line:** the one place that says how long: "Dentist in 25 min", "Free until 17:45", "Gym, ends in 20 min", "Nothing else today". Another day: how it starts, "First: Swim at 07:00", or "Nothing planned".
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
- **Block:** title and time, no countdown. The title wraps to two lines and steps down a size before anything is cut; the mark goes first, then the time. Next is tinted, in large type; running fills as it goes (the status line says when it ends); done leaves the day; past unfinished moves to Earlier. Overlaps sit side by side.
- Tap a block: its form. Hold: finish. Tap empty time: a new block grows there and the form opens.
- Steps back while a container is open; while editing, the edited block stays in front.
- **Empty day:** the status line says it; the body stays clear.
- **States:** before · during · free · empty · another day.

## Dock
- **Rest:** the mic, large and centred (the main action, in reach of either hand), the keyboard beside it, and one centred line above: "Hold to talk" until the first add, then Undo after a change.
- **Listening:** the latest words on the line; the keyboard gives way; the mic follows the voice; slide away to cancel.
- **Busy:** the loading indicator in the mic.
- **Message:** the reply on the line, with at most one button whose fill drains. When the result is on screen it leaves out what is in view ("Added, Swim", Undo); spoken, it says everything. Then a small Undo until the next change. Results ("Added, Dentist, Thu 15:00"), failures ("I didn't catch that", Type it), hints ("Hold a block to finish it", once), and a reminder while the app is open ("Call mom, now", Done).
- **Question:** grows up with the question as the largest text in it, and up to three answers, the first the primary; mic and keyboard stay. Unclear twice: typing opens.
- **Answer:** grows up into a list ("what's on tomorrow"); a list about one day says the day once, in its title, and its rows only the time.
- **Typing:** opens into a field; send replaces the mic once there is text.
- **Form:** grows up into Title, Date, Time, More (Repeats, Heads-up, Kind, Delete). Buttons: unchanged Done · changed Cancel, Save · new Cancel, Add. A missing field is warm in place. Closed with changes: "Discarded", Restore.
- **States:** rest · listening · busy · message · question · answer · typing · form new · form changed.

## Settings
A screen of its own; its messages and Undo sit centred at its foot, as in the dock. Setup rows (only while something is not allowed) · Sleep hours · Heads-up · Ring again · Spoken replies · Save a copy · Restore a copy · "Everything stays on this phone."

## First run
A screen of its own, nothing else on it, as one centred group: the hero shape (the mic in Material's cookie), "Before you start", one line saying anything skipped can be set up later, and a card for each permission the phone has not allowed (microphone, speech pack if missing, notifications) with its icon, reason and a tonal Allow. Allow asks the phone and is busy while it does; the card turns soft accent with a tick once allowed. Start, the one primary, is at the foot and always there.

## Widget
Each thing once, in clock times (a widget cannot redraw every minute). The lead line, set apart like the next block: what is on now with its end ("Gym until 10:00"), the next thing with its time ("11:00  Dentist"), or "Nothing else today". Then the to-do count and the mic; large adds up to three things after it. No day title: a widget is always today. Small: the lead line and the mic. Tapping a part opens where it points.

## Notification
Title, time, Done, Snooze 10 min. Done turns into "Done", Undo. Phone was off: one notification listing what is in Earlier.
