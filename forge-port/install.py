# Installs the converted OneClient into the "1.8.9 Forge" instance. "install.py undo" puts the instance back.
import sqlite3, os, sys, glob, json, hashlib, shutil, datetime
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
DB, OUT = R + '/user_data.db', R + '/oneclient-forge'
SAVE = OUT + '/undo.json'
NAME = '1.8.9 Forge'
c = sqlite3.connect(DB, timeout=20)
cid = c.execute("select id from clusters where name=?", (NAME,)).fetchone()[0]
if len(sys.argv) > 1 and sys.argv[1] == 'undo':
    s = json.load(open(SAVE))
    c.execute('delete from cluster_artifacts where cluster_id=?', (cid,))
    for r in s['rows']: c.execute('insert into cluster_artifacts values (%s)' % ','.join('?' * len(r)), r)
    c.execute('update setting_profiles set launch_args=? where name=?', (s['args'], NAME))
    c.commit(); print('restored', len(s['rows']), 'rows'); raise SystemExit
os.makedirs(OUT, exist_ok=True)
MIXIN = W + '/dist/!mixinbooter-12.5.jar'
if not os.path.exists(MIXIN) and not c.execute("select 1 from cluster_artifacts where cluster_id=? and cluster_file_name='!mixinbooter-12.5.jar'", (cid,)).fetchone():
    raise SystemExit('Add !mixinbooter-12.5.jar to the 1.8.9 Forge instance in the launcher first.')
rows = c.execute('select * from cluster_artifacts where cluster_id=?', (cid,)).fetchall()
args = c.execute('select launch_args from setting_profiles where name=?', (NAME,)).fetchone()[0]
if not os.path.exists(SAVE):
    json.dump({'rows': rows, 'args': args}, open(SAVE, 'w'), indent=1)
    b = sqlite3.connect(OUT + '/user_data.before-oneclient.db'); c.backup(b); b.close()
for d in ('jars', 'boot'):
    shutil.rmtree(OUT + '/' + d, ignore_errors=True); os.makedirs(OUT + '/' + d)
for f in glob.glob(W + '/dist/jars/*.jar'): shutil.copy(f, OUT + '/jars')
boot = [shutil.copy(f, OUT + '/boot') for f in [W + '/tools/asm-all-5.2.jar'] + sorted(glob.glob(W + '/boot/*.jar'))]
boot = [(OUT + '/boot/' + os.path.basename(f)).replace('/', '\\') for f in boot]
now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%S.%f') + '00Z'
def link(src, name):
    h = hashlib.sha1(open(src, 'rb').read()).hexdigest()
    rel = 'metadata/packages/mods/local/imported/%s/%s' % (h[:16], name)
    os.makedirs(os.path.dirname(R + '/' + rel), exist_ok=True); shutil.copy(src, R + '/' + rel)
    c.execute('insert or ignore into artifacts values (?,0,?,?,?)', (h, rel, name, os.path.getsize(src)))
    c.execute('delete from cluster_artifacts where cluster_id=? and (cluster_file_name=? or hash=?)', (cid, name, h))
    c.execute('insert into cluster_artifacts values (?,?,?,1,null,null,null,null,2,?)', (cid, h, name, now))
c.execute("update cluster_artifacts set enabled=0 where cluster_id=? and cluster_file_name<>'!mixinbooter-12.5.jar'", (cid,))
c.execute("update cluster_artifacts set enabled=1 where cluster_id=? and cluster_file_name='!mixinbooter-12.5.jar'", (cid,))
if os.path.exists(MIXIN): link(MIXIN, '!mixinbooter-12.5.jar')
link(W + '/dist/OneClientForge.jar', 'OneClientForge.jar')
link(W + '/dist/pylon-0.3.0.jar', 'pylon-0.3.0.jar')
a = '-Xbootclasspath/a:%s -Docforge.dir=%s' % (';'.join(boot), OUT.replace('/', '\\'))
c.execute('update setting_profiles set launch_args=? where name=?', (a, NAME))
c.commit()
print(a)
print('enabled', [r[0] for r in c.execute('select cluster_file_name from cluster_artifacts where cluster_id=? and enabled=1', (cid,))])
print('jars', len(glob.glob(OUT + '/jars/*.jar')), 'MB', sum(os.path.getsize(f) for f in glob.glob(OUT + '/*/*.jar')) >> 20)
