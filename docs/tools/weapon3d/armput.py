"""puts the painted arms (sheets fixed by ChatGPT) behind the existing paintings. armput.py <tag> <dir> <id0> <id1> .."""
import sys,json,glob,cv2,numpy as np; from PIL import Image
tag,d,*ids=sys.argv[1:]; meta=json.load(open(f'{tag}.json')); S=[]
for k in ids: im=cv2.imread(glob.glob(f'/tmp/claude-tool-results/*/*{k}.png')[0])[:,:,:3]; h=round(im.shape[1]*2/3); im=im[:min(h,im.shape[0]-1)]; im=cv2.copyMakeBorder(im,0,h-im.shape[0],0,0,cv2.BORDER_REPLICATE); S.append(cv2.resize(im,(1536,1024),interpolation=cv2.INTER_CUBIC))
g=lambda v:cv2.GaussianBlur(cv2.cvtColor(v,6),(0,0),1.5)
for m in meta:
    if m['sheet']>=len(S): continue
    x0,y0=m['i']%3*512,m['i']//3*512; f=S[m['sheet']][y0:y0+512,x0:x0+512].copy(); o=cv2.imread(f"up/{tag}{m['sheet']}.png")[y0:y0+512,x0:x0+512]; f[-4:]=f[-5]
    cc,W=cv2.findTransformECC(g(o),g(f),np.eye(2,3,dtype=np.float32),cv2.MOTION_AFFINE,(3,200,1e-6),None,5); f=cv2.warpAffine(f,W,(512,512),flags=cv2.INTER_CUBIC|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE)
    a=f.astype(np.float32); s=a[...,1]-np.maximum(a[...,0],a[...,2]); al=1-np.clip((s-26)/120,0,1); al[al<.08]=0; a[...,1]=np.minimum(a[...,1],np.maximum(a[...,0],a[...,2])+3); q=np.dstack([a*al[...,None],al*255]); z=1/m['s']
    q=cv2.warpAffine(q,np.float32([[z,0,m['bb'][0]-m['x']*z],[0,z,m['bb'][1]-m['y']*z]]),(765,520),flags=cv2.INTER_AREA if z<1 else cv2.INTER_LINEAR); q[-3:]=q[-4]
    p=cv2.imread(f"{d}/c{m['c']:02d}_r{m['r']}.webp",-1).astype(np.float32); pa=p[...,3:]/255; P=p.copy(); P[...,:3]*=pa
    # near the arm the fixed painting itself is used, elsewhere the old one
    new=(q[...,3]>128)&(p[...,3]<100); new=cv2.morphologyEx(new.astype(np.uint8),cv2.MORPH_OPEN,np.ones((9,9))); xs=np.where(new[330:].sum(0)>20)[0]; new[:,:max(xs.min()-0,300) if len(xs) else 765]=0; w=cv2.GaussianBlur(cv2.dilate(new,np.ones((9,9))).astype(np.float32),(0,0),2.5)[...,None]
    w=np.ones_like(w) if new.sum()<900 else w; r=P*(1-w)+q*w; a=np.maximum(r[...,3:]/255,1e-3); r[...,:3]/=a; r=r.clip(0,255).astype(np.uint8); Image.fromarray(cv2.cvtColor(r,cv2.COLOR_BGRA2RGBA)).save(f"{d}/c{m['c']:02d}_r{m['r']}.webp",quality=92,method=5); print(m['c'],m['r'],round(cc,3),int(new.sum()))
