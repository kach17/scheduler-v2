# Architecture

Three pictures of how the app holds together. Each arrow is a rule `tools/scan.sh` or the checks enforce, named under its
picture: change the code and the picture together, or the build fails. How the parts behave together is in BLUEPRINT.md; what the person sees, in DESIGN.md and SCREENS.md.

## 1. Modules

Who may use whom. Nothing points back up.

```mermaid
flowchart LR
    parser["parser<br/>words to a command<br/>pure Kotlin"] --> engine["engine<br/>items, commands, plan<br/>pure Kotlin"]
    engine --> ui["app/ui<br/>screens from models"]
    engine --> adapters["app adapters<br/>receivers, Writer, Phone, Runner, Db, speech"]
    ui --> kit["app/kit<br/>the only components"]
    kit --> material["Material 3"]
```

- The parser imports nothing of the engine or Android; the engine nothing of Android: *module boundaries*.
- Only the kit imports Material: *only the kit imports Material*.
- Screens use kit components and never style, handle gestures or read the clock: *screens use only the kit*.
- What a screen takes from the kit is imported: *every kit declaration used is imported*.

## 2. The one pipeline

Everything that happens is an input; the engine decides; what to do comes back as data, and one runner does it. Nothing
polls, and nothing acts on the phone on its own.

```mermaid
flowchart LR
    subgraph ways [Ways in]
        voice[Voice] & typing[Typing] & form[Form] & capture["Capture screen<br/>widget, shortcuts"] --> screen[Screen]
        action["Notification buttons<br/>ActionReceiver"]
        alarm["Alarms<br/>AlarmReceiver"]
        minute["The minute<br/>ScreenActivity"]
        system["Restart, time, wake<br/>SystemReceiver"]
    end
    screen & action & alarm & minute & system --> writer["Writer<br/>the engine's own thread"] --> handle["Engine.handle<br/>the one writer"]
    handle --> state["State<br/>after a change or a minute"]
    handle --> did["Event.Did<br/>input, reply, outputs"]
    state --> redraw["Screens redraw"]
    state --> phone["Phone<br/>what the phone holds"]
    phone --> sync["Engine.phone<br/>plan against what is held"]
    sync --> runner
    did --> runner["Runner<br/>one call per output"]
    did --> dock["Dock: a ring while open"]
    runner --> outs["Speaker · notifications ·<br/>alarms · widget · wake"]
    system -. "time or zone changed: everything again" .-> phone
    launcher["Launcher asks for the widget"] -.-> phone
```

- Every input reaches `Engine.handle` through `Writer`, on the engine's own thread, one at a time; the listeners (the phone
  brought in line, the runner) run there too, and a reply returns on the main thread. Reads come from a finished snapshot,
  so the screen never waits for a write: *one writer*.
- What the screens show is worked out there too (`Reads`): after each change or new minute, each piece in use (a day, the
  to-do list, a month) is made again on the engine's thread and handed to the main thread, which replaces only the pieces
  that differ. The days beside the one in view are prepared ahead. The main thread draws; it computes a piece only the first
  time it is asked for.
- Only `Phone` asks what to change on the phone, and only after a change, a minute or a launcher's request: *one door to
  the phone*.
- Only the runner speaks, posts or takes back notifications, sets alarms or draws the widget: *one runner*. Everything it
  does is an `Output` the engine chose, so the engine checks test it as data (*outputs*).
- The UI cannot reach the engine except through `Screen`, which keeps it private: the compiler holds this one.
- Where the screen goes after a reply, a close, a way in or a while away is decided by the engine's `Nav`, and the screen
  only calls its moves; the question it shows is the engine's own: *moving around*.
- A listener that fails is reported and never breaks the writer; a phone already in line does nothing: engine checks.

## 3. From a sentence to a change

The parser describes; the engine decides with the person's items in hand (README, items first).

```mermaid
flowchart TD
    said[Sentence] --> intents{"A clear intent?<br/>undo, next, query, did I…?, question,<br/>done, shift, skip, cancel, move,<br/>unsupported, correction"}
    intents -- yes --> command[That command]
    intents -- "no, and said as new<br/>add, remind me to" --> create[New item]
    intents -- no --> open["Open sentence<br/>words, status, time, after/before"]
    open --> anchor{Names one of the items?}
    anchor -- "one, with a status" --> change["Done, cancel, skip,<br/>later, move"]
    anchor -- "one, a question" --> answer["Yes, done or Not yet"]
    anchor -- "one, a new time only" --> move[Move it]
    anchor -- "one, more words" --> ask1["Ask once:<br/>a new one, or move it?"]
    anchor -- several --> which[Ask which]
    anchor -- none --> bare{Only status words?}
    bare -- yes --> focus["What just rang or is on now;<br/>else ask which"]
    bare -- "no, plainly a report" --> notfound["Couldn't find …"]
    bare -- no --> create
    create --> relative{"after/before an item?"}
    relative -- "found" --> placed[Placed by that item]
    relative -- "none" --> asSaid[As said]
```

- How each sentence parses: the parser *corpus*, one line per sentence ever met.
- What each everyday report does on a fixed day: the engine *items first* table.
- How each question and answer goes: the engine *example tables*.

## 4. Contracts

Three things every part keeps, because reading the code cannot show them breaking. The scans keep what can be scanned; debug
builds show the rest on the phone (`DebugWatch`: StrictMode, LeakCanary, slow frames), and any failure is kept to share
(`Crashes`).

- **Threads.** The main thread draws and reacts. The engine's thread computes, stores, loads and reads files: every input, every
  screen piece worked out, export and import. A step that fails there is kept and answered, never fatal. The one allowed main-thread
  read is the saved data as the app starts (`DebugWatch.starting`).
- **Lifetimes.** Everything held has an owner and ends with it: nothing global holds a screen (what was pressed is held weakly);
  composing has no side effects (what must be kept between frames is written once a frame is applied).
- **Cost.** Cost follows what is happening, not what exists: nothing is tracked per item per frame; a place is asked for when
  something opens or closes; the days beside the one in view are prepared ahead, never worked out mid-swipe.
