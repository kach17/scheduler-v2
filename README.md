# Scheduler

An offline, voice-first scheduler for people who forget and get overwhelmed. Everything runs on the phone: the app has no
internet permission.

## How it is built

Three modules, each allowed to depend only on the one before it:

| Module | Owns |
| --- | --- |
| `parser` | Text to command, vocabulary, the sentence corpus. Pure Kotlin. |
| `engine` | Model, commands, open questions, Undo, attention, reconcile. Pure Kotlin. |
| `app` | Android adapters and the UI. Sees only the engine's API. |

Every input (voice, typed text, a form edit, a notification button) becomes one command. The engine returns one reply, and the
app, widget, notification and spoken answer all draw that reply. Nothing outside the engine decides what a command means.

Extending is adding: a new intent, item kind, repeat rule, check, requirement or failure is one new object in a table. What the
person sees is not: [DESIGN.md](DESIGN.md) holds the load check, the looks and the kit, [SCREENS.md](SCREENS.md) each screen and
its states. A new setting or screen element is added there first, with its reason.

## Running the checks

    sh tools/check.sh                              # kotlinc and java only
    ANDROID_JAR=path/to/android.jar sh tools/check.sh   # also type-checks the app's adapters and checks every resource reference
    python3 tools/apicheck.py <androidx checkout> app/src/main/kotlin   # Compose calls against the real API listings
    sh tools/scan.sh                               # the structural rules alone, in a second
    ./gradlew :parser:checks :engine:checks        # the same through Gradle
    ./gradlew :app:testDebugUnitTest               # screenshots of every state, to app/build/screenshots

Add a line to `parser/src/test/kotlin/sched/parser/Corpus.kt` whenever a sentence is fixed or newly supported. A change that
breaks a line is wrong, not the line.
