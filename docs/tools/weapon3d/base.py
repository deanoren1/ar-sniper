"""clean hands: the finished SMG paintings, its own exact shape marked blue, pads recoloured"""
import smg; from gun import *
S=smg.build(); SMG='/home/claude/rel/app/src/main/assets/weapon_smg/'; EL=lambda n:cv2.getStructuringElement(2,(n,n))
import os,json
from place3e import edge
OM='oldm/'; os.makedirs(OM,exist_ok=True)
def oldmask(c,r):
    f=OM+f'c{c}_{r}.png'
    if os.path.exists(f): return cv2.imread(f,0)
    g=draw(S,c,r); p=cv2.imread(SMG+f'c{c:02d}_r{r}.webp',-1); cmp_=lambda v:np.uint8(v[...,:3]*(v[...,3:]/255.)+90*(1-v[...,3:]/255.)); gb=cmp_(g[...,[2,1,0,3]]); pb=cmp_(p); near=cv2.dilate((g[...,3]>100).astype(np.uint8),EL(31)); W=np.eye(2,3,dtype=np.float32)
    try:
        for sg,n in ((8,80),(4,80),(2,80)): cc,W=cv2.findTransformECC(edge(gb,sg),edge(pb,sg),W,cv2.MOTION_AFFINE,(3,n,1e-5),near*255,5)
    except cv2.error: print('ecc',c,r); W=np.eye(2,3,dtype=np.float32)
    m=cv2.warpAffine(g[...,3],cv2.invertAffineTransform(W),(765,520),flags=cv2.INTER_LINEAR|cv2.WARP_INVERSE_MAP); mid=W@np.array([382,300,1])-[382,300]
    if abs(np.linalg.det(W[:,:2])-1)>.35 or np.hypot(*mid)>45: print('big',c,r,np.round(W,2).tolist())
    cv2.imwrite(f,m); return m
def hands(c,r,hue,sat=1.,val=1.,gun=None):
    b=cv2.cvtColor(cv2.imread(SMG+f'c{c:02d}_r{r}.webp',-1),cv2.COLOR_BGRA2RGBA).astype(np.float32); R,G,B=[b[...,i] for i in range(3)]; mx=b[...,:3].max(2); s=1-G/np.maximum(mx,1); k=np.clip((s-.30)/.2,0,1)*((R>G+25)&(B>G+25))
    q=hue/60; sv=np.clip(s*sat,0,1); v=mx*val; f=lambda n:v*(1-sv*np.clip(np.minimum((n+q)%6,4-(n+q)%6),0,1)); t=np.dstack([f(5),f(3),f(1)]); b[...,:3]=b[...,:3]*(1-k[...,None])+t*k[...,None]
    old=cv2.dilate((oldmask(c,r)>100).astype(np.uint8),EL(11))>0
    # the place of the removed gun: background or plain glove, whichever visible thing is nearer
    b=b.clip(0,255); hand=(b[...,3]>128)&~old; hand=cv2.morphologyEx(hand.astype(np.uint8),cv2.MORPH_OPEN,EL(9)); bg=((b[...,3]<=128)&~old).astype(np.uint8); dh=cv2.distanceTransform(1-hand,cv2.DIST_L2,5); dg=cv2.distanceTransform(1-bg,cv2.DIST_L2,5)
    fill=old&(dh<dg)&(dh<30); fill=(cv2.GaussianBlur(fill.astype(np.float32),(0,0),4)>.5)&old
    if gun is not None:
        u=((hand>0)|(gun>100)).astype(np.uint8); cl=lambda n:cv2.morphologyEx(cv2.copyMakeBorder(u,80,80,80,80,cv2.BORDER_REPLICATE),cv2.MORPH_CLOSE,EL(n))[80:-80,80:-80]>0; low=np.arange(520)[:,None]>np.where(gun.max(1)>100)[0].mean(); f2=old&(fill&cl(25)|(cl(67)&low)); fill=cv2.morphologyEx(f2.astype(np.uint8),cv2.MORPH_OPEN,EL(7))>0
    b[old]=0; b[fill]=(50,47,56,255); b[(hand==0)&~old&(cv2.dilate(hand,EL(7))==0)]=0
    n,lab,st,_=cv2.connectedComponentsWithStats((b[...,3]>60).astype(np.uint8))
    skin=(b[...,0]>185)&(b[...,0]>b[...,1]+30)&(b[...,1]>b[...,2]+12)&(b[...,2]>70)
    if gun is not None: top=np.where((gun>100).any(0),(gun>100).argmax(0),999)
    for i in range(1,n):
        q=lab==i
        if st[i,4]<250: b[q]=0
        elif gun is not None and st[i,4]<4000 and (skin&q).sum()<60:
            cx=st[i,0]+st[i,2]//2; cy=st[i,1]+st[i,3]//2
            if cy<top[cx]+25: b[q]=0
    return b,old
