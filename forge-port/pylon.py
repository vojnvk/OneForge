# in/pylon.jar + LWJGL 2's Display fields -> dist/pylon-0.3.0.jar
import os, subprocess
W = os.path.dirname(os.path.abspath(__file__)).replace(os.sep, '/')
R = os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient').replace('\\', '/')
JB = R + '/metadata/java/microsoft-jdk-25.0.5.1-windows-x64/jdk-25.0.5.1+2/bin/'
ASM = W + '/tools/asm-all-5.2.jar'
out = W + '/post/pylonout'
os.makedirs(out, exist_ok=True)
subprocess.run([JB + 'javac.exe', '-nowarn', '-d', out, '-cp', ASM, W + '/post/PylonDisplay.java'], check=True)
subprocess.run([JB + 'java.exe', '-cp', out + ';' + ASM, 'PylonDisplay', W + '/in/pylon.jar', W + '/dist/pylon-0.3.0.jar'], check=True)
