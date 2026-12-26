import sys,json,importlib,os; from gun import *
name,out=sys.argv[1:3]; os.makedirs(out,exist_ok=True); mod=importlib.import_module(name); M=mod.build(); OLD=mod.old(); meta=json.load(open(R+'docs/sprites_src/weapon/swap_meta.json')); G=np.zeros((6,1024,1536,3),np.uint8); G[...,1]=255; O=G.copy()
for m in meta:
    c,r=m['c'],m['r']; b=cv2.cvtColor(cv2.imread(R+f'app/src/main/assets/weapon_v10/c{c:02d}_r{r}.webp',-1),cv2.COLOR_BGRA2RGBA); g=draw(M,c,r); k=draw(OLD,c,r)[...,3]>128; bb=b[...,:3].astype(int); skin=(bb[...,0]>200)&(bb[...,0]-bb[...,2]>40)&(bb[...,0]-bb[...,2]<115); k=k&~skin; v=np.zeros((520,765,3),np.float32); v[...,1]=255
    al=b[...,3:]/255.; o=v*(1-al)+b[...,:3]*al; al=g[...,3:]/255.; o2=o.copy(); o2[k&(b[...,3]>30)]=(0,0,255); q=o2*(1-al)+g[...,:3]*al
    A=np.float32([[m['s'],0,m['x']-m['bb'][0]*m['s']],[0,m['s'],m['y']-m['bb'][1]*m['s']]]); y0,x0=m['i']//3*512,m['i']%3*512
    for D,i in ((O,o),(G,q)): D[m['sheet'],y0:y0+512,x0:x0+512]=cv2.warpAffine(i.clip(0,255).astype(np.uint8),A,(512,512),flags=cv2.INTER_AREA if m['s']<1 else cv2.INTER_CUBIC,borderValue=(0,255,0))
for k in range(6): cv2.imwrite(f'{out}/s{k}.png',O[k][...,::-1]); cv2.imwrite(f'{out}/g{k}.png',G[k][...,::-1])
