# the monsters of the main menu without the sticker outline (Dean, 31 Dec 2026): cut from the first title art and his mockup. A record of how it was done; needs the working files in /tmp
import cv2,numpy as np
U0=cv2.imread('/mnt/user-data/uploads/68c1dcd8-image.png')[...,:3]; T=cv2.imread('/tmp/old/title_art.jpg'); C=cv2.imread('/tmp/cut.png',-1); res=np.load('/tmp/res.npy',allow_pickle=True).item()
Z=1.7; h0,w0=U0.shape[:2]; hh,ww=int(h0*Z),int(w0*Z); U=cv2.resize(U0,(ww,hh),interpolation=cv2.INTER_CUBIC); b_=cv2.GaussianBlur(U,(0,0),1.6); U=cv2.addWeighted(U,1.5,b_,-.5,0)
P=cv2.resize(C[...,3],(ww,hh))>128
E=lambda k:cv2.getStructuringElement(2,(k,k))
def gc(img,prior,box,b1,b2,it=8):
    x0,y0,x1,y1=[int(v*Z) for v in box]; I=img[y0:y1,x0:x1]; p=prior[y0:y1,x0:x1].astype(np.uint8)
    n,l,st,_=cv2.connectedComponentsWithStats(p); p=(l==1+np.argmax(st[1:,4])).astype(np.uint8)
    fg=cv2.erode(p,E(b1)); far=cv2.dilate(p,E(b2))==0
    q=np.where(fg>0,1,np.where(far,0,np.where(p>0,3,2))).astype(np.uint8)
    cv2.grabCut(I,q,None,np.zeros((1,65)),np.zeros((1,65)),it,cv2.GC_INIT_WITH_MASK)
    r=((q==1)|(q==3)).astype(np.uint8); r=cv2.morphologyEx(r,cv2.MORPH_OPEN,E(5)); n,l,st,_=cv2.connectedComponentsWithStats(r); r=(l==1+np.argmax(st[1:,4])).astype(np.uint8)
    # fill pin holes
    inv=1-r; n,l,st,_=cv2.connectedComponentsWithStats(inv); 
    for i in range(1,n):
        if st[i,4]<120: r[l==i]=1
    o=np.zeros((hh,ww),np.uint8); o[y0:y1,x0:x1]=r; return o
O=np.zeros((hh,ww,3),np.float32); Al=np.zeros((hh,ww),np.float32)
def put(img,mask,soft=1.0,er=.62):
    global O,Al
    a=cv2.GaussianBlur(mask.astype(np.float32),(0,0),soft); a=np.clip((a-er)/(1-er)*1.6,0,1)
    # edge colours come from inside, so no sky shows in the rim
    core=cv2.erode(mask,E(5)); blank=((mask>0)&(core==0))|((mask==0)&(cv2.dilate(mask,E(7))>0))
    num=cv2.GaussianBlur(img.astype(np.float32)*core[...,None],(0,0),2.2); den=cv2.GaussianBlur(core.astype(np.float32),(0,0),2.2)[...,None]
    f=num/np.maximum(den,1e-3); d=np.linalg.norm(img-f,axis=2); I=np.where((blank&(den[...,0]>.02)&(img[...,0]>120)&(img[...,0]>img[...,2]*1.25)&SKYFIX)[...,None],f,img)
    O=O*(1-a[...,None])+I*a[...,None]; Al=np.maximum(Al,a)
def peel(img,mask,pred,ylim=None,n=70):
    """takes background coloured pixels off the edge, from the outside in"""
    b,g,r=[img[...,k].astype(int) for k in range(3)]; p=pred(r,g,b)
    if ylim: p=p.copy(); p[:int(ylim*Z)]=False
    m=mask.copy(); reach=((m==0)).astype(np.uint8)
    for _ in range(n):
        nr=((cv2.dilate(reach,np.ones((3,3),np.uint8))>0)&p|(reach>0)).astype(np.uint8)
        if (nr==reach).all(): break
        reach=nr
    m[reach>0]=0; m=cv2.morphologyEx(m,cv2.MORPH_OPEN,E(5)); k,l,st,_=cv2.connectedComponentsWithStats(m); return (l==1+np.argmax(st[1:,4])).astype(np.uint8)
def old(n):
    M=res[n].copy(); M[:,:2]/=Z; return cv2.warpAffine(T,M,(ww,hh),flags=cv2.INTER_LINEAR|cv2.WARP_INVERSE_MAP)
hsv=cv2.cvtColor(U,cv2.COLOR_BGR2HSV)
SKYFIX=True
# balloons: discs fitted on the red of the mockup; the strip under the logo is painted from the disc itself
red=((hsv[...,0]<8)|(hsv[...,0]>165))&(hsv[...,1]>110)&(hsv[...,2]>150)
def disc(cx,cy,rx,ry,ang=0): m=np.zeros((hh,ww),np.uint8); cv2.ellipse(m,((cx*Z,cy*Z),(2*rx*Z,2*ry*Z),ang),1,-1); return m
np.save('/tmp/st.npy',0)
bal=[('l',741,266,71,70),('r',944,274,70,71),('c',840,232,77,77)]
UB=U.copy()
logo=np.zeros((hh,ww),np.uint8); logo[:int(170*Z)]=1; logo=cv2.dilate((((hsv[...,2]<90)|(hsv[...,0]>95)&(hsv[...,0]<125)|((hsv[...,0]>8)&(hsv[...,0]<40)))&(logo>0)).astype(np.uint8),E(9))
for n_,cx,cy,rx,ry in bal:
    d=disc(cx,cy,rx,ry); I=UB.copy()
    bad=((d>0)&(~red)&(np.arange(hh)[:,None]<174*Z)&(n_=='c')).astype(np.uint8); bad=cv2.dilate(bad,E(9))&d
    if n_=='c':
        y1=int(177*Z)
        for y in range(y1): 
            k=(d[y]>0); I[y][k]=(UB[y1][k].astype(float)*(1-.10*(y1-y)/y1)).astype(np.uint8)
    q=I.astype(int); d[(q[...,0]>q[...,2]+10)&(np.arange(hh)[:,None]>(cy+ry*.3)*Z)]=0; d=cv2.morphologyEx(d,cv2.MORPH_OPEN,E(7)); put(I,d,1.4,.45)
# knots and strings
str_=np.zeros((hh,ww),np.uint8)
for (x0,y0,x1,y1) in ((745,328,780,372),(812,306,846,352),(896,334,934,376)):
    s_=np.s_[int(y0*Z):int(y1*Z),int(x0*Z):int(x1*Z)]; q=U[s_].astype(int); m=((q[...,0]<q[...,2]+25)|(q.max(2)<95)).astype(np.uint8); str_[s_]=cv2.morphologyEx(m,cv2.MORPH_OPEN,E(3))
put(U,str_,.8,.4)
X=np.arange(ww)[None,:]/Z; Y=np.arange(hh)[:,None]/Z
bodyP=P&((Y>354)|((Y>334)&(X>852)&(X<906)))
o_=old('orange'); put(o_,peel(o_,gc(o_,bodyP,(660,320,1005,590),13,31),lambda r,g,b:((b>r+40)&(b>150))|((b>185)&(g>185)&(r>150)&(b>r))))
o_=old('blue'); put(o_,peel(o_,gc(o_,P&~((Y>430)&(X<590)&(Y-430>(590-X)*0+0)&(X<515)),(470,275,690,452),11,29),lambda r,g,b:((r>120)&(g>150)&(b>190))|((g>r+60)&(g>178))|((r>b)&(g>90)&(g<200)&(b<150)&(r<230)&(g>r*.6))))
o_=old('green'); put(o_,peel(o_,gc(o_,P,(975,300,1160,490),11,27),lambda r,g,b:((b>g+22)&(b>170))|((r>190)&(g>205)&(b>205))))
o_=old('red'); put(o_,peel(o_,gc(o_,P&((Y>446)|((X<528)&(Y>418))),(365,405,625,625),13,27),lambda r,g,b:((b>r+30)&(b>140))|((g>r*.62)&(r>90)&(b<215)&(b>60)&(X>470))|((g>150)&(b>140))|((X<395)&(r>120)&(g>60)&(g<r*.75)&(Y>570)&(b>15)&(g>r*.45))|((X<430)&(Y>570)&(g>r*.6)&(g>70))))
SKYFIX=False; pp=P&(Y<601)
put(U,peel(U,gc(U,pp,(1090,405,1322,603),9,13),lambda r,g,b:((g>r+15)&(g>150))|((r>200)&(g>200)),540))
o=np.dstack([O,Al*255]).clip(0,255).astype(np.uint8); ys,xs=np.nonzero(Al>.1); o=o[ys.min():ys.max()+1,xs.min():xs.max()+1]; print(o.shape); cv2.imwrite('/tmp/new.png',o)
a=o[...,3:]/255.; v=lambda c:(o[...,:3]*a+np.array(c)*(1-a)).astype(np.uint8)
cv2.imwrite('/tmp/a.png',v((235,190,90)))
