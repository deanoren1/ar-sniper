import glob,os,subprocess,sys,collections,gzip,shutil,struct,numpy as np
sh,n=int(sys.argv[1]),int(sys.argv[2])
P=sorted(glob.glob('app/src/main/assets/journey/[!l]*/s*_photo.jpg'))[::3][sh::n]
for k in ('a','b'):
    for p in P:
        q=f'{k}/{p}'; os.makedirs(os.path.dirname(q),exist_ok=True); shutil.copy(p,q)
    subprocess.run([sys.executable,os.path.abspath('docs/gen/analyze.py'),os.path.abspath({'a':'p.tflite','b':'tips8.sbp.tflite'}[k])],cwd=k,env={**os.environ,'ONLY':'*'},stdout=subprocess.DEVNULL)
def spots(k,p):
    d=f'w_{k}/{p}'; os.makedirs(d+'/analysis_cache',exist_ok=True)
    open(d+'/analysis_cache/k.bin','wb').write(gzip.open(f'{k}/{p[:-4]}.bin.gz').read()); shutil.copy(p[:-4]+'.sam2.bin',d+'/sam2_k.bin')
    o=subprocess.run(['java','-cp','sim.jar','SpotDumpKt',d,p],capture_output=True,text=True); R={}
    for l in o.stdout.splitlines():
        f=l.split()
        if f[0]=='SPOT': R.setdefault(f[1],[]).append((f[2],float(f[3]),float(f[4]),f[7]))
    if not R: print('ERR',p,o.stderr[-300:])
    return R
def lab(k,p):
    b=gzip.open(f'{k}/{p[:-4]}.bin.gz').read(); _,w,h,_=struct.unpack('>iiii',b[:16]); return np.frombuffer(b,np.uint8,w*h,16)
T=collections.Counter()
for p in P:
    a,b=spots('a',p),spots('b',p)
    A=[x for v in a.values() for x in v];B=[x for v in b.values() for x in v]
    near=lambda x,Y:any(abs(x[1]-y[1])<.04 and abs(x[2]-y[2])<.06 for y in Y)
    s=float((lab('a',p)==lab('b',p)).mean()); r=(len(a),len(b),len(A),len(B),sum(near(x,B) for x in A),sum(near(x,A) for x in B))
    print('RES',p.split('journey/')[1],'same %.3f'%s,'spots',r[0],r[1],'places',r[2],r[3],'old found in new',r[4],'new found in old',r[5],flush=True)
