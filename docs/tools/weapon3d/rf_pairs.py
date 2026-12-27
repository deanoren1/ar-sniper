import cv2,json,numpy as np
M=json.load(open('rf/meta.json')); A='/home/claude/ar-sniper/app/src/main/assets/weapon_v10/'
def fg(im): f=im.astype(np.float32); return 1-np.clip((f[...,1]-np.maximum(f[...,0],f[...,2]))/200,0,1)
def ex(f): 
    im=cv2.imread(f); return im
out=[]
for i,m in enumerate(M):
    o=cv2.imread(f"rf/o{m['sheet']}.png"); p=cv2.imread(f"rf/p{m['sheet']}.png")
    p[-3:]=p[-4]; 
    x,y,w,h=m['x'],m['y'],m['w'],m['h']; X0=max(x-10,0); X1=min(x+w+10,1536); Y0=max(y-10,0)
    a=o[Y0:1024,X0:X1]; b=p[Y0:1024,X0:X1]; ga=cv2.cvtColor(a,6); gb=cv2.cvtColor(b,6)
    W=np.eye(2,3,dtype=np.float32); cc,W=cv2.findTransformECC(ga,gb,W,cv2.MOTION_AFFINE,(3,200,1e-6),None,5)
    b=cv2.warpAffine(b,W,(a.shape[1],a.shape[0]),flags=cv2.INTER_CUBIC+cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE)
    ma=fg(a); mb=fg(b); iou=np.minimum(ma,mb).sum()/np.maximum(ma,mb).sum()
    d=cv2.DISOpticalFlow_create(2); d.setFinestScale(1); gb=cv2.cvtColor(b,6)
    f=d.calc(ga,gb,None); f=cv2.GaussianBlur(f,(0,0),5); H,WW=ga.shape; gx,gy=np.meshgrid(np.arange(WW,dtype=np.float32),np.arange(H,dtype=np.float32))
    b2=cv2.remap(b,gx+f[...,0],gy+f[...,1],cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE)
    print(i,m.get('c'),m.get('r'),m.get('reload'),'ecc %.3f iou %.3f flow med %.2f p99 %.2f'%(cc,iou,np.median(np.hypot(*f.transpose(2,0,1))[ma>.5]),np.percentile(np.hypot(*f.transpose(2,0,1))[ma>.5],99)))
    bb=m['bb']; bw,bh=bb[2]-bb[0],bb[3]-bb[1]
    c=b2[y-Y0:y-Y0+h,x-X0:x-X0+w]; c=cv2.resize(c,(bw,bh),interpolation=cv2.INTER_AREA)
    n=A+(f"reload_{m['reload']:02d}.webp" if 'reload' in m else f"c{m['c']:02d}_r{m['r']}.webp"); s=cv2.imread(n,-1)[bb[1]:bb[3],bb[0]:bb[2]]
    np.savez(f'rf/pair{i}.npz',s=s,t=c)
    out.append(np.hstack([cv2.resize(np.uint8(s[...,:3]*(s[...,3:]/255.)+np.array([90,90,90])*(1-s[...,3:]/255.)),(380,380)),cv2.resize(c,(380,380))]))
cv2.imwrite('rf/pairs.jpg',np.vstack([np.hstack(out[k:k+2]) for k in (0,2,12)]))
