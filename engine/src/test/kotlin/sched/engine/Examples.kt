package sched.engine

/**
 * Input to reply, as tables. Each block is one session on a fresh engine, Monday 7 Dec 2026 08:00, steps run in order.
 *
 * A step is `input => reply`. Input is words, or:
 *   @pick N      taps option N (1-based) of the open question
 *   @undo        taps the Undo button of the last notice
 *   @fail        makes the next write fail
 *   @nothing     speech heard nothing
 *   @clock HH:MM moves the clock on, same day
 *   @voice ...   the words were spoken, so the reply is spoken too
 *   @unmet X Y   the phone does not meet these requirements (names of [Requirement])
 * A reply is `focus | notice [button]`, see [brief]. Lines starting with # are comments; `seed:` steps must add something.
 *
 * Add a block when a behaviour is added or a bug is fixed. A change that breaks a line is wrong, not the line.
 */
internal val EXAMPLES = """
# Add, then Undo it; the same Undo twice does nothing more
dentist appointment tomorrow at 3pm => day 12-08 | Added, Dentist appointment, Tomorrow 15:00 [Undo]
@undo => day 12-08 | Undone
@undo => - | Can't undo, it has changed since
what's on tomorrow => read Tomorrow:
undo => - | Can't undo, it has changed since

# A missing time is asked for, one question at a time
remind me to call mom => ask When?
tomorrow => ask What time tomorrow?
5 => day 12-08 | Added, Call mom, Tomorrow 17:00 [Undo]

# A missing title is asked for
it's due on saturday => ask What is it?
the tax form => day 12-07 | Added, The tax form, due Sat [Undo]

# Unclear answers: the question again, then the keyboard is offered; a later clear answer still works
remind me to buy milk => ask When?
banana => ask When?
purple => ask When? | I didn't catch that [Type it]
at 6pm => day 12-07 | Added, Buy milk, Today 18:00 [Undo]

# A question gives way to a command about something else, or to never mind
seed: dentist appointment tomorrow at 3pm
remind me to call mom => ask When?
cancel the gym => - | I can't find the gym
remind me to call mom => ask When?
never mind => - | Okay, nothing changed
what's next => read Next: 15:00 Dentist appointment

# A clash adds it anyway and says so
seed: lunch with anna tomorrow 12 to 1pm
meeting tomorrow 12:30 to 1:30pm => day 12-08 | Added, Meeting, Tomorrow 12:30, overlaps Lunch with anna [Undo]

# The same thing captured twice asks first
seed: dentist appointment tomorrow at 3pm
dentist appointment tomorrow at 3pm => ask You already have Dentist appointment Tomorrow 15:00. Add it again? [Yes/No]
no => - | Okay, nothing changed
dentist appointment tomorrow at 3pm => ask You already have Dentist appointment Tomorrow 15:00. Add it again? [Yes/No]
@pick 1 => day 12-08 | Added, Dentist appointment, Tomorrow 15:00, overlaps Dentist appointment [Undo]

# A time that has passed asks first
call mom today at 7am => ask Today 07:00 has passed. Keep it? [Yes/No]
yes => day 12-07 | Added, Call mom, Today 07:00 [Undo]

# A reminder in quiet hours waits for them to end, and says so
remind me to take pills at 11pm => day 12-07 | Added, Take pills, Today 23:00, rings at 07:00 [Undo]

# Several match: which one; then by a word of its title
seed: call mom at 5pm
seed: call dad at 6pm
cancel call => ask Which one? [Call mom, Today 17:00/Call dad, Today 18:00]
dad => day 12-07 | Deleted, Call dad [Undo]
delete => ask Which one?
mom => day 12-07 | Deleted, Call mom [Undo]
cancel the gym => - | I can't find the gym

# A repeating item asks this one or all, unless the day was named
seed: judo every tuesday at 7pm
cancel judo => ask Just this one, or all of them? [This one/All]
this one => day 12-08 | Deleted, Judo, Tomorrow 19:00 [Undo]
what's on tomorrow => read Tomorrow:
skip judo on tuesday => - | Judo is already skipped
move judo to 8pm => ask Just this one, or all of them? [This one/All]
all => day 12-15 | Moved, Judo, Tue 15 Dec 20:00 [Undo]
move judo to 9pm tomorrow only => day 12-08 | Moved, Judo, Tomorrow 21:00 [Undo]
cancel judo => ask Just this one, or all of them? [This one/All]
@pick 2 => day 12-08 | Deleted, Judo [Undo]
@undo => day 12-08 | Undone
what's on tomorrow => read Tomorrow: 21:00 Judo

# Move, shift and a spoken correction of what was just added
dentist appointment tomorrow at 3pm => day 12-08 | Added, Dentist appointment, Tomorrow 15:00 [Undo]
no, thursday => day 12-10 | Moved, Dentist appointment, Thu 15:00 [Undo]
move dentist to 4pm => day 12-10 | Moved, Dentist appointment, Thu 16:00 [Undo]
push dentist back by 30 minutes => day 12-10 | Moved, Dentist appointment, Thu 16:30 [Undo]
move the dentist => ask Move Dentist appointment to when?
friday => day 12-11 | Moved, Dentist appointment, Fri 16:30 [Undo]

# Done and skip; a single item cannot be skipped
seed: gym every day at 9am
seed: dentist appointment tomorrow at 3pm
I'm done with the gym => day 12-07 | Done, Gym [Undo]
done with gym => - | Gym is already done
skip gym tomorrow => day 12-08 | Skipped, Gym, Tomorrow 09:00 [Undo]
skip the dentist => - | Dentist appointment doesn't repeat
I need to finish the report => day 12-07 | Added, Finish the report [Undo]
mark report as done => - | Done, Finish the report [Undo]

# A task with a day but no time goes into the first free time, once
seed: meeting tomorrow 9 to 10am
call mom tomorrow morning => day 12-08 | Added, Call mom, Tomorrow 07:00 [Undo]
dentist tomorrow => day 12-08 | Added, Dentist, Tomorrow 07:30 [Undo]
what's on tomorrow => read Tomorrow: 07:00 Call mom; 07:30 Dentist; 09:00 Meeting
what tasks do I have => read Tasks:

# A failed write changes nothing
@fail => -
call mom at 5pm => - | Couldn't save. Nothing changed
what's on today => read Today:

# Speech failures and things not understood
@nothing => - | I didn't catch that [Type it]
@voice what is the capital of france => - | I didn't understand that [Type it]
what is the capital of france => - | I didn't understand that

# A phone that cannot ring says so when something should ring
@unmet EXACT_ALARMS => -
remind me to stretch at 4pm => day 12-07 | Added, Stretch, Today 16:00, won't ring: exact alarms off [Undo]

# "it" is what was just changed
seed: dentist appointment tomorrow at 3pm
delete it => day 12-08 | Deleted, Dentist appointment [Undo]
"""
