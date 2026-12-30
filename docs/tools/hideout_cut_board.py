"""Every hiding place with a flat figure cut by the exact mask the game draws (ALPHA lines of stage_sim/SpotDump.kt, outputs in work/h/d2). The quickest way to see if the cut sits on the real edge."""

import sys,cv2,numpy as np,glob,base64,os
J='/home/claude/rel/app/src/main/assets/journey/';out=[]
for F in sorted(glob.glob('/home/claude/work/h/d2/*.txt')):
    w,n=os.path.basename(F)[:-4].split('_')
    f=f'{J}{w}/s{n}_world.jpg'; f=f if os.path.exists(f) else f'{J}{w}/s{n}_photo.jpg'; im=cv2.imread(f); AL={};seen=set()
    T=open(F).read().split('\n')
    for l in T:
        if l.startswith('ALPHA'): q=l.split(); AL[q[1]]=q
    for l in T:
        if not l.startswith('SPOT'): continue
        p=l.split()
        if (p[1],p[2]) in seen: continue
        seen.add((p[1],p[2])); gw,gh=int(p[12]),int(p[13]); W,H=gw*3,gh*3; g=cv2.resize(im,(W,H),interpolation=cv2.INTER_AREA)
        q=AL[p[1]]; ax,ay,aw,ah,sc=map(int,q[2:7]); aa=np.frombuffer(base64.b64decode(q[7]),np.uint8).reshape(ah,aw)/255.; al=np.zeros((H,W),np.float32); al[ay:ay+ah,ax:ax+aw]=aa
        if p[2]=='rise': al=np.maximum.accumulate((al>.75).astype(np.float32)*1.0,0)*1.0; al=np.maximum(al,0)
        if p[2]=='window': al=1-al
        x,y,r=int(float(p[3])*W),int(float(p[4])*H),float(p[5])*H; c=int(2.4*r)
        fig=np.zeros((H,W),np.float32); cv2.ellipse(fig,(x,int(y-.1*r)),(int(1.0*r),int(1.15*r)),0,0,360,1,-1)
        z=(fig*(1-al)*.85)[...,None]; v=(g*(1-z)+z*np.array([255,40,255])).astype(np.uint8)
        t=cv2.resize(cv2.copyMakeBorder(v,c,c,c,c,cv2.BORDER_CONSTANT)[y:y+2*c,x:x+2*c],(240,240)); t=cv2.copyMakeBorder(t,16,2,0,4,cv2.BORDER_CONSTANT); cv2.putText(t,f'{w}{n} {p[2]}{p[1]}{p[6]} {p[7]}',(3,12),0,.42,(255,255,255),1); out.append(t)
out+=[np.zeros_like(out[0])]*(-len(out)%8)
for i in range(0,len(out),56): cv2.imwrite(f'/tmp/nw{i//56}.jpg',np.vstack([np.hstack(out[k:k+8]) for k in range(i,min(i+56,len(out)),8)]),[1,87])
print(len(out))
