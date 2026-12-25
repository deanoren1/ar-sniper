"""weapon sheets painted over the rifle's angles in ChatGPT -> game sprites in the rifle's own frame. usage: place.py <sheets dir> <original sheets dir> <meta.json> <out dir>"""
import cv2,numpy as np,json,sys,os
from PIL import Image
P,O,M,OUT=sys.argv[1:5]; os.makedirs(OUT,exist_ok=True); meta=json.load(open(M)); info={}
def key(f):
    f=f.astype(np.float32); s=f[...,1]-np.maximum(f[...,0],f[...,2]); a=1-np.clip((s-26)/120,0,1); a[a<.08]=0; f[...,1]=np.minimum(f[...,1],np.maximum(f[...,0],f[...,2])+3); return np.dstack([f,a*255])
for m in meta:
    n=cv2.imread(f'{P}/p{m["sheet"]}.png'); o=cv2.imread(f'{O}/s{m["sheet"]}.png'); x0,y0=m['i']%3*512,m['i']//3*512; a=n[y0:y0+512,x0:x0+512]; b=o[y0:y0+512,x0:x0+512]
    # the gloves are the same in both: their dark parts give the exact shift and scale
    def g(im):
        h=cv2.cvtColor(im,cv2.COLOR_BGR2HSV); gr=(h[...,1]<230)|(h[...,0]<35)|(h[...,0]>85); c=cv2.createCLAHE(3).apply(cv2.cvtColor(im,cv2.COLOR_BGR2GRAY)); return c,np.where(gr,255,0).astype(np.uint8)
    s=cv2.SIFT_create(3000); ga,ma=g(a); gb,mb=g(b); ka,da=s.detectAndCompute(ga,ma); kb,db=s.detectAndCompute(gb,mb)
    q=[u for u,v in cv2.BFMatcher().knnMatch(da,db,k=2) if u.distance<.8*v.distance]; A=np.float32([ka[u.queryIdx].pt for u in q]); B=np.float32([kb[u.trainIdx].pt for u in q])
    H,inl=cv2.estimateAffinePartial2D(A,B,method=cv2.RANSAC,ransacReprojThreshold=3) if len(q)>=4 else (None,None); k=int(inl.sum()) if inl is not None else 0
    sc=float(np.hypot(H[0,0],H[1,0])) if H is not None else 1
    mid=(H@np.array([256,256,1])-[256,256]) if H is not None else np.zeros(2)
    ok=k>=8 and abs(sc-1)<.06 and np.abs(mid).max()<22
    if not ok: H=np.float32([[1,0,0],[0,1,0]])
    info[f'c{m["c"]:02d}_r{m["r"]}']=(k,round(sc,3),[round(float(v),1) for v in mid],ok)
    # sheet cell -> the 765x520 sprite
    z=1/m['s']; R=np.float32([[z,0,m['bb'][0]-m['x']*z],[0,z,m['bb'][1]-m['y']*z]]); F=(np.vstack([R,[0,0,1]])@np.vstack([H,[0,0,1]]))[:2]
    r=key(a); r[...,:3]*=r[...,3:]/255; w=cv2.warpAffine(r,F,(765,520),flags=cv2.INTER_LINEAR if z>=1 else cv2.INTER_AREA,borderMode=cv2.BORDER_CONSTANT); 
    # the arms run out of the picture at the bottom: no gap there
    al=np.maximum(w[...,3:]/255,1e-3); w[...,:3]/=al; w=np.clip(w,0,255).astype(np.uint8); Image.fromarray(cv2.cvtColor(w,cv2.COLOR_BGRA2RGBA)).save(f'{OUT}/c{m["c"]:02d}_r{m["r"]}.webp',quality=90,method=6)
for k,v in sorted(info.items(),key=lambda t:(t[0][4:],t[0])): print(k,v)
