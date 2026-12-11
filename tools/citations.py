"""BLUEPRINT: citations. Code cites a rule by its name (`BLUEPRINT: motion`) or a doc by its section (`DESIGN.md, Tokens`);
every name and section cited must exist, so a comment never points at something long gone."""
import os, re, sys

blue = open("BLUEPRINT.md").read()
rules = {r.lower() for r in re.findall(r"^\| \*\*([a-z ]+)\*\* \|", blue, re.M)} | {r.lower() for r in re.findall(r"^\*\*([a-z ]+)\.\*\*", blue, re.M)}
sections = {}
for doc in ("BLUEPRINT.md", "DESIGN.md", "SCREENS.md", "ARCHITECTURE.md", "README.md"):
    sections[doc] = {re.sub(r"^\d+\.\s*", "", h).strip() for h in re.findall(r"^#{2,3} (.+)$", open(doc).read(), re.M)}

bad = []
for root in ("app", "engine", "parser", "tools"):
    for d, _, files in os.walk(root):
        if "/build" in d: continue
        for f in files:
            if not f.endswith((".kt", ".kts", ".sh", ".py", ".xml")) or f == "citations.py": continue
            path = os.path.join(d, f)
            for i, line in enumerate(open(path, errors="ignore"), 1):
                for name in re.findall(r"BLUEPRINT: ([a-z][a-z ]*[a-z])", line):
                    if name not in rules: bad.append(f"{path}:{i}: no rule \"{name}\" in BLUEPRINT.md")
                for doc, sec in re.findall(r"\b(BLUEPRINT\.md|DESIGN\.md|SCREENS\.md|ARCHITECTURE\.md|README\.md), ([A-Z][A-Za-z ]*[a-z])", line):
                    if sec not in sections[doc]: bad.append(f"{path}:{i}: no section \"{sec}\" in {doc}")
if bad:
    print("\n".join(bad)); print("FAIL  a citation points at nothing"); sys.exit(1)
print("ok    every rule and section cited exists")
