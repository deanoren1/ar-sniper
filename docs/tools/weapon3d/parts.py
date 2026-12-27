from gun import *
class M2(Mesh):
    def prism(s,poly,z0,z1,c,b=.008,o=(0,0,0),A=None):
        """convex polygon (x,y) stretched along z, with a bevel of b on both ends. flat faces"""
        p=np.array(poly,float); 
        if np.sum(p[:,0]*np.roll(p[:,1],-1)-np.roll(p[:,0],-1)*p[:,1])<0: p=p[::-1]
        A=np.eye(3) if A is None else A; ce=p.mean(0); d=p-ce; r=np.abs(d).max(0); q=ce+d*(1-b/np.maximum(r,1e-6)); n=len(p)
        rings=[(q,z0),(p,z0+b),(p,z1-b),(q,z1)]
        for (a,za),(e,ze) in zip(rings[:-1],rings[1:]):
            for i in range(n):
                j=(i+1)%n; P=np.array([[*a[i],za],[*a[j],za],[*e[j],ze],[*e[i],ze]]); N=np.cross(P[1]-P[0],P[3]-P[0]); N/=np.linalg.norm(N)+1e-12; s.add(P@A.T+np.array(o),np.tile(N@A.T,(4,1)),[(0,1,2),(0,2,3)],c)
        for a,z,nz in ((q,z0,-1.),(q,z1,1.)):
            P=np.c_[np.vstack([ce,a]),np.full(n+1,z)]; s.add(P@A.T+np.array(o),np.tile(np.array([0,0,nz])@A.T,(n+1,1)),[(0,i+1,(i+1)%n+1) for i in range(n)],c)
    def box(s,x,y,z,c,ch=0,b=.006,o=(0,0,0),A=None):
        """x=(x0,x1).. ch = chamfer of the long edges"""
        (x0,x1),(y0,y1)=x,y; pl=[(x0+ch,y0),(x1-ch,y0),(x1,y0+ch),(x1,y1-ch),(x1-ch,y1),(x0+ch,y1),(x0,y1-ch),(x0,y0+ch)] if ch else [(x0,y0),(x1,y0),(x1,y1),(x0,y1)]; s.prism(pl,z[0],z[1],c,b,o,A)
    def star(s,o,r,z0,z1,c):
        a=np.pi/2+np.arange(10)*np.pi/5; R=np.where(np.arange(10)%2==0,r,r*.5); p=np.stack([np.cos(a)*R,np.sin(a)*R],1)
        for i in range(10): j=(i+1)%10; s.prism([(0,0),p[i],p[j]],z0,z1,c,.001,o)
STEEL,DARK,LIGHT,GOLD,CYAN=(112,112,122),(58,58,66),(168,166,172),(240,180,30),(70,225,250)
def old():
    import flame; return flame.old()
