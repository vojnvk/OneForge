# Downloads the tools the conversion needs (checked by SHA-1) and prepares tools/, boot/ and extra/.
import hashlib, io, os, subprocess, urllib.request, zipfile
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars('%APPDATA%/Polyfrost/OneClient').replace(os.sep, '/')
JAVA = R + '/metadata/java/microsoft-jdk-25.0.5.1-windows-x64/jdk-25.0.5.1+2/bin/java.exe'
M = 'https://repo1.maven.org/maven2/'
FILES = [
    ('tools/jvmdg.jar', M + 'xyz/wagyourtail/jvmdowngrader/jvmdowngrader/2.0.1/jvmdowngrader-2.0.1-all.jar', '9fb9d17e2ccf63dc3cbebaa5fe7ab1f6ccacb2ed'),
    ('tools/asm-all-5.2.jar', M + 'org/ow2/asm/asm-all/5.2/asm-all-5.2.jar', '2ea49e08b876bbd33e0a7ce75c8f371d29e1f10a'),
    ('boot/gson-2.10.jar', M + 'com/google/code/gson/gson/2.10/gson-2.10.jar', 'dd9b193aef96e973d5a11ab13cd17430c2e4306b'),
    ('boot/jna.jar', M + 'net/java/dev/jna/jna/5.19.1/jna-5.19.1.jar', None),
    ('boot/jna-platform.jar', M + 'net/java/dev/jna/jna-platform/5.19.1/jna-platform-5.19.1.jar', None),
]
SRG = ('https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp/1.8.9/mcp-1.8.9-srg.zip', '7612cfa7e48787ce5aa989c6c513807d18b31a36')

def get(url, sha1=None):
    b = urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'generic-client'}), timeout=120).read()
    if sha1 is None: sha1 = urllib.request.urlopen(urllib.request.Request(url + '.sha1', headers={'User-Agent': 'generic-client'}), timeout=60).read().decode().split()[0]
    if hashlib.sha1(b).hexdigest() != sha1: raise SystemExit('bad hash: ' + url)
    return b

for d in ('tools', 'boot', 'extra'): os.makedirs(W + '/' + d, exist_ok=True)
for name, url, sha1 in FILES:
    open(W + '/' + name, 'wb').write(get(url, sha1)); print('ok', name)
open(W + '/tools/joined.srg', 'wb').write(zipfile.ZipFile(io.BytesIO(get(*SRG))).read('joined.srg')); print('ok tools/joined.srg')
with zipfile.ZipFile(W + '/tools/jvmdg.jar') as z, zipfile.ZipFile(W + '/extra/jvmdg-exc.jar', 'w', zipfile.ZIP_DEFLATED) as o:
    for n in z.namelist():
        if n.endswith('.class'): o.writestr(n, z.read(n))
print('ok extra/jvmdg-exc.jar')
subprocess.run([JAVA, '-jar', W + '/tools/jvmdg.jar', '-c', '52', '-nc', 'debug', 'downgradeApi', W + '/extra/jvmdg-api-8.jar'], check=True)
print('ok extra/jvmdg-api-8.jar')
