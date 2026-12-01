# Lists mixins into a class: injector, method, at.  usage: targets.py net/minecraft/client/gui/GuiIngame
import glob, os, subprocess, sys, zipfile, re, json
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
JP = R + '/metadata/java/microsoft-jdk-25.0.5.1-windows-x64/jdk-25.0.5.1+2/bin/javap.exe'
t = sys.argv[1].encode(); ids = set(json.load(open(W + '/mods.json')))
for f in sorted(glob.glob(W + '/j8/*.jar')):
    k = os.path.basename(f)[:-4]
    if k not in ids: continue
    z = zipfile.ZipFile(f)
    for e in z.namelist():
        if not e.endswith('.class'): continue
        b = z.read(e)
        if b'org/spongepowered/asm/mixin/Mixin;' not in b or t not in b: continue
        o = subprocess.run([JP, '-p', '-v', '-cp', f, e[:-6].replace('/', '.')], capture_output=True, text=True, errors='replace').stdout
        mx = re.findall(r'org\.spongepowered\.asm\.mixin\.Mixin\(([^)]*)\)', o.replace('\n', ' '))
        if not mx or t.decode() + ';' not in mx[0] and t.decode().replace('/', '.') not in mx[0].replace('"', ' ').split() and t.decode().replace('/', '.') + '"' not in mx[0]: continue
        print('==', k, e[:-6].split('/')[-1], mx[0][:150].strip())
        for blk in re.findall(r'\n  [^\n]*?([\w$]+)\([^\n]*\);\n(.*?)(?=\n  [a-z][^\n]*\);\n|\Z)', o, re.S):
            for a in re.findall(r'(?:injection|injector)[\w.]*\.([A-Z]\w+)\(\s*(.*?)\n\s*\)', blk[1], re.S):
                m = re.findall(r'method=(\[[^\]]*\])', a[1]); at = re.findall(r'value="(\w+)"', a[1]); tg = re.findall(r'target="([^"]+)"', a[1])
                print('    ', a[0], blk[0], m[:1], at[:3], tg[:2])
