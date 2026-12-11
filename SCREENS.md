# Screens

Each part: what it shows, its states (each a screenshot), and what it never does. How the parts behave together is in [BLUEPRINT.md](BLUEPRINT.md); how they look, in [DESIGN.md](DESIGN.md). Each thing is said once: nothing repeats what is already on screen.

## Top bar
- **Title:** the day in view with a chevron: the date on today ("Thu 10 Dec"), "Tomorrow" or the date on other days. Tap opens the month over the day (the chevron turns up); tap again closes it. The title and status slide the way the day changed, as a swipe passes halfway.
- **Status line:** the one place that says how long: "Dentist in 25 min", "Free until 17:45", "Gym, ends in 20 min", "Nothing else today". Another day: how it starts, "First: Swim at 07:00", or "Nothing planned".
- **Today:** appears sideways when on another day or scrolled away from now; glides back to now.
- **Month** (over the day, under the bar): previous, the month, next; today a tonal disc, the day in view the accent; and the same Today whenever the month or the day is not today's. Months slide the way they were turned.
- **To do:** a list icon with a count of things with no time now. Neutral; warm only while something from earlier needs a decision. Tap opens the list over the day; tap again closes it:
  - **Earlier:** a step keeps the list open and the day where it is. Timed things that passed unfinished, "Call mom, was 09:00", with one step: Later today (by the placement rule), or Tomorrow when today is full. After three moves the step is Decide: "Moved 3 times. Tomorrow, or let it go?". Three or more in Earlier: one more step, Move all to tomorrow, with one Undo.
  - **Anytime:** tasks with no time.
  - A row opens its form; holding it finishes it, as holding a block does. Empty: the button is hidden.
  - Its handle at the foot drags it back up; so does the month's.
- **Settings:** with a dot while something needs setting up.
- **States:** rest · away (Today shown) · to-do warm · list open · month open.
- **Never:** a message, a second row.

## Timeline
- Every hour to midnight, 1.5 dp per minute, hour labels in quiet ink, a gap above the first hour. Sleep hours are a quiet band, never hidden: what is planned there sits where it is, and empty time there can be tapped (only automatic placement keeps out). Another day opens at waking, or earlier if something is planned; today starts at the hour now is in and opens at now.
- **The end of the day:** every day ends at 00:00 with a row for the next day and its first thing ("Tomorrow · First: Swim at 07:00"); a tap turns to it, as a swipe does. Days stay one to a page.
- **Now-line** behind the blocks, its dot in front.
- **Block:** title and time, no countdown. The title wraps to two lines and steps down a size before anything is cut; the mark goes first, then the time. Next is tinted, in large type; running fills as it goes (the status line says when it ends); done leaves the day; past unfinished moves to Earlier. Overlaps sit side by side.
- Tap a block: its form. Hold: finish. Tap empty time: a new block grows there and the form opens.
- Steps back while a container is open; while editing, the edited block stays in front.
- **Empty day:** the status line says it; the body stays clear.
- **States:** before · during · free · empty · another day · night.

## Dock
- **Rest:** floating over the foot of the day: the toolbar with the keyboard, and the mic beside it as the main action, saying "Hold to talk" until the first add. One line above them.
- **Listening:** the latest words on the line, large, with the foot of the day faded behind them; the toolbar folds into the mic, which turns into the cookie and follows the voice. Held a silent second, the line says "Slide off to cancel", until the person has slid off once. Sliding off, the shape stretches toward the finger like rubber. Sliding off, the mic follows the finger on an elastic and steps back (it fades, its shape settles); at the point a tick, its icon turns to ✕ and the line says "Let go to cancel"; sliding back brings the words back. Let go there, it springs back. Hands-free (after a tap), Back cancels.
- **Busy:** the loading indicator in the mic.
- **Message:** the reply in a tonal card on the line, with at most one button whose fill drains. When the result is on screen it leaves out what is in view ("Added, Swim", Undo); spoken, it says everything. The button goes when its fill has drained; "undo" by voice or keyboard still works. Read, it can be swiped away sideways. Results ("Added, Dentist, Thu 15:00"), failures ("I didn't catch that", Type it, only when nothing was heard twice in a row; once is a brush and passes with a shake), hints ("Hold a block to finish it", once), a ring while the app is open ("Call mom, now", Done when it can be finished), and the last free time taken ("Added, Walk, today is now full"). One at a time: the newest replaces what is on show, a ring too. A change made where you can see it (a settings row) says nothing. Undo stays five seconds once said.
- **Question:** grows up with the question as the largest text in it, and up to three answers, the first the primary; the toolbar and mic stay at its foot, as in the dock. Closed, it is dropped: the next sentence is new. "When?" has ready answers: free times that fit ("Today 11:15", "Today 18:00", "Tomorrow 09:00"; for a named day, its morning, afternoon and evening). Answers sit side by side while each fits whole, otherwise one under another. Unclear twice: typing opens. Asked after you spoke, the mic listens again by itself once the question has been said: the start haptic, and a ring around it draining over a few seconds. Say the answer or tap one; silence ends it quietly and the question stays. The same on the capture screen.
- **About an item:** what is said about something on the list changes it, whatever the words: "took my pills", "dentist cancelled", "no gym today", "pills later", "gym at 7 instead". "Did I take my pills?" answers ("Not yet: Take pills, Today 09:00"). A report that names nothing on the list adds nothing ("Couldn't find the report"). An item named with more words asks once: "A new one, or move Gym?" [Add new, Move Gym]. "Done" or "later" alone means what just rang or is on now, else asks which. "Cook food after judo" goes at judo's end, "pack my bag before judo" ends as judo starts; with no judo that day it is kept as said. A name matches through its forms and starts ("pills", "dent"), words joined or split ("work out" for Workout), a slip of spelling on words of five letters or more ("dentest"), and a stray word ("the dentist thing"); close matches ask which, and only an exact tie goes to what just rang, is on screen or falls on the day named. Spoken, the recognizer is asked to favour the titles on the list (Android 13 on) and for its other guesses, which are tried only when the first means nothing; when the first would add something at a time and another guess names one of yours ("audi at 6pm" beside Go to Aldi), it asks "A new one, or move Go to Aldi?". Typed shorthand reads as meant ("tmrw", "thurs 3pm", "6p", "@"), as do a recognizer's number slips where a time goes ("at for" is four) and minutes before past or to ("ten to six"); a word of your own titles is never rewritten.
- **Answer:** grows up into a list ("what's on tomorrow"); a list about one day says the day once, in its title, and its rows only the time. Holding a row finishes it. No mic: closed, the dock is back. A row's form closes back to the list; a change closes the list.
- **Typing:** the keyboard button opens into a field ending in Send, filled once there is text; the field sits on the keyboard and rides it, the day stays where it is. Hiding the keyboard closes it. Closed, the dock (or the question it answers) is back.
- **Form:** grows up into Title, Date, Time, More (Repeats, Heads-up, Kind, Delete). Buttons: unchanged Close, with Done beside it on what can still be finished · changed Cancel, Save · new Cancel, Add. Closes back to where it was opened. A missing field is warm in place. Closed with changes: "Discarded", Restore.
- **States:** rest · listening · busy · message · question · answer · typing · form new · form changed.

## Settings
A screen of its own; its messages and Undo sit centred at its foot, as in the dock. Setup rows (only while something is not allowed) · Sleep hours · Heads-up · Ring again · Spoken replies · Theme (System, Light, Dark, chosen in place: a choice of up to three short words is a connected group in its row, not a dialog) · Save a copy · Restore a copy · "Everything stays on this phone."

## First run
A screen of its own, nothing else on it, as one centred group: the hero shape (the mic in Material's cookie), "Before you start", one line saying anything skipped can be set up later, and a card for each permission the phone has not allowed (microphone, speech pack if missing, notifications) with its icon, reason and a tonal Allow. Allow asks the phone and is busy while it does; the card turns soft accent with a tick once allowed. Start, the one primary, is at the foot and always there.

## Widget
Each thing once, in clock times (a widget cannot redraw every minute). The lead line, set apart like the next block: what is on now with its end ("Gym until 10:00"), the next thing with its time ("11:00  Dentist"), or "Nothing else today". Then the to-do count and the mic; large adds up to three things after it. No day title: a widget is always today. Small: the lead line and the mic. Tapping a part opens where it points (the lead with nothing next: today); the mic opens Capture and listens at once.

## Capture
The widget's mic opens the app's own dock alone over the home screen, listening at once, with a light in the accent rising from the bottom edge as it opens (no grey dim): it breathes with the voice while listening, and sinks away first when it closes; its to-do count opens the to-do list there, grown from the dock. Same components and words as the app: the words heard on the line (kept until the reply lands), then the result alone with Undo, then it closes by itself. After a failure the mic stays, to try again. A to-do step or a row's form returns to the list. A question or the keyboard grows from it as in the app. A tap outside, dragging it down or Back closes it.

## Shortcuts
Long-press the app icon: Talk opens the app listening; To do opens it with the to-do list. Neither acts over first run or a form being filled in.

## Notification
Its heading says what rings: "Dentist in 15 min", "Dentist, now", "Time to start: Pay rent", or a reminder's title; then its time. Done and Snooze 10 min only on what can be finished. Done turns into "Done", Undo. Tapped: the item's form. Phone was off: one notification listing what is in Earlier; tapped, the to-do list.
