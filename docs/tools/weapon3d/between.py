"""36 painted views -> all 189. The blaster moves by its real 3D shape, the hands by how they move between the original rifle's own 189 views.
between.py <module> <painted sprites> <out>"""
import sys,importlib,os,glob; from gun import *; from PIL import Image
from concurrent.futures import ThreadPoolExecutor
name,D,OUT=sys.argv[1:4]; os.makedirs(OUT,exist_ok=True); P,N,F,C=importlib.import_module(name).build(warp=True); W,H=765,520
def xyz(c,r):
    Rt,t=camof(c,r); k=.8; q,_,z=render(P@Rt.T+t,N@Rt.T,F,(P+2)*50,f*k,720*k-.15278*1152,405*k-.19753*648,W,H); return q/50-2,z
def orig(c,r):
    a=cv2.imread(R+f'app/src/main/assets/weapon_v10/c{c:02d}_r{r}.webp',-1).astype(np.float32); al=a[...,3:]/255; return cv2.cvtColor((a[...,:3]*al+128*(1-al)).astype(np.uint8),cv2.COLOR_BGR2GRAY),a[...,3]
src={(int(p[-10:-8]),int(p[-6])):cv2.imread(p,-1).astype(np.float32) for p in glob.glob(D+'/c??_r?.webp')}; PIT=[-8,-5,-2,0,4,8,12,16,20]
info={}
AN=np.array(importlib.import_module(name).ANCHORS,float)
def fit(k,s,g):
    """small shifts from the blockout to the painting, measured at a few points of the model and spread smoothly between them"""
    b=draw((P,N,F,C),*k); al=b[...,3:]/255.; bg=np.array([110,110,110.]); A=b[...,:3]*al+bg*(1-al); sa=s[...,3:]/255; B=s[...,:3][...,::-1]*sa/np.maximum(sa,1e-3)*sa/np.maximum(sa,1e-3)*(sa>0); B=s[...,:3][...,::-1]+bg*(1-sa); m=cv2.dilate(g,np.ones((21,21),np.uint8))>0
    A=cv2.GaussianBlur(A.astype(np.float32),(0,0),1); B=cv2.GaussianBlur(B.astype(np.float32),(0,0),1); Rt,t=camof(*k); q=AN@Rt.T+t; U=np.stack([((720+f*q[:,0]/-q[:,2])*.8-.15278*1152),((405-f*q[:,1]/-q[:,2])*.8-.19753*648)],1); D_=[]
    h,w=24,8
    for u in U:
        x,yy=np.round(u).astype(int)
        if x-h-w<0 or yy-h-w<0 or x+h+w>=W or yy+h+w>=H-6: continue
        T=A[yy-h:yy+h+1,x-h:x+h+1]; M=(g[yy-h:yy+h+1,x-h:x+h+1]*1.0).astype(np.float32); S=B[yy-h-w:yy+h+w+1,x-h-w:x+h+w+1]; e=cv2.matchTemplate(S,T,cv2.TM_SQDIFF,mask=np.repeat(M[...,None],3,2)); e=e/max(M.sum(),1)
        dd=np.arange(-w,w+1); e=e+(dd[None]**2+dd[:,None]**2)*4; my,mx=np.unravel_index(e.argmin(),e.shape); D_.append((u[0],u[1],mx-w,my-w))
    if not D_: return np.zeros((H,W,2),np.float32)
    D_=np.array(D_); med=np.median(D_[:,2:],0); D_[:,2:]=med+np.clip(D_[:,2:]-med,-5,5); yy,xx=np.mgrid[0:H:5,0:W:5]; ww=np.exp(-((xx[...,None]-D_[:,0])**2+(yy[...,None]-D_[:,1])**2)/(2*45.**2))+1e-6
    lf=np.stack([(ww*D_[:,2]).sum(-1)/ww.sum(-1),(ww*D_[:,3]).sum(-1)/ww.sum(-1)],-1).astype(np.float32); return cv2.resize(lf,(W,H),interpolation=cv2.INTER_LINEAR)
for k,s in src.items():
    q,z=xyz(*k); g=(z>0).astype(np.uint8); s[...,:3]*=s[...,3:]/255; big=cv2.dilate(g,np.ones((9,9),np.uint8))>0; lf=fit(k,s,g); g2=(cv2.remap(g,(np.arange(W,dtype=np.float32)[None]-lf[...,0]).astype(np.float32),(np.arange(H,dtype=np.float32)[:,None]-lf[...,1]).astype(np.float32),cv2.INTER_NEAREST)>0).astype(np.uint8)|g; big=cv2.dilate(g2,np.ones((9,9),np.uint8))>0; info[k]=(z,g,big,orig(*k)[0],lf)
X,Y=np.meshgrid(np.arange(W,dtype=np.float32),np.arange(H,dtype=np.float32))
def make(k):
    if k in src: o=src[k].copy()
    else:
        c,r=k; near=sorted(src,key=lambda q:np.hypot((q[0]-c)*5,PIT[q[1]]-PIT[r]))[:4]; q,z=xyz(c,r); og,oa=orig(c,r); gunm=z>0
        gun=np.zeros((H,W,4),np.float32); gd=np.zeros((H,W),bool); hand=np.zeros((H,W,4),np.float32); hd=np.zeros((H,W),bool); dis=cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM); dis.setFinestScale(1)
        for s in near:
            sz,sg,big,sgray,lf=info[s]; Rt,t=camof(*s); p=q.reshape(-1,3)@Rt.T+t; d=np.maximum(-p[:,2],1e-3); u=((720+f*p[:,0]/d)*.8-.15278*1152).reshape(H,W).astype(np.float32)-.5; v=((405-f*p[:,1]/d)*.8-.19753*648).reshape(H,W).astype(np.float32)-.5; iz=(1/d).reshape(H,W)
            S0=cv2.remap(sz,u,v,cv2.INTER_NEAREST); S=cv2.remap(cv2.dilate(sz,np.ones((5,5),np.uint8)),u,v,cv2.INTER_NEAREST); hidden=(S0>iz*1.07); hidden=cv2.morphologyEx(hidden.astype(np.uint8),cv2.MORPH_OPEN,np.ones((5,5),np.uint8))>0; ok=gunm&~gd&(S>0)&~hidden&(u>1)&(v>1)&(u<W-2)&(v<H-6); du=cv2.remap(lf,u,v,cv2.INTER_LINEAR); w=cv2.remap(src[s],u+du[...,0],v+du[...,1],cv2.INTER_CUBIC); gun[ok]=w[ok]; gd|=ok
            fl=dis.calc(og,sgray,None); fl=cv2.GaussianBlur(fl,(0,0),2); hu,hv=X+fl[...,0],Y+fl[...,1]; sp=src[s][...,:3]; gold=(sp[...,2]-sp[...,0]>70)&(sp[...,1]-sp[...,0]>45)&(sp[...,2]-sp[...,1]<95)&(sp[...,0]<95); gold=cv2.dilate(gold.astype(np.uint8),np.ones((5,5),np.uint8)); m=cv2.remap(big.astype(np.uint8)|gold,hu,np.minimum(hv,H-1),cv2.INTER_NEAREST,borderMode=cv2.BORDER_REPLICATE)
            ok=~hd&(m==0)&(hu>=0)&(hu<W); w=cv2.remap(src[s],hu,np.minimum(hv,H-6),cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT); hand[ok]=w[ok]; hd|=ok
        if (gunm&~gd).any():
            miss=(gunm&~gd).astype(np.uint8); g3=np.clip(gun,0,255).astype(np.uint8); gun[...,:3]=np.where(miss[...,None]>0,cv2.inpaint(g3[...,:3].copy(),cv2.dilate(miss,np.ones((3,3),np.uint8)),3,cv2.INPAINT_TELEA),gun[...,:3]); gun[miss>0,3]=255
        hole=~hd&(cv2.erode(gunm.astype(np.uint8),np.ones((5,5),np.uint8))==0); 
        if hole.any(): h3=np.clip(hand,0,255).astype(np.uint8); hm=(~hd).astype(np.uint8); rgb=cv2.inpaint(h3[...,:3].copy(),hm,4,cv2.INPAINT_TELEA); al=cv2.inpaint(h3[...,3].copy(),hm,4,cv2.INPAINT_TELEA); hand[hole]=np.dstack([rgb,al])[hole]
        a=cv2.GaussianBlur(cv2.dilate(gunm.astype(np.uint8),np.ones((1,1),np.uint8)).astype(np.float32),(0,0),.7)[...,None]; gun=np.where(gunm[...,None],gun,cv2.dilate(gun,np.ones((3,3),np.uint8))); o=gun*a+hand*(1-a)
    n,lab,st,_=cv2.connectedComponentsWithStats((o[...,3]>30).astype(np.uint8))
    for i in range(1,n):
        if st[i,4]<500: o[lab==i]=0
    al=np.maximum(o[...,3:]/255,1e-3); o[...,:3]/=al; o=o.clip(0,255).astype(np.uint8)
    # the game stretches the last rows down when the weapon tilts: no gold there, plain steel instead
    o[-5:]=o[-6]; b=o[-5:,:,:3].astype(int); gold=(b[...,2]-b[...,0]>70)&(b[...,1]-b[...,0]>35)&(b[...,1]>90); gold=cv2.dilate(gold.astype(np.uint8),np.ones((1,9),np.uint8))>0; o[-5:][gold,:3]=(104,98,96)
    Image.fromarray(cv2.cvtColor(o,cv2.COLOR_BGRA2RGBA)).save(f'{OUT}/c{k[0]:02d}_r{k[1]}.webp',quality=90,method=5)
with ThreadPoolExecutor(2) as ex: list(ex.map(make,[(c,r) for r in range(9) for c in range(21)]))
