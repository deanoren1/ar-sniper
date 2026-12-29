import sys,numpy as np
from PIL import Image,ImageDraw
from scipy import ndimage as ndi
from balsplit import split,W
DEATH={(5,c) for c in range(6)}|{(6,3),(6,4),(6,5)}
D='/home/claude/rel/app/src/main/res/drawable-nodpi/'
SWAP={'market':{(4,2):(4,1),(8,3):(8,2),(8,4):(8,2)},'forest':{(4,2):(4,1)},'volcano':{(4,2):(4,1),(6,2):(6,1)}}
def sub(b,m): o=b.copy(); o[...,3]=np.where(m,b[...,3],0); return o
def big(m):
    l,n=ndi.label(m); return l==1+int(np.argmax(ndi.sum(m,l,range(1,n+1))))
def feather(o):
    a=o[...,3].astype(float); e=ndi.gaussian_filter((a>24).astype(float),.8); o[...,3]=np.minimum(a,np.clip(e*1.6-.35,0,1)*255).astype(np.uint8); return o
def stamps(w,b):
    m,cx,(y0,y1,x0,x1)=split(b); ch,cw=m.shape; yy,xx=np.mgrid[:ch,:cw]; a=b[...,3]>24; wd=x1-x0
    if w=='desert':
        r=wd*.212; cy=y0+r*.98; m=a&((((xx-cx)/r)**2+((yy-cy)/(r))**2<1)|((abs(xx-cx)<r*.33)&(yy>cy)&(yy<cy+r*1.35)))
    k=int(round(2*cx)); f=np.zeros_like(m); s=np.arange(cw); t=k-s; ok=(t>=0)&(t<cw); f[:,s[ok]]=m[:,t[ok]]
    m=big(m&ndi.binary_dilation(f,iterations=3)) if w not in('forest','jungle') else m
    rest=a&~ndi.binary_dilation(m,iterations=1)&(xx>cx); r2=big(ndi.binary_opening(rest,iterations=1))
    return feather(sub(b,m)),sub(b,r2),cx,y0,y1
def make(w):
    full=np.array(Image.open(D+f'rig2_{w}_3_0.webp').convert('RGBA')); B0=np.array(Image.open(f'bal/{w}_b0.png')); BL=np.array(Image.open(f'bal/{w}_bal.png'))
    cw,ch=full.shape[1]//6,full.shape[0]//9; cell=lambda A,r,c:A[r*ch:r*ch+ch,c*cw:c*cw+cw]
    mid,side,cx,y0,y1=stamps(w,cell(BL,0,0)); H=y1-y0
    cen0=np.nonzero(big(cell(BL,0,0)[...,3]>24))[1].mean()
    out={0:B0.copy(),1:full.copy(),2:full.copy()}; info={}
    for r in range(9):
        for c in range(6):
            a=cell(BL,r,c)[...,3]>24
            if (r,c) in DEATH or a.sum()<300: continue
            ys,xs=np.nonzero(big(a)); info[r,c]=(ys.min(),ys.max()-ys.min(),xs.mean())
    for r in range(9):
        hs=[info[r,c][1] for c in range(6) if (r,c) in info]
        for c in range(6):
            if (r,c) not in info: continue
            s,t=(r,c),SWAP.get(w,{}).get((r,c),(r,c))
            body=Image.fromarray(cell(B0,*t)); ty,h,x=info[t]
            body_a=np.array(body)[...,3]>60
            if not body_a.any(): continue
            if (r,c)==(7,4) and w not in('military','tundra'):
                for n in(0,1,2): cell(out[n],r,c)[:]=cell(B0 if w in('cloud','pirate') else full,r,c)
                continue
            sc=np.clip((h if r in(2,3) else np.median(hs))/H,.45,1.35)
            px=x+(cx-cen0)*sc
            for n in(1,2):
                L=Image.new('RGBA',(cw,ch),(0,0,0,0)); d=ImageDraw.Draw(L)
                parts=[side,mid] if n==2 else [mid]
                for p in parts:
                    pa=p[...,3]>100; yb=np.nonzero(pa)[0].max(); xb=np.nonzero(pa[max(0,yb-4):yb+1])[1].mean()
                    X=px+(xb-cx)*sc; Y=ty+(yb-y0)*sc-3
                    # stem: from the balloon's knot to the head under it
                    bx=int(np.clip(X+(px-X)*.35,0,cw-1)); col=np.nonzero(body_a[:,bx])[0]
                    if len(col)==0: bx=int(np.nonzero(body_a)[1].mean()); col=np.nonzero(body_a[:,bx])[0]
                    by=col.min()+6
                    if by>Y:
                        colr=np.median(p[yb-6:yb+1][pa[yb-6:yb+1]][:,:3],0); dk=tuple(int(v*.42) for v in colr)+(255,); lt=tuple(int(v) for v in colr)+(255,)
                        d.line([(X,Y),(bx,by)],fill=dk,width=max(4,int(7*sc))); d.line([(X,Y),(bx,by)],fill=lt,width=max(2,int(3*sc)))
                for p in parts:
                    q=Image.fromarray(p).transform((cw,ch),Image.AFFINE,(1/sc,0,cx-px/sc,0,1/sc,y0-ty/sc),Image.BICUBIC); L.alpha_composite(q)
                L.alpha_composite(body); cell(out[n],r,c)[:]=np.array(L)
            if t!=s: cell(out[0],r,c)[:]=np.array(body)
    # bleed of the next row's art at the very bottom of a cell
    for n in(0,1,2):
        for r in range(9):
            for c in range(6):
                k=cell(out[n],r,c); l,m=ndi.label(k[...,3]>8)
                for i in range(1,m+1):
                    y=np.nonzero(l==i)[0]
                    if y.min()>ch-18 and y.max()>=ch-6 and len(y)<900 and (r,c)not in DEATH: k[...,3][l==i]=0
        Image.fromarray(out[n]).save(f'bal/{w}_n{n}.png')
if __name__=='__main__':
    for w in sys.argv[1:] or W: make(w)
