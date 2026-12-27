"""shotcut.py: cuts the 3x3 boards of first-person shots (black background) into sprites with alpha -> <out>/<weapon>_{fly,flash,hit}.webp
usage: shotcut.py <out> fp_a fp_b fl_a fl_b ht_a ht_b [pel]   (last 8 hex letters of the captured pictures)"""
import sys,glob,cv2,numpy as np,os
W=[['assault_rifle','smg','shotgun','frost_cannon','pulse_rifle','bio_rifle','flamethrower','minigun','rocket_pod'],
   ['grenade_launcher','mortar','rocket_launcher','portal_gun','tesla_blaster','time_freezer','gravity_gun','shield_projector','drone_launcher']]
BEAMS=('flamethrower','minigun','tesla_blaster','time_freezer')
PINCH=dict(flamethrower=0.16,minigun=0.10,tesla_blaster=0.10,time_freezer=0.12,shotgun=1,rocket_pod=1,rocket_launcher=0.75,pulse_rifle=0.55)
out=sys.argv[1]; os.makedirs(out,exist_ok=True)
rd=lambda i:cv2.imread(glob.glob(f'/tmp/claude-tool-results/*/*{i}.png')[0])[:,:,:3]
def alpha(c):
    f=np.clip(c.astype(np.float32)/255-0.012,0,1); m=f.max(2); lo=f.min(2)
    sat=1-lo/np.maximum(m,1e-3)                      # smoke, stone and metal are grey: they must cover what is behind them
    grey=np.clip((0.5-sat)/0.2,0,1)*np.clip((m-0.10)/0.1,0,1)
    a=m*(1-grey)+np.clip(m*2.6,0,1)*grey
    col=np.where(a[...,None]>0.004,f/np.maximum(a[...,None],0.004),0)
    return np.dstack([np.clip(col,0,1),a])
def box(a,t=0.06):
    ys=np.where((a>t).sum(1)>1)[0]; xs=np.where((a>t).sum(0)>1)[0]; return xs[0],ys[0],xs[-1]+1,ys[-1]+1
def save(im,p,q=88): cv2.imwrite(p,(im*255+.5).astype(np.uint8),[cv2.IMWRITE_WEBP_QUALITY,q])
def fly(c,name):
    s=alpha(c); x0,y0,x1,y1=box(s[...,3]); s=s[y0:y1,:]; h=len(s)
    head=s[:max(6,h//5),:,3]; cx=(head.sum(0)*np.arange(s.shape[1])).sum()/head.sum()
    r=int(max(cx-x0,x1-cx))+2; pad=cv2.copyMakeBorder(s,0,0,r,r,cv2.BORDER_CONSTANT); c0=int(round(cx))+r
    f=pad[:,c0-r:c0+r]; pinch=PINCH.get(name,0.40)   # the trail starts at the muzzle: its near end gets narrow again
    if pinch<1:
        t=np.arange(h)/h; k=1-(1-pinch)*np.clip((t-0.30)/0.70,0,1)**1.3; X,Y=np.meshgrid(np.arange(2*r,dtype=np.float32),np.arange(h,dtype=np.float32))
        p=f.copy(); p[...,:3]*=p[...,3:]; p=cv2.remap(p.astype(np.float32),((X-r)/k[:,None]+r).astype(np.float32),Y,cv2.INTER_LINEAR); p[...,:3]/=np.maximum(p[...,3:],1e-3); f=np.clip(p,0,1)
    end=0.06 if name in BEAMS else 0.22
    f[...,3]*=np.clip((h-np.arange(h))/(h*end),0,1)[:,None]                  # the tail melts away instead of ending in a cut
    xs=np.where((f[...,3]>0.02).any(0))[0]; q=int(max(r-xs[0],xs[-1]-r))+2; q=min(q,r)
    save(f[:,r-q:r+q],f'{out}/{name}_fly.webp')
ids=sys.argv[2:]
for k,(kind,i) in enumerate(zip(['fly','fly','flash','flash','hit','hit'],ids)):
    im=rd(i); H,Wd=im.shape[:2]; h3=Wd*2/9
    for n,name in enumerate(W[k%2]):
        r,c=divmod(n,3); cell=im[int(r*h3):min(H-1,int((r+1)*h3)),int(c*Wd/3):int((c+1)*Wd/3)]
        if kind=='fly': fly(cell,name); continue
        s=alpha(cell); m=cell.max(2).astype(np.float32); x0,y0,x1,y1=box(s[...,3])
        if kind=='hit':
            cx,cy=(x0+x1)/2,(y0+y1)/2; R=int(max(x1-x0,y1-y0)/2)+2
            p=cv2.copyMakeBorder(s,R,R,R,R,cv2.BORDER_CONSTANT); cx=int(cx)+R; cy=int(cy)+R; save(p[cy-R:cy+R,cx-R:cx+R],f'{out}/{name}_hit.webp')
        else:   # root (brightest low point) in the middle of the bottom edge
            b=(m>235); ys=np.where(b.sum(1)>2)[0]; yb=ys[-1]; xs=np.where(b[max(0,yb-6):yb+1].any(0))[0]; cx=int(xs.mean()); R=max(cx-x0,x1-cx)+2
            p=cv2.copyMakeBorder(s,0,0,R,R,cv2.BORDER_CONSTANT); save(p[y0:y1,cx:cx+2*R],f'{out}/{name}_flash.webp')
if len(ids)>6: fly(rd(ids[6])[:-2],'shotgun')
