# Downgrades every renamed jar to Java 8 in one jvmdg run with a full classpath.
import glob, os, re, subprocess, sys, json, zipfile
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
JAVA = R + '/metadata/java/microsoft-jdk-25.0.5.1-windows-x64/jdk-25.0.5.1+2/bin/java.exe'
ids = json.load(open(sys.argv[1])) if len(sys.argv) > 1 else None
jars = sorted(x.replace('\\', '/') for x in glob.glob(W + '/ren/*.jar'))
cp = [W + '/client-srg.jar'] + jars
for f in glob.glob(R + '/metadata/libraries/**/*.jar', recursive=True):
    f = f.replace('\\', '/')
    if re.search(r'fabric-loader/0\.20\.1|sponge-mixin|/ow2/asm/asm[^/]*/9|guava/17|gson/2\.10|log4j-(api|core)/2\.19|slf4j|netty-all|commons|authlib|httpc|jopt-simple/5|icu4j|vecmath|fastutil/8\.5\.9|brigadier/1\.3\.11|jna|lwjgl_util|oshi-core/1\.1', f):
        cp.append(f)
cp += glob.glob(W + '/extra/*.jar')
todo = []
for f in jars:
    k = os.path.basename(f)[:-4]
    if ids and k not in ids: continue
    if k == 'pylon': continue
    todo.append(f)
os.makedirs(W + '/j8', exist_ok=True)
import shutil, concurrent.futures as cf
def low(f):
    z = zipfile.ZipFile(f)
    return all(z.read(e)[7] <= 52 for e in z.namelist() if e.endswith('.class'))
os.makedirs(W + '/j8log', exist_ok=True)
def one(f):
    b = os.path.basename(f); out = W + '/j8/' + b
    if os.path.exists(out) and len(sys.argv) > 2 and b[:-4] not in sys.argv[2].split(','): return b, 0, 'kept'
    if os.path.exists(out): os.remove(out)
    if low(f): shutil.copy(f, out); return b, 0, 'copied'
    af = W + '/j8log/' + b + '.args'
    args = ['-Xmx1500M', '-cp', W + '/tools/jvmdg.jar', 'xyz.wagyourtail.jvmdg.cli.Main', '-c', '52', '-nc', '--logLevel', 'warn', 'downgrade', '-t', f, out, '-cp', ';'.join(x for x in cp if x != f)]
    open(af, 'w').write(chr(10).join('"%s"' % x for x in args))
    with open(W + '/j8log/' + b + '.log', 'w') as o:
        r = subprocess.run([JAVA, '@' + af], stdout=o, stderr=subprocess.STDOUT)
    os.remove(af)
    return b, r.returncode, 'down'
todo.sort(key=lambda f: -os.path.getsize(f))
with cf.ThreadPoolExecutor(5) as ex: res = list(ex.map(one, todo))
print('copied', sum(r[2] == 'copied' for r in res), 'downgraded', sum(r[2] == 'down' and r[1] == 0 for r in res), 'failed', [r for r in res if r[1]])
