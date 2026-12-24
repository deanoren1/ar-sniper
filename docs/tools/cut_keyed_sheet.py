"""Cuts a grid sheet on flat green/magenta into transparent sprites (soft edges, no colour spill).
cut(sheet, cols, rows, key, erase) -> list of RGBA images, cropped to content. erase: rects (x0,y0,x1,y1) to clear first."""
import numpy as np, cv2
from PIL import Image
def cut(path,cols,rows,key,gw,gh,erase=()):
    a=np.asarray(Image.open(path).convert('RGB').crop((0,0,int(gw),int(gh)))).astype(np.float32).copy()
    kc=np.array((0,255,0) if key=='g' else (255,0,255),np.float32)
    for x0,y0,x1,y1 in erase: a[y0:y1,x0:x1]=kc
    r,g,b=a[...,0],a[...,1],a[...,2]
    ex=(g-np.maximum(r,b)) if key=='g' else (np.minimum(r,b)-g)       # how much of the key colour is in the pixel
    al=np.clip(1-(ex-20)/ (190),0,1)
    # solid colours that merely lean to the key colour (leaves, violet glass) stay solid: only pixels close to the key fade
    d=np.sqrt(((a-kc)**2).sum(-1)); near=np.clip((d-70)/110,0,1)
    al=np.maximum(al*near,np.where(d>210,1,0)*1.0)
    # leaves / violet far from any background pixel are fully opaque
    bg=(d<60).astype(np.uint8); dist=cv2.distanceTransform(1-bg,cv2.DIST_L2,5); al=np.where(dist>7,1,al)
    rgb=a.copy(); w=al[...,None]; rgb=np.where(w>0.02,(a-(1-w)*kc)/np.maximum(w,0.02),0).clip(0,255)
    edge=dist<=7
    if key=='g': rgb[...,1]=np.where(edge&(al<0.98),np.minimum(rgb[...,1],np.maximum(rgb[...,0],rgb[...,2])),rgb[...,1])
    else:
        m=np.where(edge&(al<0.98),np.maximum(rgb[...,1],np.minimum(rgb[...,0],rgb[...,2])*0.75),0)
        for c in (0,2): rgb[...,c]=np.where((edge&(al<0.98))&(rgb[...,0]>rgb[...,1])&(rgb[...,2]>rgb[...,1]),np.minimum(rgb[...,c],m+40),rgb[...,c])
    if key=='g':   # trails: green light mixed into yellow/violet wisps
        soft=cv2.dilate((al<0.9).astype(np.uint8),np.ones((5,5),np.uint8))>0
        lean=soft&(rgb[...,1]>np.maximum(rgb[...,0],rgb[...,2])*1.02)
        k=np.maximum(rgb[...,0],rgb[...,2]); al=np.where(lean,al*np.clip(k/np.maximum(rgb[...,1],1),0,1),al); rgb[...,1]=np.where(lean,k*0.92,rgb[...,1])
    out=np.dstack([rgb,al*255]).astype(np.uint8); H,W=al.shape; cw,ch=W/cols,H/rows; res=[]
    # objects are taken whole, by connected parts, so nothing is cut at the cell border
    n,lab,st,cen=cv2.connectedComponentsWithStats((al>0.08).astype(np.uint8),connectivity=8)
    cell=lambda i:(min(rows-1,int(cen[i][1]/ch)),min(cols-1,int(cen[i][0]/cw)))
    own={i:cell(i) for i in range(1,n) if st[i][4]>=12}
    for ry in range(rows):
        for cx in range(cols):
            ids=[i for i in own if own[i]==(ry,cx)]
            if not ids: res.append(None); continue
            m=np.isin(lab,ids); ys,xs=np.nonzero(m); t=out.copy(); t[...,3]=np.where(m,t[...,3],0)
            res.append(Image.fromarray(t[ys.min():ys.max()+1,xs.min():xs.max()+1]))
    return res
