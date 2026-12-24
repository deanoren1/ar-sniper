"""Crate Balloon (industrial): balloon_split leaves slivers of neighbouring balloons in side/back frames.
Those frames are rebuilt: clean body (b0) + the whole balloons and strings of the front frame (2,0), aligned to the body.
Run after balloon_split.py."""
import numpy as np
from PIL import Image
from scipy import ndimage as ndi
B='app/src/main/res/drawable-nodpi/rig2_industrial_3_0'
im={k:np.array(Image.open(B+k+'.webp').convert('RGBA')) for k in ('','_b2','_b1','_b0')}
H,W=im[''].shape[0]//9,im[''].shape[1]//6
def cell(k,r,c): return im[k][r*H:(r+1)*H,c*W:(c+1)*W]
def body(r,c):
    lab,n=ndi.label(cell('_b0',r,c)[...,3]>128); z=ndi.sum(np.ones_like(lab),lab,range(1,n+1))
    m=lab==int(np.argmax(z))+1; ys,xs=np.where(ndi.binary_opening(m,iterations=6)); return (xs.min()+xs.max())/2, ys.min()
for k in ('_b2','_b1','_b0'):
    cell(k,7,1)[:]=cell(k,7,0); cell(k,7,4)[:]=cell('',7,4)
x0,y0=body(2,0); base=cell('_b0',2,0)[...,3]
patch={}
for k in ('_b2','_b1'):
    p=cell(k,2,0).copy(); p[int(y0)+14:]=0; p[...,3]=np.where((base>20)&(np.arange(H)[:,None]>y0),0,p[...,3]); patch[k]=Image.fromarray(p)
for r,cs in ((0,range(1,6)),(1,range(6)),(3,range(6)),(4,range(6))):
    for c in cs:
        x,y=body(r,c); b=Image.fromarray(cell('_b0',r,c).copy())
        for k,p in patch.items():
            o=Image.new('RGBA',(W,H)); t=Image.new('RGBA',(W,H)); t.paste(p,(round(x-x0),round(y-y0))); o.alpha_composite(t); o.alpha_composite(b); cell(k,r,c)[:]=np.array(o)
for k in ('_b2','_b1','_b0'): Image.fromarray(im[k]).save(B+k+'.webp',quality=82,method=5)
