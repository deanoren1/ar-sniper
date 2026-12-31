import cv2,numpy as np,glob,sys
D='/tmp/claude-tool-results/7ecabeba-d1eb-5a7c-ae61-73e010ea2272/'
def cut(h,key,out,W=640,H=460):
    a=cv2.imread(glob.glob(D+f'*{h}.png')[0])[...,:3].astype(np.float32); b,g,r=a[...,0],a[...,1],a[...,2]
    k=(g-np.maximum(r,b)) if key=='g' else (np.minimum(r,b)-g); k=np.clip((k-25)/170,0,1)
    n,l,st,_=cv2.connectedComponentsWithStats((k>.75).astype(np.uint8)); ok=np.zeros(k.shape,np.uint8)
    for i in range(1,n):
        if st[i,4]>120: ok[l==i]=1
    near=cv2.dilate(ok,np.ones((7,7),np.uint8))>0; al=np.where(near,1-k,1.)
    if key=='g': a[...,1]=np.where(near,np.minimum(g,np.maximum(r,b)),g)
    else:
        e=np.where(near,np.clip(np.minimum(r,b)-g,0,None),0); a[...,0]-=e; a[...,2]-=e
    m=(al>.3).astype(np.uint8); n,l,st,_=cv2.connectedComponentsWithStats(m); al[l!=1+st[1:,4].argmax()]=0
    o=np.dstack([a,al*255]).clip(0,255).astype(np.uint8); ys,xs=np.nonzero(o[...,3]>20); o=o[ys.min():ys.max()+1,xs.min():xs.max()+1]
    pm=o.astype(np.float32); pm[...,:3]*=pm[...,3:]/255; s=min(W/o.shape[1],H/o.shape[0]); pm=cv2.resize(pm,None,fx=s,fy=s,interpolation=cv2.INTER_AREA if s<1 else cv2.INTER_CUBIC); pm[...,:3]/=np.maximum(pm[...,3:],1)/255
    cv2.imwrite(out,pm.clip(0,255).astype(np.uint8),[cv2.IMWRITE_WEBP_QUALITY,93]); print(out,pm.shape)
