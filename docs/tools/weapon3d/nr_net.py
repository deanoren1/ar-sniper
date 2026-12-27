"""nr_net.py train <feat> <painted dir> <net out> <minutes> [--hold c_r,...] [--align prevnet] | nr_net.py run <feat> <net> <out dir>"""
import torch,torch.nn as nn,torch.nn.functional as F,numpy as np,cv2,time,glob,sys,os
torch.set_num_threads(2); FR=[12.,30.,70.,150.]
def C(a,b,s=1): return nn.Sequential(nn.Conv2d(a,b,3,s,1),nn.GroupNorm(4,b),nn.SiLU())
class U(nn.Module):
    def __init__(s,i=39,w=32):
        super().__init__(); s.a=nn.Sequential(C(i,w),C(w,w)); s.b=nn.Sequential(C(w,2*w,2),C(2*w,2*w)); s.c=nn.Sequential(C(2*w,3*w,2),C(3*w,3*w)); s.d=nn.Sequential(C(3*w,4*w,2),C(4*w,4*w),C(4*w,4*w)); s.e=nn.Sequential(C(4*w,4*w,2),C(4*w,4*w))
        s.u3=C(8*w,4*w); s.u2=C(7*w,3*w); s.u1=C(5*w,2*w); s.u0=nn.Sequential(C(3*w,w),nn.Conv2d(w,4,3,1,1))
    def forward(s,x):
        up=lambda t,r:F.interpolate(t,size=r.shape[2:],mode='bilinear',align_corners=False)
        a=s.a(x);b=s.b(a);c=s.c(b);d=s.d(c);e=s.e(d); y=s.u3(torch.cat([up(e,d),d],1)); y=s.u2(torch.cat([up(y,c),c],1)); y=s.u1(torch.cat([up(y,b),b],1)); return .5+s.u0(torch.cat([up(y,a),a],1))
def load(p): z=np.load(p); return z['a'].astype(np.float32)/255,z['b'].astype(np.float32),z['m'].astype(np.float32)
def feat(a,b,m):
    pe=[f(b[...,:3]*k)*m[...,None] for k in FR for f in (np.sin,np.cos)]; return np.dstack([a,b,m]+pe).astype(np.float32)
def predict(net,p):
    with torch.no_grad(): return net(torch.from_numpy(feat(*load(p))).permute(2,0,1)[None])[0].permute(1,2,0).numpy().clip(0,1)
def painted(p): t=cv2.cvtColor(cv2.imread(p,-1),cv2.COLOR_BGRA2RGBA).astype(np.float32)/255; t[...,:3]*=t[...,3:]; return t
def align(t,y):
    """move the painting's small drawing shifts onto the network's own average drawing"""
    g=lambda v:cv2.cvtColor(np.uint8((v[...,:3]+.35*(1-v[...,3:])).clip(0,1)*255),cv2.COLOR_RGB2GRAY); d=cv2.DISOpticalFlow_create(2); d.setFinestScale(1); fl=cv2.GaussianBlur(d.calc(g(y),g(t),None),(0,0),4); n=np.linalg.norm(fl,axis=2,keepdims=True); fl*=np.minimum(1,9/np.maximum(n,1e-3))
    H,W=t.shape[:2]; X,Y=np.meshgrid(np.arange(W,dtype=np.float32),np.arange(H,dtype=np.float32)); return cv2.remap(t,X+fl[...,0],Y+fl[...,1],cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE).clip(0,1),float(np.median(n[t[...,3]>.5]))
if __name__=='__main__' and sys.argv[1]=='train':
    fd,pd,out,mins=sys.argv[2:6]; mins=float(mins); opt_=lambda k:sys.argv[sys.argv.index(k)+1] if k in sys.argv else ''; hold=opt_('--hold').split(','); prev=opt_('--align'); net=U()
    net=net.to(memory_format=torch.channels_last)
    if prev: net.load_state_dict(torch.load(prev))
    D=[]
    for p in sorted(glob.glob(pd+'/c??_r?.webp')):
        k=os.path.basename(p)[:6]
        if k in hold: continue
        t=painted(p)
        if prev: t,md=align(t,predict(net,f'{fd}/{k}.npz')); print(k,'shift %.2f'%md)
        z=np.load(f'{fd}/{k}.npz'); D.append((z['a'],z['b'],z['m'],np.uint8(t*255+.5),np.argwhere(t[::3,::3,3]>.3).astype(np.int16)*3))
    lr0=2.5e-3 if not prev else 1.5e-3; opt=torch.optim.AdamW(net.parameters(),lr0,weight_decay=1e-4); rng=np.random.default_rng(1); t0=time.time(); k=0; L=0; n=160
    while time.time()-t0<mins*60:
        X=[];T=[]
        for _ in range(6):
            a,b,m,t,pts=D[rng.integers(len(D))]; cy,cx=map(int,pts[rng.integers(len(pts))]); y0,x0=max(cy-150,0),max(cx-150,0); sl=np.s_[y0:cy+150,x0:cx+150]; a,b,m,t=a[sl].astype(np.float32)/255,b[sl].astype(np.float32),m[sl].astype(np.float32),t[sl].astype(np.float32)/255; cy-=y0; cx-=x0; A=cv2.getRotationMatrix2D((float(cx),float(cy)),rng.uniform(-5,5),rng.uniform(.93,1.12)); A[:,2]+=n/2-np.array([cx,cy])+rng.uniform(-30,30,2); w=lambda v,q:cv2.warpAffine(v,A,(n,n),flags=q,borderMode=cv2.BORDER_REPLICATE if q==9 else cv2.BORDER_CONSTANT)
            X.append(feat(np.dstack([w(a[...,:4],1),w(a[...,4:],1)]),np.dstack([w(b[...,:3],0),w(b[...,3:],0)]),w(m,0))); T.append(w(t,1))
        X=torch.from_numpy(np.stack(X)).permute(0,3,1,2).contiguous(memory_format=torch.channels_last);T=torch.from_numpy(np.stack(T)).permute(0,3,1,2).contiguous();
        with torch.autocast('cpu',torch.bfloat16): y=net(X)
        y=y.float(); gx=lambda v:v[...,1:]-v[...,:-1]; gy=lambda v:v[...,1:,:]-v[...,:-1,:]
        l=(y-T).abs().mean()+1.2*(gx(y)-gx(T)).abs().mean()+1.2*(gy(y)-gy(T)).abs().mean()
        for q in opt.param_groups: q['lr']=lr0*max(.02,.5*(1+np.cos(np.pi*min(1,(time.time()-t0)/(mins*60)))))
        opt.zero_grad(); l.backward(); nn.utils.clip_grad_norm_(net.parameters(),1.); opt.step(); k+=1; L=.98*L+.02*l.item() if k>1 else l.item()
        if k%200==0: print(k,round(time.time()-t0),'%.4f'%L,flush=True); torch.save(net.state_dict(),out)
    torch.save(net.state_dict(),out)
elif __name__=='__main__':
    fd,nt,od=sys.argv[2:5]; os.makedirs(od,exist_ok=True); net=U(); net.load_state_dict(torch.load(nt))
    for p in sorted(glob.glob(fd+'/*.npz')) if len(sys.argv)<6 else [f'{fd}/{k}.npz' for k in sys.argv[5].split(',')]:
        y=predict(net,p); al=y[...,3:]; al=np.clip((al-.03)/.94,0,1); rgb=np.where(al>.01,y[...,:3]/np.maximum(y[...,3:],.02),0).clip(0,1); o=np.uint8(np.dstack([rgb,al])*255+.5)
        c,lab,st,_=cv2.connectedComponentsWithStats((o[...,3]>30).astype(np.uint8))
        for i in range(1,c):
            if st[i,4]<400: o[lab==i]=0
        from PIL import Image; Image.fromarray(o).save(f'{od}/{os.path.basename(p)[:6]}.webp',quality=92,method=5)
