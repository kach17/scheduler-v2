#!/bin/sh
# The structural rules, as text scans: fast, no build needed. Run by tools/check.sh and by CI.
set -e
cd "$(dirname "$0")/.."

# Module boundaries beyond what the build enforces: the parser knows nothing of the engine, and neither knows Android.
if grep -rn "import sched.engine\|import android" parser/src engine/src | grep -v "^engine/src.*import sched.engine"; then
    echo "FAIL  a module imports something it must not"; exit 1
fi
echo "ok    module boundaries"

# Only the kit touches Material: screens ask the kit, so the look changes in one place.
if grep -rln "import androidx.compose.material3" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/"; then
    echo "FAIL  Material imported outside the kit"; exit 1
fi
echo "ok    only the kit imports Material"

# Screens draw models with kit components and decide nothing about looks or time (BLUEPRINT: layers): no styling, colours,
# click or gesture handling, raw text, sizes in dp, or the system clock outside the kit.
if grep -rnE 'MaterialTheme\.|Color\(|clickable|pointerInput|LocalDate\.now|LocalTime\.now|LocalDateTime\.now|[^a-zA-Z.]Text\(|[0-9]\.dp' app/src/main/kotlin/sched/app/ui; then
    echo "FAIL  a screen styles, handles a gesture or reads the clock itself; use the kit"; exit 1
fi
echo "ok    screens use only the kit"

# One Back rule, in one place: the kit's BackToClose (Gestures.kt) handles Back, and only the shell uses it (BLUEPRINT: containers).
if grep -rln "BackHandler" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/Gestures.kt$" \
    || grep -rln "BackToClose(" app/src/main/kotlin | grep -vE "^app/src/main/kotlin/sched/app/(kit/Gestures|ui/Shell)\.kt$"; then
    echo "FAIL  Back is handled outside the shell"; exit 1
fi
echo "ok    one Back rule"

# One motion: things come and go only through the kit's Appear and Swap.
if grep -rln "AnimatedVisibility\|AnimatedContent" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/Motion.kt$"; then
    echo "FAIL  something appears or swaps its own way; use Appear or Swap"; exit 1
fi
echo "ok    one way to appear and swap"

# Coming, going and resizing never clip or bounce (BLUEPRINT: motion): a bouncing, clipping size cuts shadows and rings.
if grep -nE "(expand|shrink)(Vertically|Horizontally)\(" app/src/main/kotlin/sched/app/kit/Motion.kt | grep -v "clip = false" \
    || grep -nE "(expand|shrink)(Vertically|Horizontally)\(Motion\.spatial" app/src/main/kotlin/sched/app/kit/Motion.kt \
    || grep -rln "animateContentSize" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/Motion.kt$"; then
    echo "FAIL  a size changes its own way, clips or bounces; use Appear, Swap or resizes()"; exit 1
fi
echo "ok    sizes change one way, unclipped and unbouncing"

# Shadows by what a thing is (DESIGN.md, Tokens): only from Lift.
if grep -rnE "shadowElevation *= *" app/src/main/kotlin | grep -vE "shadowElevation *= *(Lift\.(Floating|Grown)\.shadow|lift\b)" \
    || grep -rn "\.shadow(" app/src/main/kotlin; then
    echo "FAIL  a shadow set by hand; use Lift"; exit 1
fi
echo "ok    shadows come from Lift"

# The gestures' numbers are set once, in kit/Gestures.kt (Feel): what is a hold, how long finishing takes, how far a drag goes.
if grep -rnE "(TAP|HOLD)_MS *=|Touch\.toPx\(\) \* [0-9]" app/src/main/kotlin; then
    echo "FAIL  a gesture threshold set outside Feel"; exit 1
fi
echo "ok    gesture thresholds come from Feel"

# Sizes come from dimens.xml, through Measure and Space: none written in the code.
if grep -rnE "[1-9][0-9]*(\.[0-9]+)?\.dp\b" app/src/main/kotlin; then
    echo "FAIL  a size written in the code; add it to dimens.xml"; exit 1
fi
echo "ok    sizes come from dimens"

# Only presses bounce (BLUEPRINT: motion): the bouncing springs (Motion.press) only where something answers a press.
if grep -rln "Motion\.press" app/src/main/kotlin | grep -vE "kit/(Press|Theme|Buttons|Gestures|Bottom|Motion)\.kt$"; then
    echo "FAIL  something bounces that was not pressed; use Motion.settle"; exit 1
fi
echo "ok    only presses bounce"

# Motion lives in two places (BLUEPRINT: motion): what moves on its own in kit/Motion.kt, what moves with the finger in
# kit/Gestures.kt. Everywhere else uses their named motions, never the animation tools themselves.
if grep -rnE "animate(Color|Float|Dp|Int|Offset)AsState\(|\bAnimatable\(|\banimate\(|\btween\(|\bspring\(|\.animateTo\(" app/src/main/kotlin \
    | grep -vE "^app/src/main/kotlin/sched/app/kit/(Motion|Gestures)\.kt:"; then
    echo "FAIL  motion made by hand; use a named motion from Motion.kt or Gestures.kt"; exit 1
fi
echo "ok    motion comes from its two places"

# Cost follows what is happening, not what exists (BLUEPRINT: performance): places are asked for when needed, never tracked as
# things are laid out, except by what is opening itself (the container transform, in kit/Motion.kt).
if grep -rnE "onGloballyPositioned|onPlaced\(" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/Motion\.kt:"; then
    echo "FAIL  a place tracked as it is laid out; ask for it when needed"; exit 1
fi
echo "ok    places are asked for, not tracked"

# Threads (ARCHITECTURE.md, Contracts): the disk and the database are touched only by storage, the platform's file calls (run on
# the engine's thread), the crash file and memory upkeep; never by a screen or the kit.
if grep -rlnE "SQLiteDatabase|SQLiteOpenHelper|openOutputStream|openInputStream|FileOutputStream|FileInputStream|\.readText\(|\.writeText\(|getSharedPreferences" app/src/main/kotlin \
    | grep -vE "^app/src/main/kotlin/sched/app/(Db|AndroidPlatform|Crashes|Memory|Phone)\.kt$"; then
    echo "FAIL  the disk touched outside storage; it belongs on the engine's thread"; exit 1
fi
echo "ok    the disk is storage's"

# Lifetimes (ARCHITECTURE.md, Contracts): composing has no side effects. Screens keep no mutable holders of their own; what must
# be kept between frames is the kit's, which writes it only once a frame is applied (SideEffect, effects, callbacks).
if grep -rnE "remember \{ *(HashMap|ArrayList|LinkedHashMap|mutableMapOf|mutableListOf|arrayOfNulls|booleanArrayOf|arrayOf)" app/src/main/kotlin/sched/app/ui; then
    echo "FAIL  a screen keeps a mutable holder; use the kit's (rememberLatest, Changing)"; exit 1
fi
echo "ok    screens compose without side effects"

# Busy is shown one way, after 300 ms, by BusyOr (BLUEPRINT: empty and busy).
if grep -rln "LoadingIndicator" app/src/main/kotlin | grep -v "kit/States.kt$"; then
    echo "FAIL  busy shown its own way; use BusyOr"; exit 1
fi
echo "ok    busy shows one way"

# Shapes by kind: every shape comes from Corners (kit/Theme.kt), a group's tightened inner corners too.
if grep -rn "MaterialTheme.shapes\|RoundedCornerShape(" app/src/main/kotlin | grep -v "kit/Theme.kt"; then
    echo "FAIL  a shape chosen outside Corners"; exit 1
fi
echo "ok    shapes come from Corners"

# No edges: surfaces are told apart by their fill (DESIGN.md, Tokens).
if grep -rnE "BorderStroke|\.border\(|OutlinedTextField|OutlinedButton" app/src/main/kotlin; then
    echo "FAIL  an edge drawn; tell surfaces apart by their fill"; exit 1
fi
echo "ok    no edges"

# One haptic vocabulary: only the kit's rememberHaptics vibrates (BLUEPRINT: haptics).
if grep -rln "performHapticFeedback" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/Gestures.kt$"; then
    echo "FAIL  something vibrates outside the haptic vocabulary"; exit 1
fi
echo "ok    one haptic vocabulary"

# A trailing block reaches the parameter it was written for: the last one, and a function.
if ! python3 tools/lambdas.py app/src; then
    echo "FAIL  a trailing block lands on a parameter that is not a function"; exit 1
fi
echo "ok    trailing blocks reach a function parameter"

# What a screen uses from the kit is imported: the local checks cannot compile Compose, so only CI would say.
python3 tools/imports.py || exit 1

# Two containers and one body: nothing else is drawn over the timeline (BLUEPRINT.md, The parts). No snackbars, floating
# buttons, popups, menus or modal sheets; only the frame layers the containers; pickers are the kit's dialogs.
if grep -rn "Snackbar\|ModalBottomSheet\|Popup(\|DropdownMenu\|FloatingActionButton\|zIndex(" app/src/main/kotlin --include=*.kt | grep -v "import \|kit/Frame.kt:"; then
    echo "FAIL  something is drawn over the day outside the top bar and the dock"; exit 1
fi
echo "ok    only the two containers come over the day"

# Motion is read when drawing (BLUEPRINT: performance): fades, turns and shapes go through the kit's fade, turned and clipTo, and a
# moving value is handed on as a way to read it, not read while composing.
if grep -rnE '\.(alpha|rotate|scale)\(|(fill|level|progress) = [A-Za-z]+\.value\b|val [A-Za-z]+ = [A-Za-z]+\.value [<>]' app/src/main/kotlin; then
    echo "FAIL  motion is read while composing; read it when drawing"; exit 1
fi
echo "ok    motion is read when drawing"

# One press (BLUEPRINT: presses): only the kit's rememberPress reads whether something is held.
if grep -rln "collectIsPressedAsState" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/Gestures.kt$"; then
    echo "FAIL  a press is read outside rememberPress"; exit 1
fi
echo "ok    one press"

# One door to the phone (BLUEPRINT: effects): only Phone reads the plan and redraws the widget; everything else asks Phone.
if grep -rlnE "engine\.(reconcile|missed)\(|Widgets\.refresh\(" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/Phone.kt$"; then
    echo "FAIL  the plan is applied outside Phone"; exit 1
fi
echo "ok    one door to the phone"

# One writer (ARCHITECTURE.md, picture 2): every input reaches the engine through Writer, on the engine's own thread (the
# screen's direct path is only its default for the tests).
if grep -rlnE "engine(::|\.)handle\b" app/src/main/kotlin | grep -vE "^app/src/main/kotlin/sched/app/(Writer|ui/Screen)\.kt$"; then
    echo "FAIL  input reaches the engine outside the writer's thread; send it through Writer (ARCHITECTURE.md)"; exit 1
fi
echo "ok    one writer"

# One runner (ARCHITECTURE.md, picture 2): only it speaks, posts or takes back notifications, sets alarms or draws the widget.
if grep -rnE "Notifications\.(ring|notice|missed|withdraw)\(|Widgets\.draw\(|speaker\.say\(|setExactAndAllowWhileIdle|setAndAllowWhileIdle|alarms\.cancel\(" app/src/main/kotlin \
    | grep -v "^app/src/main/kotlin/sched/app/Runner\.kt:"; then
    echo "FAIL  something acts on the phone outside the runner; return an Output from the engine instead"; exit 1
fi
echo "ok    one runner"

# One home for what the app remembers (ARCHITECTURE.md, data rules): only Memory opens preferences.
if grep -rln "getSharedPreferences" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/Memory\.kt$"; then
    echo "FAIL  preferences opened outside Memory; keep what the app remembers in one place"; exit 1
fi
echo "ok    one memory"

# Nothing leaves the phone (BLUEPRINT: privacy): Android's own backup is off, and its transfer rules take nothing.
python3 - <<'PY' || exit 1
import re, sys
m = open("app/src/main/AndroidManifest.xml").read()
rules = open("app/src/main/res/xml/data_extraction_rules.xml").read()
domains = {"root", "file", "database", "sharedpref", "external"}
ok = 'android:allowBackup="false"' in m and 'android:dataExtractionRules="@xml/data_extraction_rules"' in m and "<include" not in rules
for part in ("cloud-backup", "device-transfer"):
    block = re.search(f"<{part}>(.*?)</{part}>", rules, re.S)
    ok = ok and block is not None and set(re.findall(r'exclude domain="(\w+)"', block.group(1))) == domains
if not ok: print("FAIL  something could leave the phone through Android's backup or transfer"); sys.exit(1)
print("ok    nothing leaves the phone through Android's backup")
PY

# Moving around (BLUEPRINT: moving around): the screen only calls Nav's moves; it never builds a place of its own.
if grep -rn "Nav(listOf\|Nav(stack" app/src/main/kotlin; then
    echo "FAIL  the app builds a Nav itself; every move is one of Nav's, so each behaves the same from everywhere"; exit 1
fi
echo "ok    moving around goes through Nav"

# Theme tokens are @Composable getters: read inside a remember, an effect, a gesture or a draw, only the CI build would say so.
python3 tools/composables.py || exit 1

# One message (BLUEPRINT: messages): only the shell makes one, only the kit's card draws it.
if grep -rln "DockMessage(" app/src/main/kotlin | grep -vE "/ui/Shell\.kt$|/kit/Bottom\.kt$"; then
    echo "FAIL  a message made outside the shell; every reply is said through message()"; exit 1
fi
echo "ok    one message"

# One container contract (BLUEPRINT: containers): only the kit's container() previews Back and tells a screen reader it opened.
if grep -rn "shrinksWithBack\|paneTitle" app/src/main/kotlin --include=*.kt | grep -vE "import |/kit/(Container|Gestures)\.kt:"; then
    echo "FAIL  a container held its own way; use Modifier.container"; exit 1
fi
echo "ok    one container contract"

# One gesture table (BLUEPRINT: gestures): every handler names its row; every row is taken somewhere.
python3 tools/gestures.py || exit 1

# One hint table (BLUEPRINT: hints): what the screen remembers is a hint from the engine's table, or first run done.
if grep -n "platform\.\(set\)\?[fF]lag(" app/src/main/kotlin/sched/app/ui/*.kt | grep -v "Hint\.[A-Z_]*\.key\|FIRST_RUN_DONE"; then
    echo "FAIL  a flag of its own; hints come from the engine's Hint table"; exit 1
fi
echo "ok    one hint table"

# Every word in Words (BLUEPRINT: words): nothing a person reads is written in the app itself.
python3 - <<'PY' || exit 1
import os, re, sys
bad = []
for root, _, files in os.walk("app/src/main/kotlin"):
    for f in files:
        if not f.endswith(".kt") or f == "Gestures.kt": continue
        for i, l in enumerate(open(os.path.join(root, f)), 1):
            code = l.split("//")[0]
            if code.lstrip().startswith(("*", "/*", "@")) or "label = \"" in code: continue
            if re.search(r'"[A-Z][a-z]+[ ,.!?:][^"]*"', code): bad.append(f"{root}/{f}:{i}: {l.strip()}")
if bad:
    print("\n".join(bad)); print("FAIL  words written in the app; every word a person reads is in Words"); sys.exit(1)
print("ok    every word a person reads is in Words")
PY

# Time running out (BLUEPRINT: time running out): one real-time clock, and no screen keeps its own delay for it.
if grep -rln "withFrameMillis" app/src/main/kotlin | grep -v "/kit/Motion\.kt$" || grep -rln "delay(" app/src/main/kotlin/sched/app/ui | grep -v "/ui/Days\.kt$"; then
    echo "FAIL  time kept outside the one clock (kit/Motion.kt, runFor)"; exit 1
fi
echo "ok    one clock for time running out"

# The blueprint names the check that keeps each rule true; a name with nothing behind it is a rule nothing keeps.
python3 tools/blueprint.py || exit 1

# Citations (BLUEPRINT: citations): every rule and section the code cites exists.
python3 tools/citations.py || exit 1

# Alerting (BLUEPRINT: alerting): only the rings channel may sound; every other channel is created quiet.
if grep -n "IMPORTANCE_\(HIGH\|DEFAULT\|MAX\)" app/src/main/kotlin/sched/app/*.kt | grep -v "NotificationChannel(RINGS,"; then
    echo "FAIL  a channel other than rings may sound"; exit 1
fi
echo "ok    only a ring sounds"

# Words live in Words: the few Android must read from resources (shortcut labels) say the same.
python3 - <<'PY' || exit 1
import re, sys
words = open("engine/src/main/kotlin/sched/engine/Words.kt").read()
res = dict(re.findall(r'<string name="(\w+)">([^<]*)</string>', open("app/src/main/res/values/strings.xml").read()))
want = {"talk": "TALK", "todo": "TODO"}
bad = [n for n, w in want.items() if f'const val {w} = "{res.get(n)}"' not in words]
if bad or set(res) - set(want):
    print("FAIL  a resource string differs from Words, or is not listed here:", bad or sorted(set(res) - set(want))); sys.exit(1)
print("ok    resource strings say what Words says")
PY

# Every stored field is read somewhere besides storage: nothing is kept that nothing uses.
python3 - <<'PY' || exit 1
import re, sys, os
eng = "engine/src/main/kotlin/sched/engine"
model = open(f"{eng}/Model.kt").read()
src = "".join(open(os.path.join(eng, f)).read() for f in os.listdir(eng) if f not in ("Storage.kt",))
bad = []
def params(cls):
    text = re.sub(r"/\*.*?\*/|//[^\n]*", "", model, flags=re.S)
    i = text.index("data class " + cls + "(") + len("data class " + cls)
    depth = 0
    for j in range(i, len(text)):
        depth += {"(": 1, ")": -1}.get(text[j], 0)
        if depth == 0: return text[i + 1:j]
for cls in ("Item", "OneOff", "UndoEntry"):
    for field in re.findall(r"val (\w+)\s*:", params(cls)):
        uses = len(re.findall(r"\." + field + r"\b", src))
        if uses == 0: bad.append(f"{cls}.{field}")
if bad:
    print("FAIL  stored but never read:", ", ".join(bad)); sys.exit(1)
print("ok    every stored field is read")
PY
