"""A theme token read where Compose cannot (a remembered value, an effect, a gesture, a draw) compiles nowhere but on CI.

Kit tokens (Ink, Space, Measure, Corners, a Role's style) are read through @Composable getters. This finds them inside the
lambdas that are not composable, so the mistake is caught here, before a build. Read the token outside and pass the value in.
"""
import os, re, sys

KIT = "app/src/main/kotlin/sched/app/kit"
# Which members of each token object are @Composable getters, read from the source itself.
tokens = {}
for f in ("Theme.kt", "Text.kt"):
    text = open(os.path.join(KIT, f)).read()
    for m in re.finditer(r"^(?:object|enum class) (\w+)(.*?)^}", text, re.S | re.M):
        names = re.findall(r"val (\w+): [\w.<>]+ @Composable get\(\)", m.group(2))
        if names: tokens[m.group(1)] = set(names)
role = tokens.pop("Role", set())

OPENERS = re.compile(r"\b(remember(?:\([^()]*\))?|derivedStateOf|LaunchedEffect\([^()]*\)|snapshotFlow|pointerInput\([^()]*\)|drawWithContent|drawBehind)\s*\{")

def block(text, start):
    depth = 0
    for i in range(start, len(text)):
        if text[i] == "{": depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0: return text[start:i]
    return text[start:]

bad = []
for root, _, files in os.walk("app/src/main/kotlin"):
    for f in files:
        if not f.endswith(".kt"): continue
        path = os.path.join(root, f)
        text = open(path).read()
        for m in OPENERS.finditer(text):
            body = block(text, m.end() - 1)
            for obj, names in tokens.items():
                for use in re.finditer(r"\b" + obj + r"\.(\w+)", body):
                    if use.group(1) in names:
                        line = text[:m.end()].count("\n") + 1
                        bad.append(f"{path}:{line}: {obj}.{use.group(1)} inside {m.group(1).split('(')[0]}")
            for use in re.finditer(r"\bRole\.\w+\.(\w+)", body):
                if use.group(1) in role:
                    line = text[:m.end()].count("\n") + 1
                    bad.append(f"{path}:{line}: Role.….{use.group(1)} inside {m.group(1).split('(')[0]}")
if bad:
    print("\n".join(sorted(set(bad))))
    print("FAIL  a theme token is read where Compose cannot; read it outside and pass the value in"); sys.exit(1)
print("ok    theme tokens read only where Compose can")
