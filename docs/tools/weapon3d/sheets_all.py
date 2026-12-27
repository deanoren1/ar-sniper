"""guide sheets for the views that are not in swap_meta.json. sheets_all.py <module> <out dir>"""
import sys,json,importlib,os; from gun import *
name,out=sys.argv[1:3]; mod=importlib.import_module(name); M=mod.build(); OLD=mod.old(); have={(m['c'],m['r']) for m in json.load(open(R+'docs/sprites_src/weapon/swap_meta.json'))}
# neighbours share a sheet, so the six views of a sheet look alike
V=[(c,r) for r in range(9) for c in range(21) if (c,r) not in have]; meta=[]
for k in range((len(V)+5)//6):
    S=np.zeros((1024,1536,3),np.uint8); S[...,1]=255
    for i,(c,r) in enumerate(V[k*6:k*6+6]):
        b=cv2.cvtColor(cv2.imread(R+f'app/src/main/assets/weapon_v10/c{c:02d}_r{r}.webp',-1),cv2.COLOR_BGRA2RGBA); g=draw(M,c,r); kk=draw(OLD,c,r)[...,3]>128; bb=b[...,:3].astype(int); skin=(bb[...,0]>200)&(bb[...,0]-bb[...,2]>40)&(bb[...,0]-bb[...,2]<115); kk=kk&~skin
        v=np.zeros((520,765,3),np.float32); v[...,1]=255; al=b[...,3:]/255.; o=v*(1-al)+b[...,:3]*al; o[kk&(b[...,3]>30)]=(0,0,255); al=g[...,3:]/255.; o=o*(1-al)+g[...,:3]*al
        ys,xs=np.nonzero(np.maximum(b[...,3],g[...,3])>20); x0,x1,y0=xs.min(),xs.max()+1,ys.min(); s=min(480/(x1-x0),480/(520-y0),1.25); x=(512-(x1-x0)*s)/2; y=512-(520-y0)*s
        A=np.float32([[s,0,x-x0*s],[0,s,y-y0*s]]); cy,cx=i//3*512,i%3*512; S[cy:cy+512,cx:cx+512]=cv2.warpAffine(o.clip(0,255).astype(np.uint8),A,(512,512),flags=cv2.INTER_AREA if s<1 else cv2.INTER_CUBIC,borderValue=(0,255,0)); meta.append(dict(c=c,r=r,sheet=6+k,i=i,s=float(s),x=float(x),y=float(y),bb=[int(x0),int(y0),int(x1),520]))
    cv2.imwrite(f'{out}/g{6+k}.png',S[...,::-1]); cv2.imwrite(f'up/{name}_g{6+k}.jpg',S[...,::-1],[1,93,cv2.IMWRITE_JPEG_SAMPLING_FACTOR,cv2.IMWRITE_JPEG_SAMPLING_FACTOR_444])
json.dump(meta,open('meta_all.json','w')); print(len(V),k+1,'sheets')
