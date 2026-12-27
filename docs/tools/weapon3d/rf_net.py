import torch,torch.nn as nn,torch.nn.functional as F,numpy as np,cv2,time,glob,sys
torch.set_num_threads(2)
def C(a,b,s=1): return nn.Sequential(nn.Conv2d(a,b,3,s,1,padding_mode='reflect' if s==1 else 'zeros'),nn.GroupNorm(4,b),nn.SiLU())
class U(nn.Module):
    def __init__(s,w=24):
        super().__init__(); s.a=nn.Sequential(C(4,w),C(w,w)); s.b=nn.Sequential(C(w,2*w,2),C(2*w,2*w)); s.c=nn.Sequential(C(2*w,3*w,2),C(3*w,3*w)); s.d=nn.Sequential(C(3*w,4*w,2),C(4*w,4*w),C(4*w,4*w))
        s.u2=C(7*w,3*w); s.u1=C(5*w,2*w); s.u0=nn.Sequential(C(3*w,w),nn.Conv2d(w,3,3,1,1))
    def forward(s,x):
        up=lambda t,r:F.interpolate(t,size=r.shape[2:],mode='bilinear',align_corners=False)
        a=s.a(x);b=s.b(a);c=s.c(b);d=s.d(c); y=s.u2(torch.cat([up(d,c),c],1)); y=s.u1(torch.cat([up(y,b),b],1)); return x[:,:3]+s.u0(torch.cat([up(y,a),a],1))
def prep(s):
    a=s[...,3:].astype(np.float32)/255; return np.concatenate([s[...,:3].astype(np.float32)/255*a+.35*(1-a),a],2)
if __name__=='__main__':
    hold=int(sys.argv[1]); mins=float(sys.argv[2]); P=[]
    for i in range(13):
        if i==hold: continue
        z=np.load(f'rf/pair{i}.npz'); s=prep(z['s']); t=z['t'].astype(np.float32)/255
        g=1-np.clip((t[...,1]-np.maximum(t[...,0],t[...,2]))/.25,0,1); cy=(t[...,0]>.5)&(t[...,2]<t[...,0]); g[cy]=1   # cyan stays
        m=cv2.erode(np.float32((s[...,3]>.98)&(g>.97)),np.ones((3,3))); P.append((s,t,m))
    net=U(); net.u0[1].weight.data*=.1; opt=torch.optim.AdamW(net.parameters(),2e-3,weight_decay=1e-4); rng=np.random.default_rng(0); t0=time.time(); k=0; ema=None; L=0
    while time.time()-t0<mins*60:
        X=[];T=[];M=[]
        for _ in range(6):
            s,t,m=P[rng.integers(len(P))]; n=144; z=rng.uniform(.85,1.2); ang=rng.uniform(-12,12); h,w=m.shape; ys,xs=np.nonzero(m); j=rng.integers(len(ys)); A=cv2.getRotationMatrix2D((float(xs[j]),float(ys[j])),ang,z); A[:,2]+=n/2-np.array([xs[j],ys[j]])
            f=lambda v,b:cv2.warpAffine(v,A,(n,n),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT,borderValue=b)
            X.append(f(s,(.35,.35,.35,0)));T.append(f(t,0));M.append(np.float32(f(m,0)>.99))
        X=torch.from_numpy(np.stack(X)).permute(0,3,1,2);T=torch.from_numpy(np.stack(T)).permute(0,3,1,2);M=torch.from_numpy(np.stack(M))[:,None]
        y=net(X); gx=lambda v:v[...,1:]-v[...,:-1]; gy=lambda v:v[...,1:,:]-v[...,:-1,:]
        l=((y-T).abs()*M).sum()/M.sum()/3+1.0*((gx(y)-gx(T)).abs()*M[...,1:]*M[...,:-1]).sum()/M.sum()/3+1.0*((gy(y)-gy(T)).abs()*M[...,1:,:]*M[...,:-1,:]).sum()/M.sum()/3
        for q in opt.param_groups: q['lr']=2e-3*max(.02,.5*(1+np.cos(np.pi*min(1,(time.time()-t0)/(mins*60)))))
        opt.zero_grad(); l.backward(); nn.utils.clip_grad_norm_(net.parameters(),1.); opt.step(); k+=1; L=.98*L+.02*float(l) if k>1 else float(l)
        if k%200==0: print(k,round(time.time()-t0),'%.4f'%L,flush=True)
    torch.save(net.state_dict(),f'rf/net{hold}.pt')
    if hold>=0:
        z=np.load(f'rf/pair{hold}.npz'); s=prep(z['s'])
        with torch.no_grad(): y=net(torch.from_numpy(s).permute(2,0,1)[None])[0].permute(1,2,0).numpy()
        a=s[...,3:]; f=lambda v:np.uint8(np.clip(v*a+.35*(1-a),0,1)*255); cv2.imwrite('rf/hold.png',cv2.resize(np.hstack([f(s[...,:3]),f(y),f(z['t']/255.)]),None,fx=1.4,fy=1.4,interpolation=3))
