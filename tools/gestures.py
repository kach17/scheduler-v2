"""BLUEPRINT: gestures. Every handler names its row in kit/Gestures.kt, and every row is taken somewhere: no gesture of its own."""
import os, re, sys

table = open("app/src/main/kotlin/sched/app/kit/Gestures.kt").read()
rows = set(re.findall(r"^\s{4}([A-Z_]+)\(", table, re.M))
HANDLER = re.compile(r"pointerInput\(|override fun onPointerEvent\(|\.draggable\(|\.clickable\(|HorizontalPager\(|PredictiveBackHandler\(|combinedClickable|\.verticalScroll\(|\.horizontalScroll\(")
bad, named = [], set()
for root, _, files in os.walk("app/src/main/kotlin"):
    for f in files:
        if not f.endswith(".kt"): continue
        path = os.path.join(root, f)
        lines = open(path).read().split("\n")
        for i, l in enumerate(lines):
            if l.lstrip().startswith(("import ", "//", "*", "/*")) or not HANDLER.search(l): continue
            tag = next((m for j in range(max(0, i - 3), i + 1) for m in re.findall(r"Gesture: ([A-Z_, ]+)", lines[j])), None)
            names = {n.strip() for n in tag.split(",")} if tag else set()
            if not names or not names <= rows: bad.append(f"{path}:{i + 1}: names no row of the gesture table")
            named |= names
for r in sorted(rows - named): bad.append(f"Gesture.{r}: in the table, taken nowhere")
if bad:
    print("\n".join(bad)); print("FAIL  a gesture of its own; every handler names its row in kit/Gestures.kt"); sys.exit(1)
print("ok    every gesture is in the one table")
