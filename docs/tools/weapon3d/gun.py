import cv2; from ba import *; from r3d import *
X=np.load('ba.npy'); f,T,tilt,pts,dev=unpack(X); AXY=pts[0][1]
def camof(c,r): i=r*21+c; return rx(tilt)@Rot(yaw0[i]+dev[i,0],pit0[i]+dev[i,1],dev[i,2]), rx(tilt)@T
class Mesh:
    def __init__(s): s.P=[];s.N=[];s.F=[];s.C=[];s.k=0
    def add(s,P,N,F,c): s.P.append(P);s.N.append(N);s.F.append(np.array(F)+s.k);s.C.append(np.tile(np.array(c,float),(len(P),1)));s.k+=len(P)
    def lathe(s,prof,c,o=(0,0,0),n=40,ax=None):
        """prof: [(z,radius)...] around the axis (default z) through o"""
        A=np.eye(3) if ax is None else ax; th=np.linspace(0,2*np.pi,n+1); 
        for (z0,r0),(z1,r1) in zip(prof[:-1],prof[1:]):
            L=np.hypot(z1-z0,r1-r0)+1e-9; nz=-(r1-r0)/L; nr=(z1-z0)/L; ring=lambda z,r:np.stack([r*np.cos(th),r*np.sin(th),np.full(n+1,z)],1)
            P=np.r_[ring(z0,r0),ring(z1,r1)]; N=np.stack([nr*np.cos(th),nr*np.sin(th),np.full(n+1,nz)],1); N=np.r_[N,N]
            F=[t for i in range(n) for t in ((i,i+1,i+n+1),(i+1,i+n+2,i+n+1))]; s.add(P@A.T+np.array(o),N@A.T,F,c)
    def tube(s,path,r,c,n=14):
        path=np.array(path,float)
        for a,b in zip(path[:-1],path[1:]):
            w=b-a; L=np.linalg.norm(w); w/=L; u=np.cross(w,[0,1,.3]); u/=np.linalg.norm(u); v=np.cross(w,u); s.lathe([(0,r),(L,r)],c,a,n,np.stack([u,v,w],1)); s.lathe([(L-r*.9,r*.1),(L,r),(L+r*.9,r*.1)],c,a,n,np.stack([u,v,w],1))
    def get(s): return np.concatenate(s.P),np.concatenate(s.N),np.concatenate(s.F),np.concatenate(s.C)
def rot_xy(a): return np.array([[np.cos(a),-np.sin(a),0],[np.sin(a),np.cos(a),0],[0,0,1]])
def draw(mesh,c,r,ss=2):
    """rgba in the 765x520 sprite frame"""
    P,N,F,C=mesh; Rt,t=camof(c,r); k=ss*.8; W,H=765*ss,520*ss; col,nor,z=render(P@Rt.T+t,N@Rt.T,F,C,f*k,720*k-.15278*1152*ss,405*k-.19753*648*ss,W,H); s=shade(col,nor); a=(z>0)*255.
    im=np.dstack([s,a]).astype(np.uint8); pm=im.astype(np.float32); pm[...,:3]*=pm[...,3:]/255; pm=cv2.resize(pm,(765,520),interpolation=cv2.INTER_AREA); al=np.maximum(pm[...,3:]/255,1e-3); pm[...,:3]/=al; return np.clip(pm,0,255).astype(np.uint8)
