"""Every hiding place of all 90 stages exactly as the GAME has it (photo analysis + what the painting changed), a pink figure in each, one board per 80.
Ids are the same ids as in the robots' close-ups. Look at the boards with your own eyes: the numbers of hideout_audit.py miss open tables and fences.
usage (from the repo root): python3 docs/tools/hideout_board.py ; needs dump.jar (SpotDump.kt + WorldSpots.kt made by stage_sim/world_spots.sh), output in /tmp/aud. --new: only places not yet approved in hideout_ok.txt"""
import subprocess,os,re,glob,json,numpy as np,cv2,sys
from concurrent.futures import ThreadPoolExecutor
H='/home/claude/work/h';J='app/src/main/assets/journey/';W,HH=1300,619
def stage(ws):
    w,n=ws; D=f'{H}/m_{w}_{n}'; subprocess.run(['bash',f'{H}/learn/prep_marks.sh',f'{w}:{n}'],capture_output=True); p=f'{J}{w}/s{n}_'
    
    for a,b in(('photo','k'),('world','w')):
        if os.path.exists(p+a+'.bin.gz'): open(f'{D}/analysis_cache/{b}.bin','wb').write(subprocess.run(['gunzip','-c',p+a+'.bin.gz'],capture_output=True).stdout)
        elif os.path.exists(f'{D}/analysis_cache/{b}.bin'): os.remove(f'{D}/analysis_cache/{b}.bin')
    PROP='box,barrel,ashcan,basket,bag,column,plant'; hide='plant,flower,palm,tree' if w in('jungle','forest') else PROP+(',rock,sculpture,tower,hill,mountain,pole' if w=='tundra' else '')
    for a,b in(('spotsoff.txt','spotsoff_k.txt'),('windows.bin','windows_k.bin'),('photo_floor.bin','floorpaint_k.bin')):
        if os.path.exists(f'{D}/{b}'): os.remove(f'{D}/{b}')
        if os.path.exists(p+a): open(f'{D}/{b}','wb').write(open(p+a,'rb').read())
    img=p+'world.jpg'; img=img if os.path.exists(img) else p+'photo.jpg'
    r=subprocess.run(['java','-Xmx900m','-cp',H+'/dump.jar','SpotDumpKt',D,p+'photo.jpg']+([img,hide] if 'world' in img else []),capture_output=True,text=True); im=cv2.resize(cv2.imread(img),(W,HH),interpolation=cv2.INTER_AREA)
    if r.returncode: print(ws,r.stderr[:200])
    M={};res=[];seen={}
    L=r.stdout.split('\n')
    for l in L:
        if l.startswith('MASK'): _,i,b=l.split(); M[i]=b
    for l in L:
        if not l.startswith('SPOT'): continue
        _,i,way,x,y,rr,m,cls,cx,cy,mw,mh,gw,gh=l.split()
        if (i,way) in seen: continue
        seen[(i,way)]=1; X,Y,R=float(x)*W,float(y)*HH,float(rr)*HH; cx,cy,mw,mh,gw,gh=map(int,(cx,cy,mw,mh,gw,gh))
        a=np.frombuffer(M[i].encode(),np.uint8).reshape(mh,mw)-48; full=np.zeros((gh,gw),np.uint8); full[cy:cy+mh,cx:cx+mw]=a[:gh-cy,:gw-cx]
        K=(cv2.resize(full*255,(W,HH))>127); box=np.zeros((HH,W),np.uint8); cv2.ellipse(box,(int(X),int(Y-.1*R)),(max(2,int(.8*R)),max(2,int(1.05*R))),0,0,360,1,-1)
        body=(box>0)&(K if way=='window' else ~K)
        ys,xs=np.nonzero(K); 
        # a point deep in the mask, for spotsoff
        dt=cv2.distanceTransform(K.astype(np.uint8),cv2.DIST_L2,3); py,px=np.unravel_index(dt.argmax(),dt.shape)
        c=int(max(48,2.4*R)); c=min(c,HH//2); x0=int(np.clip(X-c,0,W-2*c)); y0=int(np.clip(Y-c*.8,0,HH-2*c))
        v=im.copy(); v[body]=(v[body]*.25+np.array([255,60,255])*.75).astype(np.uint8)
        t=cv2.resize(v[y0:y0+2*c,x0:x0+2*c],(240,240)); res.append((dict(mask=M[i],g=[cx,cy,mw,mh,gw,gh],w=w,s=n,id=i,way=way,m=m,cls=cls,x=round(X),y=round(Y),r=round(R),off=((10 if m=='M' else 0)+px/W,py/HH)),t))
    return res
S=sorted({(re.search(r'journey/(\w+)/s(\d)_',f).groups()) for f in glob.glob(J+'*/s?_photo.jpg')} - {('toxic',str(k)) for k in range(6)}); S=[s for s in S if s[0]!='lab']
A=[]
with ThreadPoolExecutor(2) as ex:
    for r in ex.map(stage,S): A+=r
if '--new' in sys.argv:  # only places that are not in hideout_ok.txt (approved by eye): same stage and way, x within 110 of 1300 (the game picks a random point along the object), similar size
    ok=[l.split() for l in open('docs/tools/hideout_ok.txt') if l.strip()]
    known=lambda q:any(o[0]==f"{q['w']}{q['s']}" and o[1]==q['way'] and abs(int(o[2])-q['x'])<110 and abs(int(o[3])-q['y'])<26 and .8<q['r']/max(1,int(o[4]))<1.25 for o in ok)
    A=[r for r in A if not known(r[0])]
json.dump([a for a,_ in A],open('/tmp/aud/all.json','w')); print(len(S),len(A)); C=8;N=80
for s in range(0,len(A),N):
    B=np.zeros((258*((len(A[s:s+N])+C-1)//C),240*C,3),np.uint8)
    for k,(q,t) in enumerate(A[s:s+N]):
        y,x=k//C*258,k%C*240; B[y+18:y+258,x:x+240]=t; cv2.putText(B,f"{s+k} {q['w']}{q['s']} {q['way']}{q['id']}{q['m']} {q['cls'][:9]}",(x+2,y+13),0,.4,(0,255,255),1)
    cv2.imwrite(f'/tmp/aud/all{s//N}.jpg',B,[1,86])
