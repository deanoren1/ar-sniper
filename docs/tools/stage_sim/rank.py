import glob,re
R=[]
for f in glob.glob('/home/claude/work/h/out_*.txt'):
    t=open(f).read(); m=re.search(r'spawned (\d+) \{(.*?)\} openShare (\d+)%.*?<13% (\d+) <20% (\d+) <30% (\d+) more (\d+)',t); n=f.split('out_')[1][:-4]
    if not m: print('BAD',n,t[-160:].replace('\n',' ')); continue
    k=dict((a,int(b)) for a,b in re.findall(r'(\w+)=(\d+)',m[2])); tot=int(m[1])
    R.append((n,int(m[3]),int(m[4]),round((k.get('Edge',0)+k.get('Leap',0))*100/tot),len(re.findall(r':\d+ h',t)),k))
print(len(R),'stages')
for r in sorted(R):
    p=[a for a,c in (('mostly-hiding',r[1]<35),('tiny',r[2]>45),('no-sides',r[3]<10),('no-hideouts',r[4]==0)) if c]
    if p: print(r[0],p,'open%d tiny%d side%d hide%d'%r[1:5],r[5])
