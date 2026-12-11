"""BLUEPRINT: proof. Compares this run's screenshots with the last run's, so a change in how something looks is seen, not missed.

Usage: shots_diff.py PREVIOUS NEW OUT. Writes OUT/report.md, and for each changed state a before | after | difference image.
Informational: it lists, it never fails the build.
"""
import os, sys
from PIL import Image, ImageChops

prev, new, out = sys.argv[1:4]
os.makedirs(out, exist_ok=True)

def find(root):
    pngs = {}
    for d, _, files in os.walk(root):
        for f in files:
            if f.endswith(".png"): pngs[f] = os.path.join(d, f)
    return pngs

before, after = find(prev), find(new)
changed, added = [], sorted(set(after) - set(before))
removed = sorted(set(before) - set(after))
for name in sorted(set(after) & set(before)):
    a, b = Image.open(before[name]).convert("RGB"), Image.open(after[name]).convert("RGB")
    if a.size != b.size:
        changed.append((name, 1.0)); continue
    mask = ImageChops.difference(a, b).convert("L").point(lambda v: 255 if v > 24 else 0)
    moved = mask.histogram()[255] / (a.size[0] * a.size[1])
    if moved > 0.001:
        changed.append((name, moved))
        marked = Image.composite(Image.new("RGB", b.size, (255, 0, 80)), b, mask)
        sheet = Image.new("RGB", (a.size[0] * 3, a.size[1]), "white")
        for i, im in enumerate((a, b, marked)): sheet.paste(im, (i * a.size[0], 0))
        sheet.save(os.path.join(out, name), optimize=False)

lines = ["# Screenshots against the last run", ""]
if not before: lines.append("No earlier run to compare with: this run is the first kept one.")
lines += [f"- changed: `{n}` ({m:.1%} of the screen)" for n, m in changed]
lines += [f"- new: `{n}`" for n in added] + [f"- gone: `{n}`" for n in removed]
if before and not (changed or added or removed): lines.append("Nothing changed.")
open(os.path.join(out, "report.md"), "w").write("\n".join(lines) + "\n")
print("\n".join(lines))
