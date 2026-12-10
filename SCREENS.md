# Screens

Each entry: its one job, what it shows and never shows, its states (each is a screenshot), and how it answers the load check. Rules and components are in [DESIGN.md](DESIGN.md); behaviour across parts is the UX specification's grammar and section 7.

## Day (the root)
**Job:** show where the day is and what is next. **Focus:** Day.

**Top to bottom:** TopBar · one quiet row of at most two Pills · the timeline · bottom area (chip, notice, dock).
- **Status line** under the day: "Dentist in 25 min", "Free until 17:45", "Gym, ends in 20 min", "Nothing else today". Another day: its count, "3 things".
- **Pills** (today only): "Still on your list · 2" (warm) when something needs you; "3 without a time" (quiet) for tasks with no time. Each opens a list sheet. Nothing else ever sits here.
- **Timeline:** 1.5 dp per minute, waking hours only (sleep hours are not drawn). Hour labels in quiet ink, one line, no grid lines. Today opens at the now-line. Done items disappear; anything past and not done leaves the timeline and is counted in the warm pill. The next item is the Block's next state; one running is the running state. Overlaps sit side by side. Swiping turns the day; the title follows the day in view.

**Never:** a list of items above the timeline, a second accent, seconds, a message in the top bar.

**States:** before an event (the first block that can be finished says "Hold to finish") · during one · free gap · empty day (the status line says "Nothing else today"; no second line; hold label in the dock) · another day (chip) · scrolled away on today (chip) · listening (timeline dims, title stays) · a notice and the chip together. A reminder that rings while the app is open pulses its block; the notification keeps Done and Snooze.

**Load:** one primary (the mic); time and next are read without a tap; needs-you is a count, not a list.

## Listening
**Focus:** Listening. The dock shows the words as they come; the mic's shape follows the voice; notice and chip step aside; the timeline dims. Slide away and the mic turns to a cross: letting go cancels, silently. After release: the loading indicator inside the mic. Nothing heard: notice "I didn't catch that" with Type it, and the mic shakes. **States:** listening · busy after release.

## Question
**Focus:** Asking. A sheet in the dock's place: the question as its title, up to three answers as one connected group (the first the primary; the pressed one grows), and the keyboard and the mic at its foot. Unclear twice: the keyboard opens with the question. Back or swipe drops it. **States:** a missing detail · which one (up to three, then "say the name") · clash · duplicate · no free time.

## List
**Focus:** Reading. It opens where it was asked for: from a pill, a panel drops down under the top bar; as an answer to something said or typed, a sheet rises from the bottom in the dock's place, with the keyboard and the mic at its foot. Title, then rows with title and time; scrolls after three and a half rows. **States:** still on your list · without a time · an answer to "what's on tomorrow" · empty ("Nothing planned"). Each row opens its form, where Done, a new time or Delete settles it: the same form as everywhere, no second set of choices.

## Form (add and change)
**Focus:** Editing. Rises from the bottom in the dock's place; the timeline dims and the item stays visible above it, selected. No heading: the Date row says the day (a screen reader is told it).
- One group: **Title**, **Date** ("Today"), **Time** ("17:45 – 18:30", start then end; "Any time" for a task), **More**.
- **More** opens in place, in the same sheet: Repeats, Heads-up, Kind (the app's guess, changeable), Delete. Nothing else.
- **Buttons:** unchanged item: Done (primary). Changed: Cancel, Save. New: Cancel, Add.
- Defaults are said, not asked: a tap on empty time fills the time and a length of 30 min; the kind follows the words.
- Closed with changes any way but a button: notice "Discarded" with Restore.

**States:** new from a tapped slot · existing, unchanged · changed (changed rows show the accent) · More open · title missing (marked in place) · largest font with keyboard up (Save visible).

**Load:** four rows and one primary; no chip walls; nothing below the fold without a scroll cue.

## Typing
**Focus:** Editing. The dock opens into a field, in the same bar: no box of its own, the send button the one primary once there is text. Answers an open question when there is one; the question sits just above.

## Month
**Focus:** Choosing a day. Drops down under the top bar over the dimmed timeline, like every panel opened from the top; the dock stays below.
- Header: ‹ month › and Today (only when not on today). Weekday letters on the same grid as the days.
- Days: selected (accent), today (outline), past dimmed, 0–3 busy dots. Swipe turns the month.
- A day closes it and turns to that day; Today closes it at the now-line; Back or a tap outside closes it, nothing moves.

## Settings
**Job:** change how the app plans. Rarely visited. Collapsing top bar. Each row shows its value and opens a dialog.
1. **Setup** (only while something is not allowed): each row says what is wrong, one tap to the fix. Hidden when all work.
2. **Sleep hours** "23:00 – 07:00": nothing is planned and nothing rings inside it. (Replaces day start, day end and quiet hours.)
3. **Heads-up** "15 min before": the default lead; one item can still say its own.
4. **Ring again** switch: an unanswered reminder rings up to three more times, 10 min apart. Snooze is always 10 min.
5. **Spoken replies** switch: after a spoken command.
6. **Theme** System / Light / Dark.
7. **Your data:** Save a copy, Restore a copy (rows with chevrons).
8. Footer: "Everything stays on this phone."

**Load:** five settings and two actions, each one row; no chips; nothing listed that needs no action.

## First run
One step per missing permission, reason first: microphone, speech pack (only if missing), notifications. Not now or Allow; declining never blocks. Exact alarms come from the install-time permission (decision 7).

## Widget
**Job:** the day at a glance and the fastest way to say something, without opening the app. Same tokens, words, shapes and marks as the app.
- The day word, then the status line in clock times ("Dentist at 11:00", "Gym until 10:00", "Free until 17:00"): the phone does not let a widget redraw every minute, and the system's own countdown ticks in seconds, which the load rules forbid.
- The next two items, the next one set apart like the next block. Tapping one opens its form.
- The warm pill when something is still on your list; tapping it opens that list.
- The mic: round, filled, accent. Tapping it opens the app straight into listening.
- Sizes: small (the status line and the mic), medium (plus the next item), large (plus the second and the pill), chosen by the launcher's size.
- **States** (each a screenshot, `WidgetShots`): before something, during something, nothing planned, something still on your list; each size; light and dark.

## Notification
Title, time, Done, Snooze 10 min. Tap opens the item's form. Done becomes "Done" with Undo for 10 s. Phone was off: one notification listing what is still on your list.

## In the engine
`DayModel`, `FormModel` and `SettingsModel` (`Screens.kt`); Sleep hours in place of day and quiet hours; Ring again as a switch; snooze fixed at 10 min; Spoken replies and Theme; "still on your list" counted as one number.
