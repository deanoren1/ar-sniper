import sys
from PIL import Image,ImageDraw
out=sys.argv[1]; W=940; ims=[]
for a in sys.argv[2:]:
    w,s=a.split(':'); p=Image.open(f'app/src/main/assets/journey/{w}/s{s}_world.jpg').convert('RGB'); q=Image.open(f'app/src/main/assets/journey/{w}/s{s}_photo.jpg'); h=round(W*q.height/q.width); p=p.resize((W,h)); d=ImageDraw.Draw(p)
    for i in range(1,20): d.line([(W*i/20,0),(W*i/20,h)],fill=(255,255,0) if i%2==0 else (120,120,0)); 
    for i in range(0,20,2): d.text((W*i/20+2,1),'%.1f'%(i/20),fill='red',stroke_width=2,stroke_fill='white')
    for i in range(1,10): d.line([(0,h*i/10),(W,h*i/10)],fill=(255,255,0)); d.text((2,h*i/10),'.%d'%i,fill='red',stroke_width=2,stroke_fill='white')
    d.text((W/2,2),a,fill='white',stroke_width=2,stroke_fill='black'); ims.append(p)
H=max(i.height for i in ims)+4; o=Image.new('RGB',(W*2+4,H*((len(ims)+1)//2)))
for k,i in enumerate(ims): o.paste(i,(k%2*(W+4),k//2*H))
o.save(out,quality=88); print(o.size)
