# Runs the whole conversion: setup -> collect -> rename -> downgrade -> core -> Pylon -> dist.
import os, subprocess, sys
W = os.path.dirname(os.path.abspath(__file__))
os.chdir(W)
def step(*a):
    print('==', *a, flush=True)
    subprocess.run([sys.executable, '-I', *a], check=True)
step('setup.py')
step('collect.py')
step('rename.py')
step('down.py', 'mods.json')
os.makedirs('dist', exist_ok=True)
step('gen_logx.py')
step('build_core.py')
step('pylon.py')
step('dist.py', 'mods.json')
print('done, now close the game and run: python -I install.py')
