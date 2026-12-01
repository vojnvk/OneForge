# calamus (Ornithe) intermediary -> SRG over the constant pool.
import zipfile,io,json,os,re,struct,sys,collections,glob,time
R=os.path.expandvars(r'%APPDATA%/Polyfrost/OneClient')
CAL=R+'/metadata/libraries/net/ornithemc/calamus-intermediary-gen2/1.8.9/calamus-intermediary-gen2-1.8.9.jar'
SRG='tools/joined.srg'
sC,sF,sM={},{},{}
for l in open(SRG):
    p=l.split()
    if p[0]=='CL:': sC[p[1]]=p[2]
    elif p[0]=='FD:': sF[p[1]]=p[2].rsplit('/',1)[1]
    elif p[0]=='MD:': sM[p[1]+' '+p[2]]=p[3].rsplit('/',1)[1]
DESC=collections.defaultdict(set); O2I={}
CLS={}; MEM=collections.defaultdict(dict); SIMPLE={}; KNOWN=set()
for l in zipfile.ZipFile(CAL).read('mappings/mappings.tiny').decode().splitlines()[1:]:
    p=l.split('\t')
    if p[0]=='CLASS':
        KNOWN.add(p[2]); O2I[p[1]]=p[2]
        if p[1] in sC:
            CLS[p[2]]=sC[p[1]]
            t=re.findall(r'C_\d+$',p[2])
            if t: SIMPLE[t[0]]=re.split(r'[/$]',sC[p[1]])[-1]
    elif p[0]=='FIELD':
        KNOWN.add(p[4]); s=sF.get(p[1]+'/'+p[3])
        if s: MEM[p[4]].setdefault(s,[]).append(p[1])
    elif p[0]=='METHOD':
        KNOWN.add(p[4]); s=sM.get(p[1]+'/'+p[3]+' '+p[2])
        if s: MEM[p[4]].setdefault(s,[]).append(p[1]); DESC[p[4],s].add((p[1],p[2]))
AWS={k:v['aw'] for k,v in json.load(open('sel.json')).items()} if os.path.exists('sel.json') else {}
IDENT=re.compile(r'net([/.])minecraft[/.](?:unmapped[/.]C_\d+(?:\$\w+)*|(?:[a-z]+[/.])*[A-Z][\w]*(?:\$\w+)*)')
MTOK=re.compile(r'(?<![A-Za-z0-9$])(?:m|f)_\d{6,}(?!\w)')
CTOK=re.compile(r'(?<![\w/.$])C_\d{6,}(?!\w)')
prob=collections.Counter(); where=collections.defaultdict(set)
def cls(n):
    suf=''; o=n
    while True:
        if o in CLS: return CLS[o]+suf
        k=o.rfind('$')
        if k<0: return None
        suf=o[k:]+suf; o=o[:k]
CUR=[b'']
def pick(tok,opts,ctx):
    sc={}
    for s in opts:
        n=0
        for own,desc in DESC[tok,s]:
            for c,w in [(own,2)]+[(x,3) for x in re.findall(r'L([^;]+);',desc)]:
                c=O2I.get(c,c)
                if c.split('/')[-1].encode() in CUR[0]: n=max(n,w) if w==2 else n+w
            d2=re.sub(r'L([^;]+);',lambda m:'L'+O2I.get(m[1],m[1])+';',desc).encode()
            if d2 in CUR[0]: n+=10
            if b'C_88014908' in CUR[0] and b'C_99660737' not in CUR[0] and own in('fj','bcy'): n+=20
        sc[s]=n
    r=sorted(sc.items(),key=lambda x:-x[1])
    if r[0][1]==r[1][1]:
        k='ambiguous '+tok+' '+str(sc); prob[k]+=1; where[k].add(ctx)
    return r[0][0]
def fixname(text,ctx):
    if 'net' in text and 'minecraft' in text:
        def f(m):
            sep=m[1]; raw=m[0].replace('.','/')
            r=cls(raw)
            if r is None:
                if 'C_' in raw: prob['class '+raw]+=1; where['class '+raw].add(ctx)
                return m[0]
            return r.replace('/',sep)
        text=IDENT.sub(f,text)
    if '_' in text:
        def g(m):
            s=MEM.get(m[0])
            if not s:
                k=('nosrg ' if m[0] in KNOWN else 'unknown ')+m[0]; prob[k]+=1; where[k].add(ctx); return m[0]
            if len(s)>1: return pick(m[0],s,ctx)
            return next(iter(s))
        text=MTOK.sub(g,text)
        text=CTOK.sub(lambda m: SIMPLE.get(m[0],m[0]),text)
    return text
NEED=(b'minecraft',b'm_',b'f_',b'C_')
def convclass(b,ctx):
    if not any(x in b for x in NEED): return b
    CUR[0]=b
    n=struct.unpack_from('>H',b,8)[0]; out=[b[:10]]; i=1; p=10
    while i<n:
        t=b[p]
        if t==1:
            ln=struct.unpack_from('>H',b,p+1)[0]; raw=b[p+3:p+3+ln]
            if any(x in raw for x in NEED):
                try: s=raw.decode('utf8')
                except UnicodeDecodeError: s=None
                if s is not None:
                    raw=fixname(s,ctx).encode('utf8')
            out.append(b'\x01'+struct.pack('>H',len(raw))+raw); p+=3+ln
        else:
            sz={3:5,4:5,5:9,6:9,7:3,8:3,9:5,10:5,11:5,12:5,15:4,16:3,17:5,18:5,19:3,20:3}[t]
            out.append(b[p:p+sz]); p+=sz
            if t in (5,6): i+=1
        i+=1
    out.append(b[p:]); return b''.join(out)
def convjar(src,dst,mc=False):
    zi=zipfile.ZipFile(src); base=os.path.basename(src); seen=set(); AW=AWS.get(base[:-4])
    with zipfile.ZipFile(dst,'w',zipfile.ZIP_DEFLATED,compresslevel=1) as zo:
        for e in zi.namelist():
            if e.endswith('/') or e in seen or e.endswith('.jar') or re.match(r'META-INF/[^/]+\.(SF|RSA|DSA)$',e) or e.endswith('module-info.class') or e.startswith('META-INF/versions/'): continue
            seen.add(e); d=zi.read(e); name=e
            if e.endswith('.class') and d[:4]==b'\xca\xfe\xba\xbe':
                d=convclass(d,base+':'+e)
                if mc: name=(cls(e[:-6]) or e[:-6])+'.class'
            elif e==AW or e.endswith(('.json','.json5','.classtweaker','.accesswidener')):
                try:
                    t=d.decode('utf8'); u=fixname(t,base+':'+e)
                    if 'compatibilityLevel' in u:
                        u=re.sub(r'("compatibilityLevel"\s*:\s*")JAVA_[0-9]+',lambda m:m[1]+'JAVA_8',u)
                    if not e.endswith(('json','json5')): u=re.sub(r'^((?:classTweaker|accessWidener)[ 	]+v[0-9][ 	]+)[a-z]+',lambda m:m[1]+'named',u)
                    d=u.encode('utf8')
                except UnicodeDecodeError: pass
            zo.writestr(name,d)
if __name__=='__main__':
    t=time.time(); os.makedirs('ren',exist_ok=True)
    convjar(R+'/.minecraft/.fabric/remappedJars/minecraft-1.8.9-0.20.1/client-intermediary.jar','client-srg.jar',True)
    print('client',round(time.time()-t,1),len(prob)); prob.clear(); where.clear()
    ids=json.load(open(sys.argv[1])) if len(sys.argv)>1 else [os.path.basename(x)[:-4] for x in glob.glob('in/*.jar')]
    for k in ids: 
        if os.path.exists('in/%s.jar'%k): convjar('in/%s.jar'%k,'ren/%s.jar'%k)
    print('jars',len(ids),round(time.time()-t,1))
    c=collections.Counter(k.split()[0] for k in prob); print(dict(c))
    json.dump({k:sorted(v) for k,v in where.items()},open('problems.json','w'),indent=0)
    for k in sorted(prob): print(k,prob[k],sorted({w.split(':')[0] for w in where[k]})[:4], sorted(where[k])[0].split('/')[-1])
