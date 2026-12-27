"""shotsim.py <background> <out.mp4> <sheet.jpg>: plays ShotFx.kt (its own STYLES) on every weapon, seen by the player"""
import sys,re,os,cv2,numpy as np,subprocess
BGF,OUT,SHEET=sys.argv[1:4]; ROOT='/home/claude/rel/app/src/main/'
src0=open('sim_step.py').read(); core=src0[:src0.index('path=[')]
kt=open(ROOT+'java/com/arsniper/ui/game/ShotFx.kt').read(); ST={}
for n,a in re.findall(r'"(\w+)" to Style\((.*?)\)[,\n]',kt):
    d=dict(arc=0,spin=0,hitSeconds=.22,flash=.30,beam=False); pos=['seconds','near','far','hit']
    for i,x in enumerate(a.split(', ')):
        k,v=x.split(' = ') if ' = ' in x else (pos[i],x); d[k]=(v=='true') if v in('true','false') else float(v.rstrip('f'))
    ST[n]=d
rd=lambda p:cv2.imread(p,-1).astype(np.float32)
def over(f,im,at,ang,w,h,pv,al,W,H):
    if w<1 or h<1: return f
    ih,iw=im.shape[:2]; a=np.radians(ang); c,s=np.cos(a),np.sin(a); kx,ky=w/iw,h/ih
    A=np.float32([[c*kx,-s*ky,at[0]+c*(-w/2)-s*(-h*pv)],[s*kx,c*ky,at[1]+s*(-w/2)+c*(-h*pv)]])
    p=im.copy(); p[...,:3]*=p[...,3:]/255; l=cv2.warpAffine(p,A,(W,H),flags=cv2.INTER_LINEAR)*al
    return f*(1-l[...,3:]/255)+l[...,:3]
sys.argv=['x','frost_cannon/out',BGF,'/dev/null']
rows_=[]; ff=None; hand=[('frost_cannon','frost_cannon'),('pulse_rifle','pulse_rifle'),('bio_rifle','bio_rifle')]
for k,(n,d) in enumerate(ST.items()):
    own=ROOT+'assets/weapon_'+n; own=own if os.path.isdir(own) else ('bio_rifle/out' if n=='bio_rifle' else ROOT+'assets/weapon_v10')
    sys.argv=['x',own,BGF,'/dev/null']; g={}; exec(core.replace('c??_r?.webp','c??_r5.webp'),g); W,H,fps=g['W'],g['H'],60
    ax,ay=[(.5,.36),(.72,.34),(.28,.38)][k%3]; tx,ty=ax*W,min(ay*H,g['ft']+g['fh']*g['MY'][73]-H*.08)
    row=5; need={c:g['resid'](row*21+c,tx,ty) for c in range(21)}; ok={c:v for c,v in need.items() if v is not None}; col=min(ok,key=lambda c:abs(ok[c])); r=ok[col]; cell=row*21+col
    im=g['spr'][col,row]; h,w=im.shape[:2]; cw=g['fw']*.66389; piv=g['piv']; q=cw/w; im=np.vstack([im,np.repeat(im[-3:-2],60,0)])
    A=np.float32([[q,0,g['fl']+g['fw']*.15278],[0,g['fh']*.80247/h,g['ft']+g['fh']*.19753]]); a=np.radians(r); Q=np.array([[np.cos(a),-np.sin(a)],[np.sin(a),np.cos(a)]]); A=np.c_[Q@A[:,:2],Q@(A[:,2]-piv)+piv].astype(np.float32)
    gun=cv2.warpAffine(im,A,(W,H)); m=Q@(np.array([g['fl']+g['fw']*g['MX'][cell],g['ft']+g['fh']*g['MY'][cell]])-piv)+piv; T=np.array([tx,ay*H]); D=T-m; L=np.hypot(*D)
    fly,fl_,hit=[rd(f'{ROOT}assets/shot/{n}_{x}.webp') for x in('fly','flash','hit')]; b=g['b'].astype(np.float32)
    def frame(age):
        f=b.copy(); S=d['seconds']
        def burst(t):
            s=H*d['hit']*(.55+.45*(1-(1-t)**2)); return over(f,hit,T,d['spin']*t,s,s,.5,1 if t<.45 else (1-t)/.55,W,H)
        if d['beam']:
            if age<S:
                u=age/S; e=np.clip(age/.05,.35,1); f=over(f,fly,m+D*e,np.degrees(np.arctan2(D[0],-D[1])),min(L*fly.shape[1]/fly.shape[0],H*d['near']),L*e,0,1-u*u,W,H)
            t=(age-.05)/d['hitSeconds']
            if 0<=t<=1: f=burst(t)
        elif age<S:
            u=age/S; e=u*2.6/(1+1.6*u); bd=np.sin(np.pi*e)*d['arc']*H; hd=m+D*e-[0,bd]; full=H*(d['near']+(d['far']-d['near'])*e); hi=min(full,L*e+bd+H*.02)
            f=over(f,fly,hd,np.degrees(np.arctan2(D[0],-D[1])),full*fly.shape[1]/fly.shape[0]*np.sqrt(hi/full),hi,0,np.clip(u/.12,.3,1),W,H)
        elif age<S+d['hitSeconds']: f=burst((age-S)/d['hitSeconds'])
        f=f*(1-gun[...,3:]/255)+gun[...,:3]
        if age<.09:
            fw=g['fh']*d['flash']; f=over(f,fl_,m,np.degrees(np.arctan2(tx-m[0],m[1]-ty)),fw,fw*fl_.shape[0]/fl_.shape[1],.92,1-age/.09,W,H)
        f=f.clip(0,255).astype(np.uint8); c=(int(T[0]),int(T[1])); cv2.circle(f,c,20,(255,255,255),2,cv2.LINE_AA); cv2.putText(f,n.replace('_',' ').upper(),(30,60),0,1.4,(0,0,0),7,cv2.LINE_AA); cv2.putText(f,n.replace('_',' ').upper(),(30,60),0,1.4,(255,255,255),3,cv2.LINE_AA); return f
    if ff is None: ff=subprocess.Popen(['ffmpeg','-v','error','-y','-f','rawvideo','-pix_fmt','bgr24','-s',f'{W}x{H}','-r','60','-i','-','-c:v','libx264','-crf','20','-preset','fast','-pix_fmt','yuv420p','-movflags','+faststart',OUT],stdin=subprocess.PIPE)
    tot=d['seconds']+d['hitSeconds']
    for slow in (1,1,4):   # twice at game speed, then slowly
        for i in range(int((tot+.18)*60*slow)): ff.stdin.write(frame(i/60/slow).tobytes())
    rows_.append(np.hstack([cv2.resize(frame(x),(520,240),interpolation=cv2.INTER_AREA) for x in (.02,d['seconds']*.45,d['seconds']*.85,(.05 if d['beam'] else d['seconds'])+d['hitSeconds']*.35)]))
ff.stdin.close(); ff.wait()
for i in range(3): cv2.imwrite(SHEET.replace('.',f'{i}.'),np.vstack(rows_[i*6:i*6+6]))
