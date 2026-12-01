# Finds references that will not resolve on Forge + Java 8.
import zipfile, glob, struct, collections, os, sys, json
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
L = R + '/metadata/libraries/'
ids = json.load(open(sys.argv[1])) if len(sys.argv) > 1 and sys.argv[1] != '-' else None

def parse(b, body=True):
    n = struct.unpack_from('>H', b, 8)[0]; P = [None] * n; i = 1; p = 10
    while i < n:
        t = b[p]
        if t == 1:
            l = struct.unpack_from('>H', b, p + 1)[0]; P[i] = b[p + 3:p + 3 + l]; p += 3 + l
        elif t in (3, 4): p += 5
        elif t in (5, 6): p += 9; i += 1
        elif t in (7, 8, 16, 19, 20): P[i] = (t, struct.unpack_from('>H', b, p + 1)[0]); p += 3
        elif t in (9, 10, 11, 12, 17, 18): P[i] = (t,) + struct.unpack_from('>HH', b, p + 1); p += 5
        elif t == 15: P[i] = (t, b[p + 1], struct.unpack_from('>H', b, p + 2)[0]); p += 4
        i += 1
    U = lambda k: P[k].decode('utf8', 'replace')
    acc, this, sup, ni = struct.unpack_from('>HHHH', b, p); p += 8
    itf = [U(P[x][1]) for x in struct.unpack_from('>%dH' % ni, b, p)]; p += 2 * ni
    mem = set()
    for k in range(2):
        c = struct.unpack_from('>H', b, p)[0]; p += 2
        for _ in range(c):
            a, nm, d, na = struct.unpack_from('>HHHH', b, p); p += 8
            mem.add((U(nm), U(d)))
            for _ in range(na):
                l = struct.unpack_from('>I', b, p + 2)[0]; p += 6 + l
    name = U(P[this][1]); s = U(P[sup][1]) if sup else None
    refs = []
    if body:
        for x in P:
            if isinstance(x, tuple):
                if x[0] in (9, 10, 11):
                    nt = P[x[2]]; refs.append((U(P[P[x[1]][1]]) if False else U(P[x[1]][1]), U(nt[1]), U(nt[2])))
                elif x[0] == 7: refs.append((U(x[1]), None, None))
    return name, s, itf, mem, refs

DB = {}
def load(f, only=None):
    z = zipfile.ZipFile(f)
    for e in z.namelist():
        if e.endswith('.class') and not e.startswith('META-INF/'):
            k = e[:-6]
            if k in DB: continue
            DB[k] = (z, e)
cache = {}
def get(c):
    if c in cache: return cache[c]
    v = DB.get(c)
    r = None
    if v:
        try: n, s, i, m, _ = parse(v[0].read(v[1]), False); r = (s, i, m)
        except Exception: r = ('java/lang/Object', [], None)
    cache[c] = r; return r
def has(c, n, d):
    r = get(c)
    if r is None: return False
    if r[2] is None: return True
    if (n, d) in r[2]: return True
    if c in ('java/lang/invoke/MethodHandle', 'java/lang/invoke/VarHandle'): return c.endswith('MethodHandle')
    if r[0] and has(r[0], n, d): return True
    return any(has(i, n, d) for i in r[1]) or (r[0] is None and c != 'java/lang/Object' and False)

JR = R + '/metadata/java/mojang-windows-x64-jre-legacy-8u51-cacert462b08/lib/'
fg = json.load(open(glob.glob(R + '/metadata/versions/1.8.9-11.15.1.2318/*.json')[0]))
forge = []
for l in fg['libraries']:
    p = l['name'].split(':')
    if p[2].startswith('2.9.4+legacy') or p[2].startswith('2.9.2'): continue
    forge += glob.glob(L + p[0].replace('.', '/') + '/' + p[1] + '/' + p[2] + '/*.jar')
order = glob.glob(JR + '*.jar') + glob.glob(JR + 'ext/*.jar') + glob.glob(W + '/boot/*.jar') + [W + '/tools/asm-all-5.2.jar', W + '/client-srg.jar'] + forge
order += [W + '/dist/OneClientForge.jar', W + '/in/pylon.jar'] + glob.glob(W + '/extra/*.jar') + glob.glob(R + '/.minecraft/mods/!mixinbooter-12.5.jar')
slice_ = [f for f in glob.glob(W + '/j8/*.jar') if not ids or os.path.basename(f)[:-4] in ids]
for f in order + slice_: load(f)
miss = collections.defaultdict(lambda: collections.defaultdict(set))
for f in slice_:
    z = zipfile.ZipFile(f); b = os.path.basename(f)[:-4]
    for e in z.namelist():
        if not e.endswith('.class') or e.startswith('META-INF/'): continue
        try: n, s, i, m, refs = parse(z.read(e))
        except Exception as x: print('parse', b, e, x); continue
        for o, nm, d in refs:
            if o.startswith('['):
                if nm is not None: continue
                o = o.lstrip('[')
                if not o.startswith('L'): continue
                o = o[1:-1]
            if get(o) is None: miss[o]['<class>'].add(b + ':' + n)
            elif nm and not has(o, nm, d): miss[o][nm + d].add(b + ':' + n)
tot = collections.Counter()
out = open(W + '/link.txt', 'w')
for o in sorted(miss):
    for k, v in sorted(miss[o].items()):
        js = sorted({x.split(':')[0] for x in v})
        out.write('%s %s | %d | %s | %s\n' % (o, k[:110], len(v), ','.join(js)[:120], sorted(v)[0].split(':')[1]))
        tot['/'.join(o.split('/')[:3])] += len(v)
out.close()
print('classes known', len(DB), 'missing owners', len(miss))
for k, v in tot.most_common(60): print(v, k)
