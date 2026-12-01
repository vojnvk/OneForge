# Compiles the Forge-side core and packs it with Fabric loader's API classes.
import glob, os, subprocess, zipfile, shutil
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
L = R + '/metadata/libraries/'
JB = R + '/metadata/java/microsoft-jdk-25.0.5.1-windows-x64/jdk-25.0.5.1+2/bin/'
FL = L + 'net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1.jar'
MB = glob.glob(R + '/.minecraft/mods/!mixinbooter-12.5.jar') or glob.glob(os.path.expandvars(r'%LOCALAPPDATA%') + '/Temp/claude/*/*/scratchpad/deps/*ixin*ooter*.jar')
cp = [W + '/client-srg.jar', W + '/in/pylon.jar', FL, MB[0], L + 'net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar', W + '/tools/asm-all-5.2.jar',
      L + 'org/apache/logging/log4j/log4j-api/2.0-beta9/log4j-api-2.0-beta9.jar', L + 'org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar', L + 'com/google/code/gson/gson/2.2.4/gson-2.2.4.jar']
out = W + '/core/out'
shutil.rmtree(out, ignore_errors=True); os.makedirs(out)
src = [f.replace('\\', '/') for f in glob.glob(W + '/core/src/**/*.java', recursive=True)]
r = subprocess.run([JB + 'javac.exe', '--release', '8', '-Xlint:-options', '-nowarn', '-d', out, '-cp', ';'.join(cp)] + src, capture_output=True, text=True)
print(r.stdout[-3000:], r.stderr[-3000:])
if r.returncode: raise SystemExit(1)
os.makedirs(W + '/dist', exist_ok=True)
mani = 'Manifest-Version: 1.0\r\nTweakClass: ocforge.tweak.OCTweaker\r\nTweakOrder: 10\r\nForceLoadAsMod: false\r\n\r\n'
seen = set()
with zipfile.ZipFile(W + '/dist/OneClientForge.jar', 'w', zipfile.ZIP_DEFLATED) as z:
    z.writestr('META-INF/MANIFEST.MF', mani)
    for f in glob.glob(out + '/**/*.class', recursive=True):
        n = os.path.relpath(f, out).replace('\\', '/'); seen.add(n); z.write(f, n)
    z.writestr('META-INF/services/org.slf4j.spi.SLF4JServiceProvider', 'ocforge.slf4j.Provider')
    fl = zipfile.ZipFile(FL)
    for n in fl.namelist():
        if not n.endswith('.class') or n in seen: continue
        if not n.startswith('net/fabricmc/'): continue
        if n.startswith('net/fabricmc/loader/impl/FabricLoaderImpl'): continue
        z.writestr(n, fl.read(n))
print('core ok', os.path.getsize(W + '/dist/OneClientForge.jar'))
