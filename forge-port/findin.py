import zipfile,glob,sys,os
k=sys.argv[1].encode(); d=sys.argv[2] if len(sys.argv)>2 else 'dist/jars'
for f in glob.glob(d+'/*.jar'):
    z=zipfile.ZipFile(f)
    for e in z.namelist():
        if k in z.read(e): print(os.path.basename(f),e)
