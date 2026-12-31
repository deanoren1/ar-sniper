"""Paint masks for the weapon skins (one per weapon sprite, half size, grey webp).
Top half: how much of the pixel is coloured paint (fingers, lights, glass and metal are 0).
Bottom half: which body the paint sits on: 0 gun, 128 left arm, 255 right arm, so the pattern sticks to that body; 64 = fingers, never touched.
anchors.txt per weapon: per cell the point each arm's pattern hangs on.   python3 make_masks.py [out] [weapon...]"""
import cv2,numpy as np,glob,os,re,sys
from multiprocessing import Pool
ROOT=os.path.abspath(os.path.dirname(__file__)+'/../../../')
A=ROOT+'/app/src/main/assets/'; OUT=A+'weapon_skin/'
src=open(ROOT+'/app/src/main/java/com/arsniper/ui/game/WeaponMatrix.kt').read()
arr=lambda n:[float(x) for x in re.findall(r'(-?[\d.]+)f',re.search(n+r' = floatArrayOf\((.*?)\)\n',src,re.S).group(1))]
MX,MY,DR=arr('MATRIX_MUZZLE_X'),arr('MATRIX_MUZZLE_Y'),arr('MATRIX_DIR')
E=lambda k:cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(k,k))
# hues that are lights, brass or glass on this weapon and keep their own colour
KEEP={'v10':[(165,215)],'smg':[(20,60),(165,225)],'bio_rifle':[(20,56)],'pulse_rifle':[(18,56)],'flamethrower':[(27,56)],'portal_gun':[(255,300)],'drone_launcher':[(165,215)],
 'minigun':[],'rocket_pod':[(20,60)],'tesla_blaster':[(5,45),(172,190)],'shield_projector':[(15,45)],'gravity_gun':[(40,70),(165,215)],'time_freezer':[(15,55)]}
CLEAR=['frost_cannon','rocket_pod','shield_projector','tesla_blaster','gravity_gun','time_freezer']   # cold colours: fingers cannot be confused there
def hsv(im):
    h=cv2.cvtColor(im[...,:3],cv2.COLOR_BGR2HSV_FULL).astype(np.float32); return h[...,0]*360/256,h[...,1]/255,h[...,2]/255
def load(n,f): return cv2.imread(f'{A}weapon_{n}/{f}.webp',-1)
def axis(f,sh):
    h,w=sh; yy,xx=np.mgrid[0:h,0:w].astype(np.float32); g=re.match(r'c(\d+)_r(\d)',f)
    if not g: return xx-w/2,yy-h*.3
    i=int(g[2])*21+int(g[1]); ox=(MX[i]-.15278)/.66389*w; oy=(MY[i]-.19753)/.80247*h; t=np.deg2rad(DR[i]); dx,dy=xx-ox,yy-oy
    return dx*np.cos(t)+dy*np.sin(t),-dx*np.sin(t)+dy*np.cos(t)
def fingers_ref(f):
    s=0;k=0
    for n in CLEAR:
        im=load(n,f)
        if im is None: continue
        H,S,V=hsv(im); q=((H>2)&(H<33)&(S>.17)&(S<.86)&(V>.28)&(im[...,3]>120)).astype(np.uint8); s=s+cv2.morphologyEx(q,cv2.MORPH_OPEN,E(3)).astype(np.float32); k+=1
    return (s>=max(2,k*.34)).astype(np.uint8) if k else None
def paint(im,n,f,ref,arms=None):
    H,S,V=hsv(im); al=im[...,3]>120; u,v=axis(f,H.shape); own=((H>4)&(H<32)&(S>.18)&(S<(.52 if ref is None else .62))&(V>.66)&al).astype(np.uint8); own=cv2.morphologyEx(own,cv2.MORPH_OPEN,E(3))
    nl,lab,st,_=cv2.connectedComponentsWithStats(own,connectivity=8)
    for i in range(1,nl):
        if st[i,4]<14: own[lab==i]=0
    hand=ref
    if ref is not None:
        # the right finger tips beside the barrel of a thin gun are hidden behind the wide ones, so they are not in ref
        if n in('v10','shotgun','spread'):
            q=((H>6)&(H<32)&(S>.2)&(S<.58)&(V>.68)&al&(v>25)&(v<135)&(np.abs(u)>14)&(np.abs(u)<75)).astype(np.uint8); q=cv2.morphologyEx(q,cv2.MORPH_OPEN,E(3)); hand=np.maximum(ref,q)
        own&=cv2.dilate(hand,E(37))
        ref=hand
    ok=((H>2)&(H<33)&(S>.15)&(V>.2)&al); far=cv2.dilate(own,E(41))==0; pan=far&(S>.55)&(V>.35)&al&(H<45); lim=.86
    if pan.sum()>400: lim=np.clip(np.percentile(S[pan],12)-.02,.70,.86)
    ok1=(ok&(S<lim)).astype(np.uint8); fg=own.copy()
    for _ in range(15): fg=cv2.dilate(fg,E(3))&ok1
    if ref is not None:
        # where the clean weapons show a finger, this weapon has one too, unless its paint covers it
        fg|=((cv2.erode(ref,E(3))>0)&ok&(S<(max(lim,.8) if pan.sum()>400 else 9))).astype(np.uint8); fg&=cv2.dilate(ref,E(37))
    fg=cv2.morphologyEx(fg|own,cv2.MORPH_CLOSE,E(5)); near=cv2.dilate(fg,E(5))>0
    if n=='frost_cannon': m=np.clip((S-.33)/.1,0,1)*np.clip((V-.3)/.12,0,1)*(H>170)
    else: m=np.clip((S-.40)/.14,0,1)*np.clip((V-.14)/.12,0,1)
    if n=='gravity_gun': m=np.maximum(m*(H>262),np.clip((S-.20)/.08,0,1)*np.clip((V-.2)/.1,0,1)*(H>268)*(H<325))
    if n=='time_freezer': m=np.maximum(m,np.clip((S-.26)/.1,0,1)*np.clip((V-.4)/.1,0,1)*(H>160)*(H<198))
    if n=='rocket_launcher': m=np.maximum(m,np.clip((S-.26)/.1,0,1)*np.clip((V-.2)/.1,0,1)*(H>42)*(H<85))
    if n=='rocket_pod': m*=np.clip((V-.36)/.1,0,1)
    keep=np.zeros_like(al)
    for lo,hi in KEEP.get(n,[]): keep|=(H>=lo)&(H<=hi)&(S>.35)&(V>.3)
    if n=='bio_rifle':      # the glass tank: the hull of the bright liquid
        q=((H>52)&(H<76)&(S>.45)&(V>.5)&(v<260)&al).astype(np.uint8); q=cv2.morphologyEx(q,cv2.MORPH_OPEN,E(3)); nl,lab,st,ce=cv2.connectedComponentsWithStats(q,connectivity=8)
        t=[i for i in range(1,nl) if st[i,4]>60 and v[int(ce[i][1]),int(ce[i][0])]<190 and abs(u[int(ce[i][1]),int(ce[i][0])])<75 and ce[i][1]<330]
        if t:
            b_=max(t,key=lambda i:st[i,4]); pts=np.argwhere(np.isin(lab,[i for i in t if np.hypot(*(ce[i]-ce[b_]))<95]))[:,::-1].astype(np.int32); hull=np.zeros(al.shape,np.uint8); cv2.fillConvexPoly(hull,cv2.convexHull(pts),1); keep|=(cv2.dilate(hull,E(9))>0)&(H>50)&(H<175)&(S>.12)&al
    k8=keep.astype(np.uint8); nl,lab,st,_=cv2.connectedComponentsWithStats(k8,connectivity=8)
    for i in range(1,nl):
        if st[i,4]<20: k8[lab==i]=0
    k8=cv2.dilate(cv2.morphologyEx(k8,cv2.MORPH_CLOSE,E(11)) if n in('pulse_rifle','portal_gun') else k8,E(3))
    stay=(fg>0)|(near&(H<34)&(H>2)&(S<lim+.04))|((k8>0)&al)
    m=(m*(im[...,3]/255.)).astype(np.float32); m[stay]=0; k=np.ones((3,3),np.uint8); m=cv2.morphologyEx(cv2.morphologyEx(m,cv2.MORPH_CLOSE,k),cv2.MORPH_OPEN,k); m[(fg>0)|((k8>0)&al)]=0
    if ref is not None:      # thin tongues of shadow between the gun and a finger are not paint
        core=cv2.dilate(cv2.morphologyEx((m>.4).astype(np.uint8),cv2.MORPH_OPEN,E(11)),E(5)); tz=(cv2.dilate(ref,E(29))>0)&(H<45); m[tz&(core==0)]=0
    if ref is not None:      # orange weapons: small warm spots in the hand are finger tips, not paint
        zone=cv2.dilate(ref,E(23))>0; nl,lab,st,_=cv2.connectedComponentsWithStats((m>.3).astype(np.uint8),connectivity=8)
        for i in range(1,nl):
            c=lab==i
            if st[i,4]<700 and np.median(H[c])<45 and (zone&c).sum()>.35*st[i,4]: m[c]=0; fg[c]=1
    nl,lab,st,_=cv2.connectedComponentsWithStats((m>.45).astype(np.uint8),connectivity=8); good=np.zeros(m.shape,np.uint8)
    lb=np.zeros(m.shape,np.uint8); big=[]
    for i in range(1,nl):
        if st[i,4]<40: continue
        c=lab==i; good[c]=1; uu,vv=u[c],v[c]
        if arms is None:    # first pass: a guess, the weapons then vote (an arm is at the same place on all of them)
            if np.mean(np.abs(uu)<16)<.02 and vv.mean()>40: lb[c]=1 if uu.mean()<0 else 2
            elif vv.mean()>230 and st[i,4]<4500: lb[c]=1 if DRC(f)>0 else 2
        else:
            q=[(arms==k_)[c].mean() for k_ in (1,2)]
            g=0
            if np.mean(np.abs(uu)<16)<.02 and vv.mean()>60: g=1 if uu.mean()<0 else 2
            if max(q)>.6: lb[c]=1+int(np.argmax(q))
            elif g and q[g-1]>.18 and st[i,4]<9000: lb[c]=g
            elif st[i,4]>2500 and n in('v10','shotgun'): lb[c]=arms[c]
    if arms is None: return m,lb
    m*=cv2.dilate(good,E(5))
    an=[]
    for q in (1,2):
        ys,xs=np.nonzero(lb==q); an+= [xs.mean(),ys.mean()] if len(xs)>60 else [-1,-1]
    # labels grow over their surroundings (nearest panel), so that edges stay clean at half size
    if good.any():
        _,near_=cv2.distanceTransformWithLabels(1-good,cv2.DIST_L2,5,labelType=cv2.DIST_LABEL_PIXEL); lut=np.zeros(near_.max()+1,np.uint8); lut[near_[good>0]]=lb[good>0]; lb=lut[near_]
    lb=lb.astype(np.float32)*127.5; lb[cv2.dilate(fg,E(5))>0]=64
    return m,lb,an
def DRC(f): g=re.match(r'c(\d+)_r(\d)',f); return DR[int(g[2])*21+int(g[1])]
ALL=sorted(os.path.basename(d)[7:] for d in glob.glob(A+'weapon_*') if os.path.exists(d+'/c10_r3.webp'))
def job(a):
    f,W,out=a; res=[]
    if f.startswith('reload'): ref=None; arms=0
    else:
        ref=fingers_ref(f); vote=0; k=0
        for n in ALL:
            if n in('v10','spread'): continue
            im=load(n,f)
            if im is None: continue
            _,lb=paint(im,n,f,ref); vote=vote+np.stack([lb==1,lb==2]).astype(np.float32); k+=1
        vote=vote/max(k,1); arms=np.where(vote.max(0)>.3,vote.argmax(0)+1,0).astype(np.uint8)
    for n in W:
        im=load(n,f)
        if im is None: continue
        a_=arms if ref is not None else np.zeros(im.shape[:2],np.uint8)
        m,lb,an=paint(im,n,f,ref,a_); h,w=m.shape; hw,hh=(w+1)//2,(h+1)//2
        g=np.vstack([cv2.resize(m,(hw,hh),interpolation=cv2.INTER_AREA)*255,cv2.resize(lb,(hw,hh),interpolation=cv2.INTER_NEAREST)]).clip(0,255).astype(np.uint8)
        os.makedirs(out+n,exist_ok=True); cv2.imwrite(f'{out}{n}/{f}.webp',cv2.merge([g]*3),[cv2.IMWRITE_WEBP_QUALITY,70]); res.append((n,f,an))
    return res
if __name__=='__main__':
    out=(sys.argv[1] if len(sys.argv)>1 else OUT).rstrip('/')+'/'; W=sys.argv[2].split(',') if len(sys.argv)>2 and sys.argv[2] else ALL; only=sys.argv[3].split(',') if len(sys.argv)>3 else None
    F=only or sorted({os.path.basename(p)[:-5] for n in W for p in glob.glob(f'{A}weapon_{n}/*.webp')})
    res={}
    with Pool() as p:
        for l in p.imap_unordered(job,[(f,W,out) for f in F]):
            for n,f,an in l: res.setdefault(n,{})[f]=an
    for n,d in res.items():
        T=np.full((9,21,4),np.nan)
        for f,an in d.items():
            g=re.match(r'c(\d+)_r(\d)',f)
            if g: T[int(g[2]),int(g[1])]=[x if x>=0 else np.nan for x in an]
        # smooth over the neighbouring views, so the pattern does not jump when a panel appears
        S=T.copy()
        for r in range(9):
            for c in range(21):
                w=T[max(0,r-1):r+2,max(0,c-2):c+3].reshape(-1,4)
                for q in range(4):
                    x=w[:,q]; x=x[~np.isnan(x)]; S[r,c,q]=np.median(x) if len(x) else -1
        open(f'{out}{n}/anchors.txt','w').write('\n'.join(' '.join(str(int(round(x))) for x in S[r,c]) for r in range(9) for c in range(21)))
