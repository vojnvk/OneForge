# Builds dist/: post-processes the Java 8 jars of the chosen mods and adds the libraries Forge lacks.
import glob, json, os, shutil, subprocess, sys
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
L = R + '/metadata/libraries/'
JB = R + '/metadata/java/microsoft-jdk-25.0.5.1-windows-x64/jdk-25.0.5.1+2/bin/'
sel = json.load(open(W + '/sel.json'))
ids = json.load(open(sys.argv[1]))
byjar = {}
for k, v in sel.items(): byjar[v['src']] = k
def parent(k):
    s = sel[k]['src']
    return byjar.get(s.rsplit('!', 1)[0], '-') if '!' in s else '-'
J = W + '/dist/jars'
shutil.rmtree(J, ignore_errors=True); os.makedirs(J)
asm = W + '/tools/asm-all-5.2.jar'
os.makedirs(W + '/post/out', exist_ok=True)
subprocess.run([JB + 'javac.exe', '-nowarn', '-d', W + '/post/out', '-cp', asm, W + '/post/Post.java'], check=True)
args = []
for k in ids:
    f = W + '/j8/%s.jar' % k
    if os.path.exists(f): args += [f, J + '/%s.jar' % k, parent(k)]
open(W + '/post.args', 'w').write(chr(10).join('"%s"' % a for a in ['-Dpatches=' + W + '/post/patches.txt', '-Dsoft=' + W + '/post/soft.txt', '-cp', W + '/post/out;' + asm, 'Post'] + args))
subprocess.run([JB + 'java.exe', '@' + W + '/post.args'], check=True)
extra = glob.glob(L + 'it/unimi/dsi/fastutil/8.5.9/*.jar') + glob.glob(L + 'org/slf4j/slf4j-api/2.0.17/*.jar') + glob.glob(L + 'com/mojang/brigadier/1.3.11/*.jar') + glob.glob(W + '/extra/*.jar')
for f in extra: shutil.copy(f, J + '/00-' + os.path.basename(f))
# switch off single mixins that cannot fit Forge
import zipfile, re
drops = [l.strip().split('|') for l in open(W + '/post/drop.txt') if '|' in l]
for f in glob.glob(J + '/*.jar'):
    z = zipfile.ZipFile(f); names = set(z.namelist()); hit = {c for c, m in drops if c in names}
    if not hit: z.close(); continue
    data = [(n, z.read(n)) for n in z.namelist()]; z.close()
    with zipfile.ZipFile(f, 'w', zipfile.ZIP_DEFLATED, compresslevel=1) as o:
        for n, b in data:
            if n in hit:
                t = b.decode('utf8')
                for c, m in drops:
                    if c == n:
                        u = re.sub(r'"%s"\s*,|,?\s*"%s"' % (re.escape(m), re.escape(m)), '', t, count=1)
                        print('dropped' if u != t else 'DROP MISS', c, m); t = u
                b = t.encode('utf8')
            o.writestr(n, b)
# the rest of what a test needs: the core, MixinBooter and Pylon go to mods
M = W + '/game/mods'
shutil.rmtree(M, ignore_errors=True); os.makedirs(M)
shutil.copy(W + '/dist/OneClientForge.jar', M)
shutil.copy(W + '/dist/pylon-0.3.0.jar', M + '/pylon-0.3.0.jar')
shutil.copy(glob.glob(R + '/.minecraft/mods/!mixinbooter-12.5.jar')[0] if glob.glob(R + '/.minecraft/mods/!mixinbooter-12.5.jar') else W + '/extra-mods/!mixinbooter-12.5.jar', M + '/!mixinbooter-12.5.jar')
print('dist', len(glob.glob(J + '/*.jar')), 'jars')
