"""A trailing { } block goes to a function's last parameter. Fails when an app function whose last parameter is not a
function is called with one: the block then lands on the wrong parameter (Compose cannot be compiled outside CI)."""
import glob, re, sys

def close(s, i):
    d = 1
    while d and i < len(s):
        d += (s[i] == '(') - (s[i] == ')'); i += 1
    return i

def split(params):
    parts, buf, depth = [], '', 0
    for i, c in enumerate(params):
        depth += (c in '(<') - (c == ')' or (c == '>' and params[i - 1] != '-'))
        if c == ',' and depth == 0: parts.append(buf); buf = ''
        else: buf += c
    return [p.strip() for p in parts + [buf] if p.strip()]

src = {f: open(f).read() for f in glob.glob(sys.argv[1] + '/**/*.kt', recursive=True)}
takes = {}
for s in src.values():
    for m in re.finditer(r'fun (?:<[^>]+> )?([A-Z]\w*)\(', s):
        parts = split(s[m.end():close(s, m.end()) - 1])
        if parts: takes.setdefault(m.group(1), []).append('->' in parts[-1])
bad = []
for f, s in src.items():
    for m in re.finditer(r'\b([A-Z]\w*)\(', s):
        # A declaration ("fun Name(", "fun <T> Name(") is not a call.
        if m.group(1) not in takes or any(takes[m.group(1)]) or re.search(r'fun (<[^>]+> )?$', s[max(0, m.start() - 40):m.start()]): continue
        if re.match(r'\s*\{', s[close(s, m.end()):]): bad.append(f"{f}:{s.count(chr(10), 0, m.start()) + 1} {m.group(1)}")
if bad: print('\n'.join(bad))
sys.exit(1 if bad else 0)
