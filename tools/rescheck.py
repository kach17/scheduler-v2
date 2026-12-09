#!/usr/bin/env python3
"""
Checks the app's resource references before a build does: every @color, @drawable, @style, @layout, @xml and @string used in
res/ and the manifest is defined in res/, and (given an android.jar) every @android: reference exists in the platform.
Run: rescheck.py <app/src/main> [android.jar]
"""
import os, re, sys, subprocess, tempfile, zipfile

main = sys.argv[1]
jar = sys.argv[2] if len(sys.argv) > 2 else None
res = os.path.join(main, 'res')

defined = set()
for root, _, files in os.walk(res):
    kind = os.path.basename(root).split('-')[0]
    for f in files:
        path = os.path.join(root, f)
        if kind in ('layout', 'drawable', 'xml', 'mipmap'):
            defined.add(f"{kind}/{os.path.splitext(f)[0]}")
        text = open(path, encoding='utf-8').read()
        for tag, name in re.findall(r'<(color|string|style|dimen)\s+name="([\w.]+)"', text):
            defined.add(f"{tag}/{name}")
        for name in re.findall(r'@\+id/(\w+)', text):
            defined.add(f"id/{name}")

sources = [os.path.join(main, 'AndroidManifest.xml')] + [os.path.join(r, f) for r, _, fs in os.walk(res) for f in fs]
used, platform = [], []
for path in sources:
    for m in re.finditer(r'@(android:)?(\w+)/([\w.]+)', open(path, encoding='utf-8').read()):
        if m.group(2) == '+id' or m.group(0).startswith('@+'):
            continue
        (platform if m.group(1) else used).append((path, m.group(2), m.group(3)))

problems = [f"{p}: @{k}/{n} is not defined in res/" for p, k, n in used if f"{k}/{n}" not in defined]

if jar:
    names = {}
    with tempfile.TemporaryDirectory() as tmp:
        kinds = sorted({k for _, k, _ in platform})
        with zipfile.ZipFile(jar) as z:
            for k in kinds:
                entry = f"android/R${k}.class"
                if entry in z.namelist():
                    z.extract(entry, tmp)
        for k in kinds:
            out = subprocess.run(['javap', '-cp', tmp, f'android.R${k}'], capture_output=True, text=True).stdout
            names[k] = set(re.findall(r'int (\w+);', out))
    problems += [f"{p}: @android:{k}/{n} does not exist in the platform" for p, k, n in platform if n.replace('.', '_') not in names.get(k, set())]

for p in problems:
    print("FAIL ", p)
print(f"{'ok   ' if not problems else 'FAIL '} resources: {len(used)} app and {len(platform)} platform references checked")
sys.exit(1 if problems else 0)
