"""guide sheets of all 189 views on the clean hands. sheets3.py <weapon>  -> <weapon>/g*.png + meta.json, up/<weapon>_g*.jpg"""
import sys,os,json,guns; from base import *; from cols import HUE
for name in sys.argv[1:]:
    os.makedirs(name,exist_ok=True); M=getattr(guns,name)(); K=[(m['c'],m['r']) for m in sorted(json.load(open(R+'docs/sprites_src/weapon/swap_meta.json')),key=lambda m:(m['sheet'],m['i']))]
    V=K+[(c,r) for r in range(9) for c in range(21) if (c,r) not in K]; meta=[]
    for k in range(32):
        S=np.zeros((1024,1536,3),np.uint8); S[...,1]=255
        for i,(c,r) in enumerate(V[k*6:k*6+6]):
            g=draw(M,c,r); b,old=hands(c,r,*HUE[name],gun=g[...,3]); al=b[...,3:]/255; v=np.float32([0,255,0]); o=v*(1-al)+b[...,:3]*al; al=g[...,3:]/255.; o=o*(1-al)+g[...,:3]*al
            ys,xs=np.nonzero(np.abs(o-v).sum(2)>40); x0,x1,y0=xs.min(),xs.max()+1,ys.min(); s=min(484/(x1-x0),484/(520-y0),1.25); x=(512-(x1-x0)*s)/2; y=512-(520-y0)*s
            A=np.float32([[s,0,x-x0*s],[0,s,y-y0*s]]); cy,cx=i//3*512,i%3*512; S[cy:cy+512,cx:cx+512]=cv2.warpAffine(o.clip(0,255).astype(np.uint8),A,(512,512),flags=cv2.INTER_AREA if s<1 else cv2.INTER_CUBIC,borderValue=(0,255,0)); meta.append(dict(c=c,r=r,sheet=k,i=i,s=float(s),x=float(x),y=float(y),bb=[int(x0),int(y0),int(x1),520]))
        cv2.imwrite(f'{name}/g{k}.png',S[...,::-1]); cv2.imwrite(f'up/{name}_g{k}.webp',S[...,::-1],[cv2.IMWRITE_WEBP_QUALITY,84])
    json.dump(meta,open(f'{name}/meta.json','w')); print(name,flush=True)
