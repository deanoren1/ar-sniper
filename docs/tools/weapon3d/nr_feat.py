"""per view inputs of the painter network: original rifle frame, 3D model picture, point on the model, normal. nr_feat.py <module> <out>"""
import sys,importlib,os; from gun import *
name,OUT=sys.argv[1:3]; os.makedirs(OUT,exist_ok=True); M=importlib.import_module(name).build(); P,N,F,C=M; W,H=765,520
for r in range(9):
    for c in range(21):
        a=cv2.imread(R+f'app/src/main/assets/weapon_v10/c{c:02d}_r{r}.webp',-1); a=cv2.cvtColor(a,cv2.COLOR_BGRA2RGBA); a=a.astype(np.float32); a[...,:3]*=a[...,3:]/255
        g=draw(M,c,r).astype(np.float32); g[...,:3]*=g[...,3:]/255; Rt,t=camof(c,r); k=.8
        q,nn,z=render(P@Rt.T+t,N@Rt.T,F,(P+2)*50,f*k,720*k-.15278*1152,405*k-.19753*648,W,H); xyz=np.where((z>0)[...,None],q/50-2,0); nn=nn/np.maximum(np.linalg.norm(nn,axis=2,keepdims=True),1e-6)
        np.savez(f'{OUT}/c{c:02d}_r{r}.npz',a=np.dstack([a,g]).round().clip(0,255).astype(np.uint8),b=np.dstack([xyz,nn]).astype(np.float16),m=z>0)
