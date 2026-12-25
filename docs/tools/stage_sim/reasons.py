import re,glob,collections,sys
for pre in sys.argv[1:]:
    ok=0;tot=0;C=collections.Counter();L=collections.defaultdict(collections.Counter);st=collections.Counter()
    for f in glob.glob(f'/home/claude/work/h/{pre}_*.txt'):
        n=f.split(pre+'_')[1][:-4]
        for lab,o,r in re.findall(r'SPOT (.*?) x\S+ y\S+ ok(\d+) (.*)',open(f).read()):
            tot+=1
            if int(o)>=20: ok+=1; st[n]+=1; continue
            q=sorted(((int(b),a) for a,b in re.findall(r'r(\d+):(\d+)',r)),reverse=True); k='r'+q[0][1] if q else 'side'; C[k]+=1; L[k][lab]+=1
    print(pre,'spots',tot,'working',ok,'stages with <2 working',sum(1 for f in glob.glob(f'/home/claude/work/h/{pre}_*.txt') if st[f.split(pre+'_')[1][:-4]]<2),C.most_common())
    for k,_ in C.most_common(6): print('  ',k,L[k].most_common(9))
