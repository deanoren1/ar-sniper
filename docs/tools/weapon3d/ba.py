import numpy as np,cv2
from scipy.optimize import least_squares
from axis import MX,MY,R
from fitcam import rx,ry,rz
obs=[];cells=[]
for r in range(9):
    for c in range(21):
        im=cv2.imread(R+f'app/src/main/assets/weapon_v10/c{c:02d}_r{r}.webp',-1); b=im[...,:3].astype(int); a=im[...,3]>200
        hsv=cv2.cvtColor(im[...,:3],cv2.COLOR_BGR2HSV); cy=((hsv[...,0]>80)&(hsv[...,0]<100)&(hsv[...,1]>70)&(hsv[...,2]>150)&a).astype(np.uint8)
        def comps(m): 
            n,l,s,ce=cv2.connectedComponentsWithStats(m); return [(s[i,4],ce[i],s[i,2:4],l==i) for i in range(1,n)]
        cc=[k for k in comps(cy) if k[0]>120 and max(k[2])<2.0*min(k[2])]; lens=max(cc,key=lambda k:k[0])[1] if cc else [np.nan]*2
        wh=((b.min(2)>150)&(b.max(2)-b.min(2)<28)&a).astype(np.uint8); wh=cv2.morphologyEx(wh,cv2.MORPH_CLOSE,np.ones((7,7))); w=max(comps(wh),key=lambda k:k[0]); 
        # rear-top panel: its 4 corners from the min-area quad
        cn=max(cv2.findContours(w[3].astype(np.uint8),0,2)[0],key=cv2.contourArea); full=(w[2][1]+cv2.boundingRect(cn)[1])<515
        P=[[MX[r*21+c]*1440,MY[r*21+c]*810]]
        for q in (lens,w[1] if full and w[0]>3000 else [np.nan]*2): P.append([220+q[0]*1.25,160+q[1]*1.25])
        obs.append(P);cells.append((c,r))
obs=np.array(obs); print('seen',(~np.isnan(obs[...,0])).sum(0))
yaw0=np.radians([-50+5*c for c,r in cells]); pit0=np.radians([[-8,-5,-2,0,4,8,12,16,20][r] for c,r in cells]); n=len(cells)
def unpack(x):
    f=x[0]*1000; T=x[1:4]; tilt=x[4]; pts=np.array([[0,0,-1.],[x[5],x[6],x[7]],[x[8],x[9],x[10]]]); pts[0]=[0,x[11],-1]; d=x[12:].reshape(n,3); return f,T,tilt,pts,d
def Rot(y,p,ro): return ry(y)@rx(p)@rz(ro)
def project(x):
    f,T,tilt,pts,d=unpack(x); out=np.empty((n,3,2)); 
    for i in range(n):
        q=(pts@Rot(yaw0[i]+d[i,0],pit0[i]+d[i,1],d[i,2]).T+T)@rx(tilt).T; out[i,:,0]=720-f*q[:,0]/q[:,2]; out[i,:,1]=405+f*q[:,1]/q[:,2]
    return out
W=np.array([1,1,.6])
def res(x,sg):
    e=(project(x)-obs)*W[None,:,None]; e=np.where(np.isnan(e),0,e); e=np.arctan(e/25)*25; return np.concatenate([e.ravel(),(x[12:].reshape(n,3)/sg*3).ravel()])
if __name__=='__main__':
    from scipy.sparse import lil_matrix
    S=lil_matrix((n*6+n*3,12+n*3),dtype=int); S[:n*6,:12]=1
    for i in range(n): S[i*6:i*6+6,12+i*3:15+i*3]=1; 
    for i in range(n*3): S[n*6+i,12+i]=1
    best=None
    for f in (.9,1.4,2):
        for ti in (-.4,-.15,.1):
            x=np.r_[f,0,-.45,-1.2,ti,0,.12,-.45,0,.08,.35,0,np.zeros(n*3)]
            s=least_squares(res,x,jac_sparsity=S,args=(np.radians(np.array([1,1,.5])),),max_nfev=60); s=least_squares(res,s.x,jac_sparsity=S,args=(np.radians(np.array([6,6,4])),),max_nfev=80)
            if best is None or s.cost<best.cost: best=s; print(f,ti,s.cost)
    x=best.x; e=np.linalg.norm(project(x)-obs,axis=2); print('head',np.round(x[:12],3)); print('median px',np.nanmedian(e,0),'95%',np.nanpercentile(e,95,axis=0)); d=np.degrees(x[12:].reshape(n,3)); print('dev std',d.std(0),'max',np.abs(d).max(0)); np.save('ba.npy',x)
