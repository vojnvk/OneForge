# Picks the exact jars Fabric loaded (from its log) out of the mods folder and nested jars.
import zipfile,io,json,os,glob,re,hashlib,collections,pickle
R=os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient')
log=open(R+'/clusters/1.8.9 Fabric/cluster-output.log',encoding='utf8',errors='replace').read()
i=re.search(r'Loading \d+ mods:',log).start(); want={}
for l in log[i:].splitlines()[1:]:
    if re.match(r'^[^\s]',l): break
    t=l.strip(' 	|\/-').split()
    if len(t)<2: continue
    m=[None,t[0],t[1]]
    want[m[1]]=m[2]
print('loaded',len(want))
cand=collections.defaultdict(list)
def walk(data,name):
    try: z=zipfile.ZipFile(io.BytesIO(data))
    except Exception: return
    n=z.namelist()
    if 'fabric.mod.json' in n:
        try:
            j=json.loads(z.read('fabric.mod.json').decode('utf8'),strict=False)
            if isinstance(j,list): j=j[0]
            cand[j['id']].append((j.get('version'),name,data,j,set(n)))
        except Exception as e: print('bad',name,e)
    for x in n:
        if x.endswith('.jar'): walk(z.read(x),name+'!'+x.split('/')[-1])
for f in sorted(glob.glob(R+'/clusters/1.8.9 Fabric/mods/*.jar')): walk(open(f,'rb').read(),os.path.basename(f))
sel={}; miss=[]
for k,v in want.items():
    c=[x for x in cand.get(k,[]) if x[0]==v] 
    if not c: 
        if cand.get(k): miss.append((k,v,[x[0] for x in cand[k]]))
        else: miss.append((k,v,None))
        continue
    sel[k]=c[0]
print('selected',len(sel)); print('missing',miss)
os.makedirs('in',exist_ok=True)
for f in glob.glob('in/*.jar'): os.remove(f)
for k,(v,name,data,j,n) in sel.items(): open('in/'+k+'.jar','wb').write(data)
json.dump({k:{'version':x[0],'src':x[1],'ep':x[3].get('entrypoints'),'mixins':x[3].get('mixins'),'aw':x[3].get('accessWidener'),'dep':x[3].get('depends')} for k,x in sel.items()},open('sel.json','w'),indent=1)
