import ctypes,numpy as np
L=ctypes.CDLL('/home/claude/work/ras.so'); fp=ctypes.POINTER(ctypes.c_float)
def render(P,Nr,F,A,f,cx,cy,W,H,tex=None):
    """P,Nr in camera space (camera looks to -z), A per-vertex colour (0..255) or uv"""
    iz=1/np.maximum(-P[:,2],1e-3); iz=np.where(-P[:,2]>.02,iz,-1); v=np.concatenate([np.stack([cx+f*P[:,0]*iz,cy-f*P[:,1]*iz,iz],1),A if A.shape[1]==3 else np.c_[A,np.zeros(len(A))],Nr],1).astype(np.float32)
    T=v[F].reshape(-1); zb=np.zeros(W*H,np.float32); col=np.zeros(W*H*3,np.float32); nor=np.zeros(W*H*3,np.float32); t=None if tex is None else np.ascontiguousarray(tex)
    L.ras(len(F),T.ctypes.data_as(fp),W,H,zb.ctypes.data_as(fp),col.ctypes.data_as(fp),nor.ctypes.data_as(fp),None if t is None else t.ctypes.data_as(ctypes.c_void_p),0 if t is None else t.shape[1],0 if t is None else t.shape[0])
    return col.reshape(H,W,3),nor.reshape(H,W,3),zb.reshape(H,W)
def shade(col,nor,light=(-.35,.75,.55)):
    n=nor/np.maximum(np.linalg.norm(nor,axis=2,keepdims=True),1e-6); l=np.array(light)/np.linalg.norm(light); return np.clip(col*(.55+.5*np.maximum(n@l,0)+.12*np.maximum(n@np.array([.8,.1,.5]),0))[...,None],0,255)
