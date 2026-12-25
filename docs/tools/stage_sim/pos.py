import sys,subprocess
from PIL import Image,ImageDraw
import re
W=1000; import os; PRE=os.environ.get('PRE','n'); OUT=os.environ.get('OUT','/tmp/pos.jpg')
ims=[]
for s in sys.argv[1:]:
    w,n=s.split(':'); J=f'/home/claude/ar-sniper/app/src/main/assets/journey/{w}/s{n}_'
    out=subprocess.run(['java','-cp','/home/claude/work/agA/pos.jar:'+__import__('os').environ['JAR']+'','PosKt',f'/home/claude/work/h/{PRE}_{w}_{n}',J+'photo.jpg'],capture_output=True,text=True).stdout
    im=Image.open(J+'world.jpg').convert('RGB').resize((W,476)); d=ImageDraw.Draw(im,'RGBA')
    for l in out.split('\n'):
        if not l.startswith('POS'): continue
        _,m,k,x,y,r,t,sc=l.split(); x=float(x)*W; sc=float(sc); y=float(y)*476; r=float(r)*476*sc
        # figure: head top 1.2r above centre, feet r below; rise shows only the part above the waist line
        c=((0,255,0) if t=='true' else (255,0,0)) if m=='M' else (0,160,255)
        hw=.6*r
        if k=='rise': d.rounded_rectangle((x-hw,y-1.2*r,x+hw,y),hw*.8,fill=c+(110,),outline=c+(255,),width=2)
        else: d.rounded_rectangle((x-hw,y-1.2*r,x+hw,y+r),hw*.8,outline=c+(255,),fill=c+(50,),width=2)
    d.text((8,5),s,fill=(255,255,255)); ims.append(im)
o=Image.new('RGB',(2*W,476*((len(ims)+1)//2)))
for i,m in enumerate(ims): o.paste(m,(W*(i%2),476*(i//2)))
o.save(OUT,quality=85)
