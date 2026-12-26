"""painted sheets -> game sprites, each cell aligned to its 3D blockout. place.py <module> <dir> <out>"""
import sys,json,importlib,os; from gun import *; from PIL import Image
name,D,OUT=sys.argv[1:4]; os.makedirs(OUT,exist_ok=True); M=importlib.import_module(name).build(); meta=json.load(open(R+'docs/sprites_src/weapon/swap_meta.json'))
# leftovers of the old magazine that ChatGPT kept (dark grey pixels inside this polygon of the cell)
ERASE={'flame':[(0,7,[(392,288),(460,288),(460,390),(368,390),(368,352)]),(2,7,[(394,288),(460,288),(460,390),(372,372),(376,345)])]}
def key(a):
    a=a.astype(np.float32); s=a[...,1]-np.maximum(a[...,0],a[...,2]); al=1-np.clip((s-26)/120,0,1); al[al<.08]=0; a[...,1]=np.minimum(a[...,1],np.maximum(a[...,0],a[...,2])+3); return np.dstack([a,al*255])
tone=[]; out={}
for m in meta:
    c,r=m['c'],m['r']; x0,y0=m['i']%3*512,m['i']//3*512; p=cv2.imread(f"{D}/p{m['sheet']}.png")[y0:y0+512,x0:x0+512,::-1].copy(); g=cv2.imread(f"{D}/g{m['sheet']}.png")[y0:y0+512,x0:x0+512,::-1].copy()
    A=np.float32([[m['s'],0,m['x']-m['bb'][0]*m['s']],[0,m['s'],m['y']-m['bb'][1]*m['s']]]); gm=cv2.warpAffine(draw(M,c,r)[...,3],A,(512,512)); w=cv2.dilate(gm,np.ones((13,13),np.uint8))
    f=lambda im:cv2.GaussianBlur(np.dstack([im[...,0]*1.0,im[...,1]*(im[...,1]<im[...,0]+40)*1.0]).astype(np.float32).mean(2),(0,0),2)
    try: cc,W=cv2.findTransformECC(f(g),f(p),np.float32([[1,0,0],[0,1,0]]),cv2.MOTION_AFFINE,(3,200,1e-6),(w>0).astype(np.uint8)*255,5)
    except cv2.error as e: cc,W=0,np.float32([[1,0,0],[0,1,0]])
    mid=W@np.array([256,300,1])-[256,300]
    if cc<.7 or np.abs(mid).max()>25: print('CHECK',c,r,cc,mid); W=np.float32([[1,0,0],[0,1,0]])
    for cc_,rr_,poly in ERASE.get(name,[]):
        if (cc_,rr_)==(c,r): e=cv2.fillPoly(np.zeros((512,512),np.uint8),[np.array(poly)],1)>0; e&=(p.max(2)<150)&(p.max(2).astype(int)-p.min(2)<40); e=cv2.dilate(e.astype(np.uint8),np.ones((3,3),np.uint8))>0; p[e]=(0,255,0)
    k=key(p); k[...,:3]*=k[...,3:]/255
    z=1/m['s']; B=np.float32([[z,0,m['bb'][0]-m['x']*z],[0,z,m['bb'][1]-m['y']*z]]); inv=cv2.invertAffineTransform(W); F=(np.vstack([B,[0,0,1]])@np.vstack([inv,[0,0,1]]))[:2]
    q=cv2.warpAffine(k,F.astype(np.float32),(765,520),flags=cv2.INTER_AREA if z<1 else cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT); al=np.maximum(q[...,3:]/255,1e-3); q[...,:3]/=al
    # arms must reach the bottom edge: copy the last full rows down
    a=q[...,3]; rows=np.where(a.max(1)>200)[0]; last=rows[-1]
    if last>490: q[min(last,519)-4:]=q[min(last,519)-5]
    n,lab,st,_=cv2.connectedComponentsWithStats((q[...,3]>40).astype(np.uint8)); 
    for i in range(1,n):
        if st[i,4]<600: q[lab==i]=0
    out[c,r]=q; gun=(draw(M,c,r)[...,3]>250)&(q[...,3]>250); red=gun&(q[...,0]>150)&(q[...,1]<70); tone.append(((c,r),q[red][:,:3].mean(0),cc,mid))
t0=np.mean([t[1] for t in tone],0)
for (k,t,cc,mid) in tone:
    print(k,np.round(t).astype(int),round(cc,3),np.round(mid,1)); q=out[k]; q[...,:3]*=1+(t0[0]/t[0]-1)*.8; Image.fromarray(q.clip(0,255).astype(np.uint8)).save(f'{OUT}/c{k[0]:02d}_r{k[1]}.webp',quality=92,method=6)
