import glob,re,sys
def load(pre):
    R={}
    for f in glob.glob(f'/home/claude/work/h/{pre}_*.txt'):
        t=open(f).read(); n=f.split('/'+pre+'_')[1][:-4]
        a=re.search(r'spawned (\d+) \{(.*?)\} openShare (\d+)%.*?<13% (\d+)',t); m=re.search(r'CUT through (\d+)% partly-hidden (\d+)% (.*)',t)
        if a and m:
            k=dict((x,int(y)) for x,y in re.findall(r'(\w+)=(\d+)',a[2])); R[n]=dict(n=int(a[1]),tiny=int(a[4]),side=k.get('Edge',0)+k.get('Leap',0),peek=k.get('Peek',0)+k.get('Emerge',0),cut=int(m[1]),who=m[3][:110])
    return R
A,B=load(sys.argv[1]),load(sys.argv[2])
f=lambda R,k:sum(r[k] for r in R.values())/max(1,len(R))
for k in ('n','tiny','side','peek','cut'): print(k,round(f(A,k),1),'->',round(f(B,k),1))
print('cut>=10',sum(r['cut']>=10 for r in A.values()),'->',sum(r['cut']>=10 for r in B.values()),'stages',len(A),len(B))
print('lost sides/few:',[(n,A[n]['side'],r['side'],A[n]['n'],r['n']) for n,r in B.items() if n in A and (r['side']<8 or r['n']<A[n]['n']*.6)])
for n,r in sorted(B.items(),key=lambda x:-x[1]['cut'])[:12]: print(n,r['cut'],r['who'])
