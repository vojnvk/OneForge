# Starts Forge 1.8.9 in its own test folder (never the user's instance) and watches the log.
import glob, json, os, subprocess, sys, time, shutil
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
L = R + '/metadata/libraries/'
secs = int(sys.argv[1]) if len(sys.argv) > 1 else 90
busy = subprocess.run(['tasklist', '/FI', 'IMAGENAME eq javaw.exe', '/NH'], capture_output=True, text=True).stdout
if any('javaw.exe' in l and os.environ.get('OK_PID', 'x') not in l.split() for l in busy.splitlines()):
    print('A game is already running, not starting a test.'); raise SystemExit(2)
G = W + '/game'
os.makedirs(G + '/mods', exist_ok=True)
fg = json.load(open(glob.glob(R + '/metadata/versions/1.8.9-11.15.1.2318/*.json')[0]))
cp = [R + '/metadata/versions/1.8.9-11.15.1.2318/1.8.9-11.15.1.2318.jar']
for l in fg['libraries']:
    p = l['name'].split(':')
    if p[2].startswith(('2.9.4+legacy', '2.9.2')) or '-platform' in p[1]: continue
    cp += [f for f in glob.glob(L + p[0].replace('.', '/') + '/' + p[1] + '/' + p[2] + '/*.jar') if 'natives' not in f]
JAVA = R + '/metadata/java/mojang-windows-x64-jre-legacy-8u51-cacert462b08/bin/java.exe'
boot = [W + '/tools/asm-all-5.2.jar'] + glob.glob(W + '/boot/*.jar')
cmd = [JAVA, '-Djava.library.path=' + R + '/metadata/natives/1.8.9-11.15.1.2318', '-Xmx4G', '-XX:+UseG1GC',
       '-Xbootclasspath/a:' + ';'.join(boot), '-Docforge.dir=' + W + '/dist'] + [a for a in sys.argv[2:]] + ['-cp', ';'.join(cp),
       'net.minecraft.launchwrapper.Launch', '--username', 'DevTest', '--version', '1.8.9', '--gameDir', G, '--assetsDir', R + '/metadata/assets', '--assetIndex', '1.8',
       '--uuid', '0' * 32, '--accessToken', os.environ.get('TOK', '0'), '--userProperties', '{}', '--userType', 'legacy',
       '--tweakClass', 'net.minecraftforge.fml.common.launcher.FMLTweaker', '--width', '854', '--height', '480']
log = W + '/game.log'
with open(log, 'w') as o:
    p = subprocess.Popen(cmd, cwd=G, stdout=o, stderr=subprocess.STDOUT)
    t = time.time(); open(W + '/game.pid', 'w').write(str(p.pid))
    while time.time() - t < secs and p.poll() is None: time.sleep(1)
    if p.poll() is None:
        print('ALIVE after', secs, 's, pid', p.pid)
        if os.path.exists(W + '/shot.py'): subprocess.run([sys.executable, '-I', W + '/shot.py', str(p.pid), W + '/shot.png'])
        if '-keep' not in sys.argv: p.kill()
    else: print('EXIT', p.returncode, 'after', round(time.time() - t), 's')
