"""strips.py <weapon...> : removes a flat strip left at the bottom edge beside the arm (columns whose only pixels are in the last rows)"""
import sys,glob,numpy as np
from PIL import Image
for w in sys.argv[1:]:
    for f in sorted(glob.glob(f'{w}/out/*.webp')):
        im=Image.open(f).convert('RGBA'); a=np.asarray(im).copy(); m=a[...,3]>40; H=m.shape[0]
        top=np.where(m.any(0),m.argmax(0),H); flat=(top>=H-24)&(top<H)
        # a run of flat columns longer than 60 px with nearly the same height is not an arm
        x=0
        while x<len(flat):
            if flat[x]:
                e=x
                while e<len(flat) and flat[e]: e+=1
                if e-x>60 and np.ptp(top[x+6:e-6])<=5: a[H-30:,x:e]=0; print(f,x,e,top[x:e].min()); Image.fromarray(a).save(f,quality=92,method=6)
                x=e
            x+=1
