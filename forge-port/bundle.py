# Appends the converted mods to the launcher: bundle.py <launcher.exe> <pack folder> <out.exe>
# The pack folder holds dist/, boot/ and tools/ as OneForge-mods.zip does.
import glob, hashlib, os, shutil, sys, zipfile
exe, pack, out = sys.argv[1:4]
files = []
def add(pattern, to):
    for f in sorted(glob.glob(glob.escape(pack) + '/' + pattern)): files.append((f, 'oneforge/%s/%s' % (to, os.path.basename(f))))
add('dist/jars/*.jar', 'jars')
add('dist/*.jar', 'mods')
add('boot/*.jar', 'boot')
add('tools/asm-all-5.2.jar', 'boot')
count = lambda d: sum(n.startswith('oneforge/%s/' % d) for _, n in files)
if count('jars') < 100 or count('mods') != 3 or count('boot') != 4: raise SystemExit('incomplete pack: %s' % {d: count(d) for d in ('jars', 'mods', 'boot')})
h = hashlib.sha256()
for f, n in files:
    h.update(n.encode()); h.update(hashlib.sha256(open(f, 'rb').read()).digest())
shutil.copyfile(exe, out)
with zipfile.ZipFile(out, 'a', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
    for f, n in files: z.write(f, n)
    z.writestr('oneforge/pack.id', h.hexdigest())
print('pack', h.hexdigest()[:12], len(files), 'files,', os.path.getsize(out) >> 20, 'MB')
