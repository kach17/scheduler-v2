"""BLUEPRINT.md names the check that keeps each rule true. A name with nothing behind it is a rule nothing keeps.

`scan: X` must be a line some tool prints as `ok    X`; `check: Y` must begin the name of an engine or parser check.
"""
import os, re, sys

page = open("BLUEPRINT.md").read()
scans = set()
for f in os.listdir("tools"):
    if f.endswith((".sh", ".py")):
        scans |= set(re.findall(r"ok {4}([^\"$\n]+)", open(os.path.join("tools", f)).read()))
checks = []
for root in ("engine/src/test", "parser/src/test"):
    for d, _, files in os.walk(root):
        for f in files:
            if f.endswith(".kt"):
                checks += re.findall(r'check\("([^"]+)"', open(os.path.join(d, f)).read())

bad = []
for kind, name in re.findall(r"\b(scan|check): ([^·|]+?)\s*(?=·|\|)", page):
    if kind == "scan" and name not in {s.strip() for s in scans}: bad.append(f"scan: {name}")
    if kind == "check" and not any(c.startswith(name) for c in checks): bad.append(f"check: {name}")
if bad:
    print("\n".join(bad)); print("FAIL  BLUEPRINT.md names a check that does not exist"); sys.exit(1)
print("ok    every check the blueprint names exists")
