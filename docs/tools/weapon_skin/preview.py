"""Skins on the weapons with the game's own Kotlin filter. run([(weapon, cell, skin)...]) -> list of BGRA pictures.  Needs skin.jar (README)."""
import cv2,numpy as np,os,subprocess,sys
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from make_masks import A,MX,MY,DR,load
import re
JAR=os.environ.get('SKIN_JAR','/home/claude/work/skin.jar'); W='/tmp/skinw/'
def raw(a,f): # BGRA or grey -> ARGB ints
    if a.ndim==2: a=np.dstack([a,a,a,np.full(a.shape,255,np.uint8)])
    if a.shape[2]==3: a=np.dstack([a,np.full(a.shape[:2],255,np.uint8)])
    a.astype(np.uint8).tofile(f)   # little endian ARGB = B,G,R,A bytes
def pose(n,f,h,w,masks):
    g=re.match(r'c(\d+)_r(\d)',f)
    if not g:
        return f'{w*.5} {h*.3} 0 -1 -1 -1 -1'
    i=int(g[2])*21+int(g[1]); an=open(f'{masks}{n}/anchors.txt').read().split('\n')[i]
    return f'{(MX[i]-.15278)/.66389*w:.2f} {(MY[i]-.19753)/.80247*h:.2f} {DR[i]} {an}'
def run(jobs,masks=A+'weapon_skin/'):
    os.makedirs(W,exist_ok=True); L=[]
    for t in os.listdir(os.path.dirname(os.path.abspath(__file__))+'/tiles'): raw(cv2.imread(os.path.dirname(os.path.abspath(__file__))+'/tiles/'+t),W+t[:-4]+'.t')
    sh=[]
    for k,(n,f,s) in enumerate(jobs):
        im=load(n,f); h,w=im.shape[:2]; m=cv2.imread(f'{masks}{n}/{f}.webp',0); raw(im,f'{W}{k}.s'); raw(m,f'{W}{k}.m'); sh.append((h,w))
        L.append(f'{W}{k}.s {w} {h} {W}{k}.m {m.shape[1]} {m.shape[0]//2} {W}{s}.t skin_{s} {pose(n,f,h,w,masks)} {W}{k}.o')
    open(W+'jobs','w').write('\n'.join(L)); print(subprocess.run(['java','-cp',JAR,'SkinPreviewKt',W+'jobs'],capture_output=True,text=True))
    return [np.fromfile(f'{W}{k}.o',np.uint8).reshape(h,w,4) for k,(h,w) in enumerate(sh)]
