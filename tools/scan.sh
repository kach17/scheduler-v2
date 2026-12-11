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
