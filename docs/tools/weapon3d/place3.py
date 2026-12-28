"""painted sheets -> 189 sprites, every view aligned on its own guide. place3.py <weapon> <out>"""
import sys,os,json,cv2,numpy as np; from PIL import Image
from concurrent.futures import ProcessPoolExecutor
name,OUT=sys.argv[1:3]; meta=json.load(open(f'{name}/meta.json')); EL=lambda n:cv2.getStructuringElement(2,(n,n))
GR=lambda v:cv2.GaussianBlur(cv2.cvtColor(v,cv2.COLOR_BGR2GRAY),(0,0),2)
def edge(v,s): g=[cv2.GaussianBlur(v[...,i].astype(np.float32),(0,0),s) for i in range(3)]; return np.sqrt(sum(cv2.Sobel(x,5,1,0)**2+cv2.Sobel(x,5,0,1)**2 for x in g))
def sheet(k):
    a=cv2.imread(f'{name}/p{k}.png'); g=cv2.imread(f'{name}/g{k}.png'); out=[]
    for m in [m for m in meta if m['sheet']==k]:
        x0,y0=m['i']%3*512,m['i']//3*512; f=a[y0:y0+512,x0:x0+512].copy(); o=g[y0:y0+512,x0:x0+512]; f[-5:]=f[-6]; f[:,:2]=f[:,2:3]; f[:,-2:]=f[:,-3:-2]
        W=np.eye(2,3,dtype=np.float32); cc=-1
        try:
            for s,n in ((8,60),(3,80),(1.2,60)): cc,W=cv2.findTransformECC(edge(o,s),edge(f,s),W,cv2.MOTION_AFFINE,(3,n,1e-5),None,5)
        except cv2.error: print('ECC?',m['c'],m['r']); W=np.eye(2,3,dtype=np.float32)
        d=np.abs(W-np.eye(2,3)).max(0); sc=np.sqrt(abs(np.linalg.det(W[:,:2]))); mid=W@np.array([256,300,1])-[256,300]
        if abs(sc-1)>.12 or np.hypot(*mid)>40:
            # small moves only: size and place by the painted outline, then a gentle fit
            bx=lambda v:(lambda q:(q[1].min(),q[1].max(),q[0].min()))(np.nonzero(np.abs(v.astype(int)-[0,255,0]).sum(2)>150)); A_,B_=bx(o),bx(f); z_=(B_[1]-B_[0])/(A_[1]-A_[0]); W=np.float32([[z_,0,B_[0]-A_[0]*z_],[0,z_,B_[2]-A_[2]*z_]]); W0=W.copy()
            try: cc,W=cv2.findTransformECC(edge(o,3),edge(f,3),W,cv2.MOTION_AFFINE,(3,80,1e-5),None,5)
            except cv2.error: W=W0
            sc=np.sqrt(abs(np.linalg.det(W[:,:2]))); mid=W@np.array([256,300,1])-[256,300]; print('retry',m['c'],m['r'],round(cc,3),round(float(sc),3),np.round(mid,1))
        if abs(sc-1)>.12 or np.hypot(*mid)>40: print('CHECK',m['c'],m['r'],round(cc,3),round(float(sc),3),np.round(mid,1)); 
        p=f.astype(np.float32); s=p[...,1]-np.maximum(p[...,0],p[...,2]); br=p.max(2); al=1-np.clip((s-(40 if name in('bio_rifle','time_freezer') else 26))/120,0,1); al[al<.08]=0
        # the sleeves of the cell above may spill over the top edge: a thin strip there is never the weapon
        n,lab,st,_=cv2.connectedComponentsWithStats((al>.05).astype(np.uint8))
        for i in range(1,n):
            if st[i,1]==0 and st[i,3]<16: al[lab==i]=0
        q=p.copy(); 
        if name not in('bio_rifle','time_freezer'): q[...,1]=np.minimum(p[...,1],np.maximum(p[...,0],p[...,2])+3)
        else: e=cv2.dilate((al<.9).astype(np.uint8),EL(5))>0; q[...,1]=np.where(e,np.minimum(p[...,1],np.maximum(p[...,0],p[...,2])+3),p[...,1])
        q=np.dstack([q*al[...,None],al*255]); z=1/m['s']; T=np.float64([[m['s'],0,m['x']-m['bb'][0]*m['s']],[0,m['s'],m['y']-m['bb'][1]*m['s']],[0,0,1]]); F=(np.vstack([W,[0,0,1]])@T)[:2]
        if m['s']>1.05: pass
        r=cv2.warpAffine(q,F,(765,520),flags=cv2.INTER_CUBIC|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE).clip(0,255)
        # below the painted cell the last painted row continues
        va=cv2.warpAffine(np.ones((512,512),np.float32),F,(765,520),flags=cv2.INTER_NEAREST|cv2.WARP_INVERSE_MAP)>0; yv=np.where(va.any(0),519-va[::-1].argmax(0),519); yv=np.where(yv<440,519,yv); Y,X=np.mgrid[:520,:765]; r=r[np.minimum(Y,yv[None]),X]
        n,lab,st,_=cv2.connectedComponentsWithStats((r[...,3]>40).astype(np.uint8))
        for i in range(1,n):
            if st[i,4]<300: r[lab==i]=0
        a_=np.maximum(r[...,3:]/255,1e-3); r[...,:3]/=a_; r=r.clip(0,255); hsv=r[...,:3].max(2)-r[...,:3].min(2); sel=(r[...,3]>250)&(hsv>70); out.append((m['c'],m['r'],r.astype(np.uint8),r[sel][:,:3].mean(0),cc))
    return out
if __name__=='__main__':
    os.makedirs(OUT,exist_ok=True); ks=[k for k in range(32) if os.path.exists(f'{name}/p{k}.png')]
    with ProcessPoolExecutor(2) as ex: R=[v for l in ex.map(sheet,ks) for v in l]
    t0=np.median([v[3] for v in R],0); low=sorted((round(float(v[4]),2),v[0],v[1]) for v in R)[:6]
    for c,r,q,t,cc in R:
        q=q.astype(np.float32); g=np.clip(t0/np.maximum(t,1),.85,1.18); L=q[...,:3]; sat=np.clip((L.max(2)-L.min(2)-40)/60,0,1)[...,None]; m=g.mean(); q[...,:3]=L*(m+(g-m)*sat*.7); Image.fromarray(cv2.cvtColor(q.clip(0,255).astype(np.uint8),cv2.COLOR_BGRA2RGBA)).save(f'{OUT}/c{c:02d}_r{r}.webp',quality=92,method=4)
    print(name,len(R),'lowest match',low)
