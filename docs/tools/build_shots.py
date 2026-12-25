"""Cuts the monster shots painted in ChatGPT (docs/sprites_src/shots) into game sprites ms_*.webp. Run from the repository root."""
import cv2, numpy as np
from PIL import Image
R='app/src/main/res/drawable-nodpi/'; N=549
def key(im,c):
    f=im.astype(np.float32); B,G,Rr=f[...,0],f[...,1],f[...,2]
    s=(G-np.maximum(Rr,B)) if c=='g' else (np.minimum(Rr,B)-G)
    a=1-np.clip((s-30)/150,0,1); a[a<.06]=0
    if c=='g': f[...,1]=np.minimum(G,np.maximum(Rr,B)+4)
    else:
        ex=np.clip(s,0,None); f[...,0]-=ex; f[...,2]-=ex
    return np.dstack([np.clip(f,0,255),a*255])
def light(im):
    f=im.astype(np.float32); a=np.clip((f.max(2)-9)/200,0,1); return np.dstack([np.clip(f/np.maximum(f.max(2,keepdims=True)/255,.03)*np.clip(f.max(2,keepdims=True)/255*1.25,.0,1)**.35,0,255),a*255])
def crop(a,p=4):
    ys,xs=np.where(a[...,3]>20); return a[max(0,ys.min()-p):ys.max()+p+1,max(0,xs.min()-p):xs.max()+p+1]
def fit(a,w):
    p=a.astype(np.float32).copy(); al=p[...,3:]/255; p[...,:3]*=al; k=w/max(p.shape[:2]); p=cv2.resize(p,(round(p.shape[1]*k),round(p.shape[0]*k)),interpolation=cv2.INTER_AREA); al=np.maximum(p[...,3:]/255,1e-3); p[...,:3]/=al; return p
def save(n,a,q=92):
    a=np.clip(a,0,255).astype(np.uint8); Image.fromarray(cv2.cvtColor(a,cv2.COLOR_BGRA2RGBA)).save(f'{R}ms_{n}.webp',quality=q,method=6); print(n,a.shape)
def cells(f):
    i=cv2.imread(f'docs/sprites_src/shots/{f}.webp'); return [i[y:y+N,x:x+N] for y in(0,N) for x in(0,N)]
def round_(a):
    """a ball: cropped to its own circle, so it spins without wobbling"""
    return crop(a,2)
for (n,w),c in zip((('ice',320),('bone',300),('void',300),('shadow',340)),cells('sheet1')): save(n,fit(crop(key(c,'g')),w))
for (n,w),c in zip((('rocket',320),('poison',300),('electric',300),('smoke',200)),cells('sheet2')): save(n,fit(crop(key(c,'g')),w))
# two slime balls are cut by the same box, so the change between them does not jump
a,b,spit,drops=[key(c,'m') for c in cells('slime')]
save('slime_1',fit(a[30:519,20:530],300)); save('slime_2',fit(b[30:519,20:530],300)); save('slime_spit',fit(crop(spit),320))
drops[262:,:256]=0; save('slime_drop',fit(crop(drops[85:290,190:460]),110))
for n,c in zip(('electric','ice','poison','claw'),cells('hits')): save('hit_'+n,fit(light(c)[10:539,10:539],500),86)
