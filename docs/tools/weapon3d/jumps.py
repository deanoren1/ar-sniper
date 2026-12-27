import cv2,numpy as np
c=cv2.VideoCapture('/home/claude/work/fl/t.mp4'); p=None; i=0; J=[]
while True:
    ok,f=c.read()
    if not ok: break
    g=cv2.cvtColor(cv2.resize(f[250:],None,fx=.5,fy=.5),cv2.COLOR_BGR2GRAY)
    if p is not None:
        fl=cv2.calcOpticalFlowFarneback(p,g,None,.5,4,25,3,7,1.5,0); m=np.abs(g.astype(int)-128)>25; J.append((np.median(np.hypot(*fl[m].T))*2,i/60))
    p=g; i+=1
v=np.array([a for a,_ in J]); ex=v[1:-1]-np.maximum(v[:-2],v[2:]); o=np.argsort(-ex)[:6]
print('  jumps:',' '.join('%.1f@%.2f'%(ex[k],J[k+1][1]) for k in sorted(o)),'| max move %.1f'%v.max())
