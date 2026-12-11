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

# Screens draw models with kit components and decide nothing about looks or time (DESIGN.md, Layers): no styling, colours,
# click or gesture handling, raw text, sizes in dp, or the system clock outside the kit.
if grep -rnE 'MaterialTheme\.|Color\(|clickable|pointerInput|LocalDate\.now|LocalTime\.now|LocalDateTime\.now|[^a-zA-Z.]Text\(|[0-9]\.dp' app/src/main/kotlin/sched/app/ui; then
    echo "FAIL  a screen styles, handles a gesture or reads the clock itself; use the kit"; exit 1
fi
echo "ok    screens use only the kit"

# One Back rule, in one place: the kit's BackToClose handles Back, and only the shell uses it (DESIGN.md, Behaviour).
if grep -rln "BackHandler" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/States.kt$" \
    || grep -rln "BackToClose(" app/src/main/kotlin | grep -vE "^app/src/main/kotlin/sched/app/(kit/States|ui/Shell)\.kt$"; then
    echo "FAIL  Back is handled outside the shell"; exit 1
fi
echo "ok    one Back rule"

# One motion: things come and go only through the kit's Appear and Swap.
if grep -rln "AnimatedVisibility\|AnimatedContent" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/States.kt$"; then
    echo "FAIL  something appears or swaps its own way; use Appear or Swap"; exit 1
fi
echo "ok    one way to appear and swap"

# Three shapes, by kind: every shape comes from Corners (kit/Theme.kt); only a group's tightened inner corners are built in Rows.kt.
if grep -rn "MaterialTheme.shapes\|RoundedCornerShape(" app/src/main/kotlin | grep -v "kit/Theme.kt\|kit/Rows.kt"; then
    echo "FAIL  a shape chosen outside Corners"; exit 1
fi
echo "ok    shapes come from Corners"

# One haptic vocabulary: only the kit's rememberHaptics vibrates (DESIGN.md, Interactions).
if grep -rln "performHapticFeedback" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/States.kt$"; then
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

# Two containers and one body: nothing else is drawn over the timeline (DESIGN.md, The system). No snackbars, floating
# buttons, popups, menus or modal sheets; only the frame layers the containers; pickers are the kit's dialogs.
if grep -rn "Snackbar\|ModalBottomSheet\|Popup(\|DropdownMenu\|FloatingActionButton\|zIndex(" app/src/main/kotlin --include=*.kt | grep -v "import \|kit/Frame.kt:"; then
    echo "FAIL  something is drawn over the day outside the top bar and the dock"; exit 1
fi
echo "ok    only the two containers come over the day"

# Motion is read when drawing (DESIGN.md, Motion): fades, turns and shapes go through the kit's fade, turned and clipTo, and a
# moving value is handed on as a way to read it, not read while composing.
if grep -rnE '\.(alpha|rotate|scale)\(|(fill|level|progress) = [A-Za-z]+\.value\b|val [A-Za-z]+ = [A-Za-z]+\.value [<>]' app/src/main/kotlin; then
    echo "FAIL  motion is read while composing; read it when drawing"; exit 1
fi
echo "ok    motion is read when drawing"

# One press (DESIGN.md: every press looks the same): only the kit's rememberPress reads whether something is held.
if grep -rln "collectIsPressedAsState" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/States.kt$"; then
    echo "FAIL  a press is read outside rememberPress"; exit 1
fi
echo "ok    one press"

# One door to the phone (DESIGN.md): only Phone reads the plan and redraws the widget; everything else asks Phone.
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

# Moving around (DESIGN.md): the screen only calls Nav's moves; it never builds a place of its own.
if grep -rn "Nav(listOf\|Nav(stack" app/src/main/kotlin; then
    echo "FAIL  the app builds a Nav itself; every move is one of Nav's, so each behaves the same from everywhere"; exit 1
fi
echo "ok    moving around goes through Nav"

# Theme tokens are @Composable getters: read inside a remember, an effect, a gesture or a draw, only the CI build would say so.
python3 tools/composables.py || exit 1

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
