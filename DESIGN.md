# Design

How it looks and how much it asks. How the parts behave together, and the pieces they are made of, is in [BLUEPRINT.md](BLUEPRINT.md); what each part shows, in [SCREENS.md](SCREENS.md). The reasoning is in the UX specification (Claude Docs).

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

## Principles
What the load check asks of every screen, said as the rules the parts follow. Each has its piece and its check in
[BLUEPRINT.md](BLUEPRINT.md).

1. **Feedback in proportion to intent.** What was accidental, cancelled or empty says nothing beyond a small physical
   reaction (a shake); words are for something asked for that did not happen. Nothing heard once is silent; twice, the
   keyboard is offered. A change made where it shows says nothing.
2. **Guidance fades.** Anything that teaches has a condition under which it stops: "Hold to talk" until the first add,
   "Slide off to cancel" only after a silent second of holding and never once the person has slid off, a hint once.
3. **Late is dropped.** A result that arrives after its moment has passed does not act: a recognizer's call after a cancel
   or a newer press, a ring for something since finished, a reply after the person moved on (it says its result but does not
   turn the screen). Pressing the mic stops anything being said aloud, so it never hears the app.
4. **Feel is checked as feel.** Every motion this file or SCREENS.md specifies is drawn frame by frame through its change and
   compared run to run ([BLUEPRINT.md](BLUEPRINT.md), proof), so a clip, a bounce or a motion that does not happen shows.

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
| Stepped back | one fade (0.38) |
| Unavailable | the same fade; a press says why and offers the fix |
| Busy | the loading indicator inside the thing touched |

## The button
One button for every labelled action (`ActionButton`), with its states in itself:

| State | Shows |
|---|---|
| Pressed | corners morph toward square, the label settles smaller, haptic (firmer for the primary) |
| Busy | the loading indicator in place of the label; the primary turns soft and takes no second press |
| Progress | the one fill, from the start edge |
| Refused | shakes once |
| In a group | round at the group's ends, tight where buttons meet |

Tones: main (the one primary), tonal (Cancel, Today, a step), option (a choice not taken), warm, plain (words in the accent), remove. No button has an edge. Two sizes: regular (40) in bars and rows, large (56) for a sheet's own buttons. Buttons that share a row split its width; the pressed one widens and its neighbours make room.

**The mic:** the dock's main button (80), a rounded square in the accent beside the floating toolbar (64) that holds the keyboard. Until the first add it says "Hold to talk" beside its icon. Listening, the toolbar folds into it and it turns into the cookie, staying in the accent; busy, the loading indicator sits inside it.

## Tokens
- **Theme:** Material 3 Expressive, dynamic colour, light and dark. Tests use one fixed seed.
- **Colour, by meaning:** ground · overlay (containers grown open, with a shadow) · group (blocks, rows, the toolbar) · option (a choice not taken) · band (sleep hours) · accent (now-line, selected, the one primary) · soft accent (the next thing, allowed) · tonal (a message, time gone in a block, Cancel, Today) · warm (needs you) · remove (Delete only) · ink. Surfaces are told apart by their fill, never by an edge; `Contrast` checks words and fills, light and dark.
- **Type:** Material roles only (`Role`). The largest is a screen's or a question's own title. Emphasized for titles, the next block and large buttons; regular elsewhere. Only the next block is in large type: one happening now shows itself by its fill.
- **Space:** 4, 8, 12, 16, 24. Margin 16. Touch target 48.
- **Lift (`Lift`), by what a thing is:** floating over the day (the toolbar, the mic, a message) · grown open from an edge (a sheet, a panel, typing on the keyboard). The mic's shadow follows its shape.
- **Shapes (`Corners`):** pressed things are round, the mic a rounded square · content has one radius · anything in a group, rows or buttons, is round at the group's ends and tight inside · a grown container is square against its edge, extra-large away from it.
- **Marks:** tick = done · bell = reminder · nothing else.

## Proof
`Screenshots.kt` draws SCREENS.md's states with the real screen and engine. Early on: light at normal size, plus one dark and one largest-font shot of the busiest day, and the medium widget. `-Pshots=all` draws every state in light, dark and largest font, for milestones. Each run is compared with the last, and the screen journeys hold the build back ([BLUEPRINT.md](BLUEPRINT.md), proof).
