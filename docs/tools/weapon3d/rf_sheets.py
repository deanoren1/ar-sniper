"""representative original frames, two large views per sheet (the size at which version 2 was approved)"""
from PIL import Image; import json
A='/home/claude/ar-sniper/app/src/main/assets/weapon_v10/'
import glob; print(sorted(p[len(A):] for p in glob.glob(A+'*') if '/c' not in p)[:20])
V=[(0,3),(20,3),(3,8),(17,8),(10,3),(10,8),(7,5),(14,4),(2,0),(18,0),(12,6),(1,6)]; M=[]
for k in range(6):
    S=Image.new('RGB',(1536,1024),(0,255,0))
    for i in (0,1):
        c,r=V[k*2+i]; im=Image.open(A+f'c{c:02d}_r{r}.webp').convert('RGBA'); bb=im.getchannel('A').point(lambda v:255*(v>20)).getbbox(); bb=(max(bb[0]-8,0),max(bb[1]-8,0),min(bb[2]+8,im.width),520); w,h=bb[2]-bb[0],bb[3]-bb[1]; z=min(748/w,980/h,1.6); v=im.crop(bb).resize((round(w*z),round(h*z)),3); x,y=i*768+(768-v.width)//2,1024-v.height; S.paste(v,(x,y),v); M.append(dict(sheet=k,c=c,r=r,bb=bb,x=x,y=y,w=v.width,h=v.height))
    S.save(f'rf/o{k}.png')
json.dump(M,open('rf/meta.json','w'))
