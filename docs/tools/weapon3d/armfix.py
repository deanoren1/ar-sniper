"""sheets of painted views whose far arm is missing, with the arm roughly put back in its exact place. armfix.py <module> <painted> <views> <tag> <hue|->"""
import sys,json,importlib; from gun import *
name,pd,V,tag,hue=sys.argv[1:6]; V=[tuple(map(int,q.split('_'))) for q in V.split(',')]; M=importlib.import_module(name).build(); H='/home/claude/rel/app/src/main/assets/weapon_v10/'; meta=[]
for k in range((len(V)+5)//6):
    S=np.zeros((1024,1536,3),np.uint8); S[...,1]=255
    for i,(c,r) in enumerate(V[k*6:k*6+6]):
        p=cv2.imread(f'{pd}/c{c:02d}_r{r}.webp',-1).astype(np.float32); h=cv2.imread(H+f'c{c:02d}_r{r}.webp',-1); gun=draw(M,c,r)[...,3]>128; x=np.where(gun[330:].any(0))[0]; cx=x.max()-40
        arm=(h[...,3]>128); arm[:,:cx]=0; arm[:300]=0; arm&=hue!='none'; v=np.zeros((520,765,3),np.float32); v[...,1]=255; v[arm]=(52,44,44)
        # the band of the sleeve that the old stock did not cover keeps its pads
        a=p[...,3:]/255; o=v*(1-a)+p[...,:3]*a; ys,xs=np.nonzero(np.abs(o-np.array([0,255,0])).sum(2)>30); x0,x1,y0=xs.min(),xs.max()+1,ys.min(); s=min(480/(x1-x0),480/(520-y0),1.25); X=(512-(x1-x0)*s)/2; Y=512-(520-y0)*s
        A=np.float32([[s,0,X-x0*s],[0,s,Y-y0*s]]); cy,cx_=i//3*512,i%3*512; S[cy:cy+512,cx_:cx_+512]=cv2.warpAffine(o.clip(0,255).astype(np.uint8),A,(512,512),flags=cv2.INTER_AREA if s<1 else cv2.INTER_CUBIC,borderValue=(0,255,0)); meta.append(dict(c=c,r=r,sheet=k,i=i,s=float(s),x=float(X),y=float(Y),bb=[int(x0),int(y0),int(x1),520]))
    cv2.imwrite(f'up/{tag}{k}.png',S)
json.dump(meta,open(f'{tag}.json','w')); print(k+1,'sheets')
