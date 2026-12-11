"""Every kit declaration a screen or the app uses is imported: Kotlin needs it, and only the real build would say so."""
import os, re, sys

KIT = 'app/src/main/kotlin/sched/app/kit'
USERS = ['app/src/main/kotlin/sched/app/ui', 'app/src/main/kotlin/sched/app', 'app/src/test/kotlin/sched/app']
DECL = re.compile(r'^(?:@Composable\s+)?(?:suspend |inline |internal )?(?:fun|class|data class|object|enum class|sealed interface|interface)\s+'
                  r'(?:<[^>]+>\s*)?(?:([A-Za-z]+)\.)?([A-Za-z_]\w*)', re.M)

names, extensions = set(), set()
for f in os.listdir(KIT):
    for m in DECL.finditer(open(os.path.join(KIT, f)).read()):
        (extensions if m.group(1) else names).add(m.group(2))

bad = []
for d in USERS:
    for f in sorted(os.listdir(d)):
        if not f.endswith('.kt'):
            continue
        path = os.path.join(d, f)
        s = open(path).read()
        imported = set(re.findall(r'^import sched\.app\.kit\.(\w+)', s, re.M))
        own = set(m.group(2) for m in DECL.finditer(s))
        body = '\n'.join(l for l in s.split('\n') if not l.startswith(('import', 'package')))
        body = re.sub(r'"(?:[^"\\]|\\.)*"', '""', body)
        for n in sorted(names - imported - own):
            if re.search(r'(?<![\w.])' + n + r'\s*[({<]', body):
                bad.append(f'{path}: {n}')
        for n in sorted(extensions - imported - own):
            if re.search(r'\.' + n + r'\s*[({]', body):
                bad.append(f'{path}: .{n}')
if bad:
    print('FAIL  used from the kit without an import:\n      ' + '\n      '.join(bad))
    sys.exit(1)
print('ok    every kit declaration used is imported')
