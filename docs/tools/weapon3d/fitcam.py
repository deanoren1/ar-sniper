import numpy as np,struct,cv2,json
from scipy.optimize import least_squares
from axis import MX,MY,R
b=open(R+'app/src/main/res/raw/gun3d.bin','rb').read(); nV,nI=struct.unpack('<ii',b[4:12]); h=struct.unpack('<10f',b[12:52]); o=52
V=np.frombuffer(b,np.uint16,nV*3,o).reshape(-1,3)/65535*np.array(h[3:6])+np.array(h[:3]); o+=nV*6; N=np.frombuffer(b,np.int8,nV*4,o).reshape(-1,4)[:,:3]/127; o+=nV*4; UV=np.frombuffer(b,np.uint16,nV*2,o).reshape(-1,2)/65535*np.array(h[8:10])+np.array(h[6:8]); o+=nV*4; F=np.frombuffer(b,np.uint32,nI,o).reshape(-1,3)
def rx(a): c,s=np.cos(a),np.sin(a); return np.array([[1,0,0],[0,c,-s],[0,s,c]])
def ry(a): c,s=np.cos(a),np.sin(a); return np.array([[c,0,s],[0,1,0],[-s,0,c]])
def rz(a): c,s=np.cos(a),np.sin(a); return np.array([[c,-s,0],[s,c,0],[0,0,1]])
PIT=[None,None,None,0,4,8,12,16,20]
M0=np.array([h[0],.22,0.])  # muzzle, mesh -x
B=ry(-np.pi/2)               # mesh -x -> camera forward (-z), y up
def pose(x,yaw,pit):
    f,tx,ty,tz,px,py,pz,tilt=x
    Rt=rx(tilt)@ry(yaw)@rx(pit)@B
    return Rt, rx(tilt)@np.array([tx,ty,tz])-Rt@np.array([px,py,pz])
def proj(x,Rt,t,P):
    q=P@Rt.T+t; return np.stack([720+x[0]*q[:,0]/-q[:,2],405-x[0]*q[:,1]/-q[:,2]],1)
if __name__=='__main__':
    print('verts',nV,'tris',len(F),'bbox',V.min(0),V.max(0))
    cells=[(c,r) for r in range(3,9) for c in range(21)]; T=np.array([[MX[r*21+c]*1440,MY[r*21+c]*810] for c,r in cells])
    def res(x): return np.concatenate([(proj(x,*pose(x,np.radians(-50+5*c),np.radians(PIT[r])),M0[None])[0]-t) for (c,r),t in zip(cells,T)])
    best=None
    for f in (900,1300,1800):
        for z in (-2,-4):
            for tilt in (-.5,0,.3):
                s=least_squares(res,[f,0,-.5,z,.5,0,0,tilt],x_scale=[1000,1,1,1,1,1,1,1]); 
                if best is None or s.cost<best.cost: best=s
    print(np.round(best.x,4),'rms',np.sqrt(np.mean(best.fun**2)),'max',np.abs(best.fun).max()); np.save('cam.npy',best.x)
