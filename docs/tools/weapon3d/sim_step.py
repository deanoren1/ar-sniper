"""plays the game's own aiming code (WeaponMatrix.kt) on a set of sprites. sim.py <sprites dir> <background> <out.mp4>"""
import sys,re,glob,subprocess,numpy as np,cv2; from axis import MX,MY,src,arr
DIR=arr('MATRIX_DIR'); D,BG,OUT=sys.argv[1:4]; W,H=1560,720; fps=60
spr={(int(p[-10:-8]),int(p[-6])):cv2.imread(p,-1).astype(np.float32) for p in glob.glob(D+'/c??_r?.webp')}
for v in spr.values(): v[...,:3]*=v[...,3:]/255
b=cv2.imread(BG); s=max(W/b.shape[1],H/b.shape[0]); b=cv2.resize(b,None,fx=s,fy=s,interpolation=cv2.INTER_AREA); y=(b.shape[0]-H)//2; x=(b.shape[1]-W)//2; b=b[y:y+H,x:x+W]
scale=min(.40/.5741,.22*W/(.3639*H*16/9)); fh=H*scale; fw=fh*16/9; fl=(W-fw)/2; ft=H-fh; piv=np.array([fl+fw*.47,H]); PIT=[-8,-5,-2,0,4,8,12,16,20]
rows=[r for r in range(9) if sum((c,r) in spr for c in range(21))>=5]
def err(cell,r,tx,ty):
    m=np.array([fl+fw*MX[cell],ft+fh*MY[cell]])-piv; a=np.radians(r); q=piv+[m[0]*np.cos(a)-m[1]*np.sin(a),m[0]*np.sin(a)+m[1]*np.cos(a)]; return np.degrees(np.arctan2(tx-q[0],max(q[1]-ty,1)))-DIR[cell]-r
def resid(cell,tx,ty):
    best=None; r0=-25.; f0=err(cell,r0,tx,ty)
    while r0<25:
        r1=min(r0+2,25); f1=err(cell,r1,tx,ty)
        if f0*f1<=0 and abs(f0-f1)<90:
            lo,hi=r0,r1
            for _ in range(14):
                m=(lo+hi)/2; 
                if f0*err(cell,m,tx,ty)<=0: hi=m
                else: lo=m
            if best is None or abs(lo)<abs(best): best=(lo+hi)/2
        r0,f0=r1,f1
    return best
path=[(.5,.42),(.62,.40),(.80,.42),(.92,.50),(.80,.30),(.62,.15),(.5,.12),(.36,.15),(.20,.28),(.08,.48),(.22,.42),(.38,.42),(.5,.45),(.58,.62),(.5,.70),(.42,.62),(.5,.42)]; seg=.75
from scipy.interpolate import CubicSpline
t=np.arange(len(path))*seg; cs=CubicSpline(t,np.array(path),bc_type='clamped'); ff=subprocess.Popen(['ffmpeg','-v','error','-y','-f','rawvideo','-pix_fmt','bgr24','-s',f'{W}x{H}','-r',str(fps),'-i','-','-c:v','libx264','-crf','18','-preset','fast','-pix_fmt','yuv420p','-movflags','+faststart',OUT],stdin=subprocess.PIPE)
col,row=10,rows[0]; used=set(); sw=0
for i in range(int(t[-1]*fps)):
    ax,ay=cs(i/fps); tx,ty=ax*W,min(ay*H,ft+fh*MY[3*21+10]-H*.08); pit=np.clip((.55-ay)/.45,0,1)*20 if ay<.55 else -np.clip((ay-.55)/.35,0,1)*8
    rp=0
    for r in range(8):
        if pit>=PIT[r]: rp=r+np.clip((pit-PIT[r])/(PIT[r+1]-PIT[r]),0,1)
    br=min(rows,key=lambda q:abs(rp-q)); pc=(col,row)
    if row not in rows or abs(rp-row)>abs(rp-br)+.8: row=br
    need={c:resid(row*21+c,tx,ty) for c in range(21) if (c,row) in spr}; ok={c:v for c,v in need.items() if v is not None}
    if ok:
        bc=min(ok,key=lambda c:abs(ok[c]))
        if need.get(col) is None or abs(need[col])>abs(ok[bc])+2.5: col=bc
    else: col=min(need,key=lambda c:abs(err(row*21+c,0,tx,ty)))
    if 'STEP' in __import__('os').environ and row==pc[1] and abs(col-pc[0])>1: # go through the views in between, one per frame
        n=pc[0]+(1 if col>pc[0] else -1)
        if need.get(n) is not None: col=n
    if pc!=(col,row) and 'LOG' in __import__('os').environ: print('t=%.2f %s -> %s tilt %s -> %s'%(i/fps,pc,(col,row),None if need.get(pc[0]) is None else round(need[pc[0]],1),None if need[col] is None else round(need[col],1)))
    sw+=pc!=(col,row); used.add((col,row)); cell=row*21+col; r=need[col]; r=np.clip(err(cell,0,tx,ty),-25,25) if r is None else r
    im=spr[col,row]; h,w=im.shape[:2]; cw=fw*.66389; drop=cw/2*(1-np.cos(np.radians(r))); fill=int(cw/2*np.sin(np.radians(abs(r))))+4; k=cw/w; im=np.vstack([im,np.repeat(im[-3:-2],int(fill/k)+4,0)])
    A=np.float32([[k,0,fl+fw*.15278],[0,fh*.80247/h,ft+fh*.19753]]); a=np.radians(r); Q=np.array([[np.cos(a),-np.sin(a)],[np.sin(a),np.cos(a)]]); A=np.c_[Q@A[:,:2],Q@(A[:,2]-piv)+piv+[0,drop]].astype(np.float32)
    l=cv2.warpAffine(im,A,(W,H),flags=cv2.INTER_LINEAR); f=(b*(1-l[...,3:]/255)+l[...,:3]).clip(0,255).astype(np.uint8)
    c=(int(ax*W),int(ay*H)); 
    for q,z in (((0,0,0),5),((255,255,255),2)):
        cv2.circle(f,c,22,q,z,cv2.LINE_AA)
        for dx,dy in ((1,0),(-1,0),(0,1),(0,-1)): cv2.line(f,(c[0]+dx*14,c[1]+dy*14),(c[0]+dx*30,c[1]+dy*30),q,z,cv2.LINE_AA)
    ff.stdin.write(f.tobytes())
ff.stdin.close(); ff.wait(); print('views used',len(used),'switches',sw)
