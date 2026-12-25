"""Cuts the ability art painted in ChatGPT into game sprites."""
import cv2, numpy as np
R='app/src/main/res/drawable-nodpi/'   # run from the repository root
def save(n,a,q=92):
    from PIL import Image
    a=np.clip(a,0,255).astype(np.uint8); Image.fromarray(cv2.cvtColor(a,cv2.COLOR_BGRA2RGBA) if a.shape[2]==4 else cv2.cvtColor(a,cv2.COLOR_BGR2RGB)).save(R+n+'.webp',quality=q,method=6); print(n,a.shape)
def key(im,c):
    """green / magenta screen -> alpha, with the screen colour taken out of the edge"""
    f=im.astype(np.float32); B,G,Rr=f[...,0],f[...,1],f[...,2]
    s=(G-np.maximum(Rr,B)) if c=='g' else (np.minimum(Rr,B)-G)
    a=1-np.clip((s-30)/150,0,1); a[a<.06]=0
    if c=='g': f[...,1]=np.minimum(G,np.maximum(Rr,B)*1.0+4) if True else G
    else:
        ex=np.clip(s,0,None)*(a<1); f[...,0]-=ex*.5*(Rr>B); f[...,2]-=ex
    return np.dstack([f,a*255])
def crop(a,p=4):
    ys,xs=np.where(a[...,3]>20); return a[max(0,ys.min()-p):ys.max()+p+1,max(0,xs.min()-p):xs.max()+p+1]
def fit(a,w): return cv2.resize(a.astype(np.float32),(w,round(a.shape[0]*w/a.shape[1])),interpolation=cv2.INTER_AREA)
def premul_fit(a,w):
    p=a.astype(np.float32).copy(); al=p[...,3:]/255; p[...,:3]*=al; p=fit(p,w); al=np.maximum(p[...,3:]/255,1e-3); p[...,:3]/=al; return p
# button: the lit ring as painted; the unlit version is the same art with dark segments (the game shows it under the charge)
b=key(cv2.imread('docs/sprites_src/abilities/button.webp'),'g'); b=crop(b); h,w=b.shape[:2]; print('button',b.shape)
save('abil_ring',premul_fit(b,460))
hsv=cv2.cvtColor(np.clip(b[...,:3],0,255).astype(np.uint8),cv2.COLOR_BGR2HSV).astype(np.float32); yy,xx=np.mgrid[0:h,0:w]; cx,cy=w/2,h/2
rr=np.hypot(xx-cx,yy-cy); R0=h/2; band=(rr>R0*.655)&(rr<R0*.89)
tw=w*.172; th=h*.247/2; tx=np.abs(xx-cx)-(w/2-tw/2); rr_=tw*.48; qx=np.maximum(np.abs(tx)-(tw/2-rr_),0); qy=np.maximum(np.abs(yy-cy)-(th-rr_),0); tab=np.hypot(qx,qy)<rr_+3
br=np.clip((hsv[...,2]-90)/90,0,1)*np.clip((hsv[...,1]-60)/60+np.clip((hsv[...,2]-200)/40,0,1),0,1); m=(band&~tab).astype(np.float32)*br; m=cv2.GaussianBlur(m,(0,0),1.5)[...,None]
d=b.copy(); lum=d[...,:3].mean(2,keepdims=True)/255; d[...,:3]=d[...,:3]*(1-m)+m*np.array([78,48,30.])*(.55+.55*lum); save('abil_ring_off',premul_fit(d,460))
cv2.imwrite('/tmp/ring.png',np.hstack([np.clip(x[...,:3]*(x[...,3:]/255)+70*(1-x[...,3:]/255),0,255) for x in(b,d)]).astype(np.uint8))
# additive light on black -> alpha = brightness, colour un-multiplied (works with normal blending on every phone)
def light(im,k=1.0):
    f=im.astype(np.float32); a=f.max(2); a=np.clip((a-7)/(255-7),0,1); c=f/np.maximum(a[...,None],.02); return np.dstack([np.clip(c,0,255),np.clip(a*k,0,1)*255])
save('abil_shield',premul_fit(crop(light(cv2.imread('docs/sprites_src/abilities/shield.webp')),0),1100),88)
g=cv2.imread('docs/sprites_src/abilities/rings.webp')
def disc(half,n):
    a=light(half); L=half.max(2)>120; ys,xs=np.where(L[:, 6:-6]); xs+=6; cx=(xs.min()+xs.max())/2; cy=(ys.min()+ys.max())/2; r=max(xs.max()-xs.min(),ys.max()-ys.min())/2; s=int(min(r*1.18,cx,cy,half.shape[1]-cx,half.shape[0]-cy)); print(n,cx,cy,r,s)
    a=a[int(cy)-s:int(cy)+s,int(cx)-s:int(cx)+s]; y,x=np.mgrid[0:a.shape[0],0:a.shape[1]]; q=np.hypot(x-s,y-s)/s; a[...,3]*=np.clip((1-q)/.07,0,1); save(n,premul_fit(a,560),88)
disc(g[:,:768],'abil_heal_ring'); q=g[:,:768]; disc(np.dstack([np.maximum(q[...,1],q[...,0]),(q[...,1]*.72+q[...,2]*.28).astype(np.uint8),q[...,2]]),'abil_shock_ring'); disc(g[:,768:],'abil_time_dial')
i=cv2.imread('docs/sprites_src/abilities/icons.webp'); 
s=key(i[:,:768],'m'); save('arm_w_ab_shock',premul_fit(crop(s),170)); p=key(i[:,768:],'m'); save('abil_plus',premul_fit(crop(p),150))
# turret, seen from behind: four turns of the head (0, 30, 60, 90 degrees to the left), the tripod and the muzzle flash.
# Every cell is cut so that the pivot sits at the same point (see TurretSprite in AbilityUi.kt).
t=key(cv2.imread('docs/sprites_src/abilities/turret2.webp'),'g'); CW,CH,PX=600,480,300
def cell(px,py,x0,x1,y0,y1,PY=350):
    o=np.zeros((CH,CW,4),np.float32); u=t.copy(); m=np.zeros(t.shape[:2],bool); m[y0:y1,x0:x1]=True; u[~m]=0
    M=np.float32([[1,0,PX-px],[0,1,PY-py]]); u[...,:3]*=u[...,3:]/255; o=cv2.warpAffine(u,M,(CW,CH)); o[...,:3]/=np.maximum(o[...,3:]/255,1e-3); return o
C=[cell(264,385,40,510,0,500),cell(787,385,520,1000,0,500),cell(1313,385,1010,1530,0,500),cell(325,850,0,520,540,1000),cell(769,662,530,1010,600,1000,120),cell(1282,762,1060,1500,540,1000,240)]
C[5][...,2]=np.where(C[5][...,3]<250,np.maximum(C[5][...,2],np.minimum(C[5][...,1]*1.6,255)),C[5][...,2])   # no green rim on the flash
save('abil_turret',premul_fit(np.vstack([np.hstack(C[:3]),np.hstack(C[3:])]),1440))
ic=np.zeros((820,CW,4),np.float32)
for im,dy in((C[4],230),(C[2],0)):
    im=im[:820-dy]; a=im[...,3:]/255; r=ic[dy:dy+im.shape[0]]; n=a+r[...,3:]/255*(1-a); r[...,:3]=(im[...,:3]*a+r[...,:3]*(r[...,3:]/255)*(1-a))/np.maximum(n,1e-3); r[...,3:]=n*255
from PIL import Image as _I; W0,H0=_I.open(R+'arm_w_ab_turret.webp').size; ic=crop(ic); print('icon',W0,H0,ic.shape)
save('arm_w_ab_turret',premul_fit(ic,round(ic.shape[1]*min(W0/ic.shape[1],H0/ic.shape[0]))))
# ice: back half behind the monster, front half before it
c=crop(key(cv2.imread('docs/sprites_src/abilities/ice.webp'),'g')); print('ice',c.shape); save('abil_ice',premul_fit(c,480))
# explosion: 9 frames in one row-major sheet
e=light(cv2.imread('docs/sprites_src/abilities/boom.webp'),1.15); save('abil_boom',premul_fit(e,1200),86)
# bomb icon: the red-black bomb with the yellow skull of Dean's mock-up
save('arm_w_ab_bomb',premul_fit(crop(key(cv2.imread('docs/sprites_src/abilities/bomb.webp'),'g')),140))
