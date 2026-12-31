import glob,os,numpy as np,cv2
from PIL import Image
D='/tmp/claude-tool-results/7ecabeba-d1eb-5a7c-ae61-73e010ea2272/'
fs=sorted(f for f in glob.glob(D+'*.png') if 1798699500000<int(f.split('blob-')[1].split('-')[0])<1798699570000)
# order inside one batch = the order given in the results
order='''8a0a6d36 mortar g
39f23859 grenade_launcher g
f6e89a42 minigun g
96885f1d flamethrower g
4073dd8a rocket_pod g
b5902b0a tesla_blaster g
f694c007 time_freezer g
51657e7e portal_gun g
6d5ff5e3 rocket_launcher m
556b5552 gravity_gun m
434a6e3c shield_projector m
2ddedb10 drone_launcher m
ba107aad ab_shock g
555d778c ab_shield g
0ecfbde5 ab_freeze g
536265e7 ab_bomb g
29d075da ab_turret m
b05f867f ab_heal m
4934feec ab_timeslow m
eabd7f87 skin_galaxy g
ad14e001 skin_arctic g
c4419a1a skin_volcano g
f780ff2c skin_candy g
065b9887 skin_jungle m
db3659bc skin_gold m'''
os.makedirs('out',exist_ok=True)
for l in order.split('\n'):
    h,n,k=l.split(); f=[x for x in fs if h in x][0]
    a=np.asarray(Image.open(f).convert('RGB')).astype(float)
    r,g,b=a[...,0],a[...,1],a[...,2]
    # how much of the key colour is in the pixel
    if k=='g': s=(g-np.maximum(r,b))/255; lo,hi=0.35,0.80
    else: s=(np.minimum(r,b)-g)/255; lo,hi=0.62,0.93
    key=np.array([0,255,0] if k=='g' else [255,0,255],float)
    dist=np.abs(a-key).max(2)
    hi_=70 if n=='gravity_gun' else 130
    al=np.clip((dist-26)/ (hi_-26),0,1)
    # only pixels connected to pure key (outside and holes) and a 3px rim may be transparent
    pure=(dist<40).astype(np.uint8)
    nl,lab,st,_=cv2.connectedComponentsWithStats(pure,connectivity=4)
    ok=np.zeros_like(pure)
    for i in range(1,nl):
        if st[i,4]>=60: ok[lab==i]=1
    # small holes painted in a darker shade of the key colour
    if n not in('gravity_gun','skin_candy','ab_heal'):
        if k=='g': hole=(g>95)&(g>1.7*np.maximum(r,b))
        else: hole=(np.minimum(r,b)>95)&(np.minimum(r,b)>2.4*g)&(np.abs(r-b)<90)
        ok[hole]=1; hole=cv2.dilate(hole.astype(np.uint8),np.ones((3,3),np.uint8))>0
    else: hole=np.zeros_like(pure)>0
    near=cv2.dilate(ok,np.ones((9,9),np.uint8)) if n in('ab_heal',) else cv2.dilate(ok,np.ones((5,5),np.uint8))
    al=np.where(near>0,al,1.0)
    inner=hole&(dist>=40)&(cv2.dilate((dist<40).astype(np.uint8),np.ones((7,7),np.uint8))==0)
    al=np.where(inner,0.0,al)
    # un-mix the key from the rim
    A=np.clip(al,0.05,1)[...,None]; c=np.clip((a-(1-A)*key)/A,0,255)
    rim=cv2.dilate((al<1).astype(np.uint8),np.ones((3,3),np.uint8))>0
    if k=='g': lim=np.maximum(c[...,0],c[...,2]); c[...,1]=np.where(rim,np.minimum(c[...,1],lim),c[...,1])
    else:
        ex=np.clip(np.minimum(c[...,0],c[...,2])-c[...,1],0,None)*(rim)
        if n!='gravity_gun' : c[...,0]-=ex; c[...,2]-=ex
        else:
            br=cv2.dilate((al<0.99).astype(np.uint8),np.ones((3,3),np.uint8))>0; e2=ex*br; c[...,0]-=e2*.75; c[...,2]-=e2*.45
    o=np.dstack([np.clip(c,0,255),al*255]).astype(np.uint8)
    # drop specks
    nl,lab,st,_=cv2.connectedComponentsWithStats((o[...,3]>20).astype(np.uint8),connectivity=8)
    for i in range(1,nl):
        if st[i,4]<250: o[lab==i]=0
    im=Image.fromarray(o); im=im.crop(im.getchannel('A').point(lambda v:255 if v>12 else 0).getbbox())
    q=min(620/im.width,440/im.height); im=im.resize((round(im.width*q),round(im.height*q)),Image.LANCZOS)
    im.save(f'out/arm_w_{n}.webp',quality=90,method=6)
ns=[l.split()[1] for l in order.split('\n')]
S=Image.new('RGB',(5*640,5*450),(20,20,90))
for i,n in enumerate(ns):
    im=Image.open(f'out/arm_w_{n}.webp').convert('RGBA'); S.paste(im,(i%5*640+10,i//5*450+5),im)
S.save('board.png')
