"""CHOOSE YOUR GAME art: Dean's new title (green screen) and the WORLD JOURNEY card with a calm blue frame.  python3 build.py title_green.png"""
import cv2,numpy as np,sys,os
R=os.path.abspath(os.path.dirname(__file__)+'/../../../')+'/app/src/main/res/drawable-nodpi/'
def c(h): return np.array([int(h[i:i+2],16) for i in (4,2,0)],np.float32)
sm=lambda x,a,b:(lambda t:t*t*(3-2*t))(np.clip((x-a)/(b-a),0,1))
# title
a=cv2.imread(sys.argv[1])[...,:3].astype(np.float32); b,g,r=a[...,0],a[...,1],a[...,2]
k=np.clip((g-np.maximum(r,b)-8)/150,0,1); outside=np.zeros(k.shape,np.uint8); n,l=cv2.connectedComponents((k>.5).astype(np.uint8))
for i in range(1,n):
    if (l==i).sum()>3000: outside[l==i]=1
al=np.where(cv2.dilate(outside,np.ones((25,25),np.uint8))>0,1-k,1.)
lim=np.maximum(r,b); a[...,1]=np.where(cv2.dilate(outside,np.ones((35,35),np.uint8))>0,np.minimum(g,lim*1.0+ (al>.99)*np.maximum(0,np.minimum(g-lim,0))),g)
o=np.dstack([a/np.maximum(al,.05)[...,None]*1. if False else a,al*255]).clip(0,255).astype(np.uint8); ys,xs=np.nonzero(o[...,3]>20); o=o[ys.min():ys.max()+1,xs.min():xs.max()+1]
h=240; o=cv2.resize(o,(round(o.shape[1]*h/o.shape[0]),h),interpolation=cv2.INTER_AREA); cv2.imwrite(R+'cg_title.webp',o,[cv2.IMWRITE_WEBP_QUALITY,95]); print('title',o.shape)
# journey: the neon frame is replaced by distance from the outer edge of the card
s=cv2.imread('journey_src.webp',-1); h,w=s.shape[:2]; pad=8
# an exact rounded rectangle (the old outline was wavy)
yg,xg=np.mgrid[0:h,0:w].astype(np.float32); RR=178.; qx=np.abs(xg-(w-1)/2)-(w/2-3-RR); qy=np.abs(yg-(h-1)/2)-(h/2-3-RR)
d=-(np.hypot(np.maximum(qx,0),np.maximum(qy,0))+np.minimum(np.maximum(qx,qy),0)-RR)
im=s[...,:3].astype(np.float32)
# purple glow that spilled on the picture: only near the frame, turned to shade
hs=cv2.cvtColor(s[...,:3],cv2.COLOR_BGR2HSV).astype(np.float32); pur=((hs[...,0]>125)&(hs[...,0]<170)&(hs[...,1]>90)).astype(np.float32); pur=cv2.GaussianBlur(pur,(0,0),2)
gl=(pur*(1-sm(d,66,100)))[...,None]; L=im.max(2,keepdims=True); im=im*(1-gl)+(c('14205A')*.55+L*np.array([.62,.36,.24])*.5)*gl
yy=np.linspace(0,1,h,dtype=np.float32)[:,None,None]
top,bot=c('7FA8FF'),c('2F57DC'); band=top*(1-yy)+bot*yy
navy=c('0B1440')
F=np.broadcast_to(navy,im.shape).copy()
t=sm(d,5,7)[...,None]; F=F*(1-t)+band*t
t=(sm(d,8,10)*(1-sm(d,12,15)))[...,None]*.55; F=F*(1-t)+c('C6D8FF')*t       # soft light on the outer lip
t=(sm(d,27,30)*(1-sm(d,34,36)))[...,None]; F=F*(1-t)+(c('D6E4FF')*(1-yy)+c('8FB2FF')*yy)*t   # inner line
t=sm(d,35,37)[...,None]; F=F*(1-t)+navy*t
t=sm(d,50,54)[...,None]; im=F*(1-t)+im*t
im*=(1-.45*(1-sm(d,52,78))*(d>52))[...,None]
A=sm(d,-1,1)*255
cv2.imwrite(R+'cg_journey.webp',np.dstack([im,A]).clip(0,255).astype(np.uint8),[cv2.IMWRITE_WEBP_QUALITY,93])
