"""finds the size and place of drifted paintings by search (size, turn, shift) against the common shape. fitall.py <feat> <net> <painted> <out> <fin>"""
import sys,glob,os; from nr_net import *; from PIL import Image; from scipy.optimize import minimize
fd,nt,pd,od=sys.argv[1:5]; net=U(); net.load_state_dict(torch.load(nt)); C_=np.array([382,330.]); n=0; os.makedirs(od,exist_ok=True)
def mat(v): s,a,x,y=v; R=s*np.array([[np.cos(a),-np.sin(a)],[np.sin(a),np.cos(a)]]); return np.c_[R,C_-R@C_+[x,y]]
for p in sorted(glob.glob(pd+'/*.webp')):
    k=os.path.basename(p)[:6]; t=painted(p); y=predict(net,f'{fd}/{k}.npz'); gm=np.load(f'{fd}/{k}.npz')['m']
    sm=lambda v,q:cv2.resize(cv2.GaussianBlur(v,(0,0),q),None,fx=.25,fy=.25,interpolation=cv2.INTER_AREA); D=np.diag([.25,.25,1]); w0=sm(cv2.dilate(gm.astype(np.float32),np.ones((25,25))),2)[...,None]+.15; w0[-4:]=0
    def cost(v,a,b): M=(D@np.vstack([mat(v),[0,0,1]])@np.linalg.inv(D))[:2]; q=cv2.warpAffine(a,M,(b.shape[1],b.shape[0]),flags=cv2.INTER_LINEAR|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE); return float((np.abs(q-b)*w0).mean())+.0004*abs(np.log(v[0]))
    a1,b1=sm(t,5),sm(y,5); a2,b2=sm(t,1.5),sm(y,1.5); best=None
    for s in (.92,1,1.08,1.18):
        r=minimize(cost,[s,0,0,0],args=(a1,b1),method='Nelder-Mead',options=dict(initial_simplex=[[s,0,0,0],[s+.06,0,0,0],[s,.05,0,0],[s,0,14,0],[s,0,0,14]],maxiter=140,xatol=.002,fatol=1e-6))
        if best is None or r.fun<best.fun: best=r
    v=best.x; r=minimize(cost,v,args=(a2,b2),method='Nelder-Mead',options=dict(initial_simplex=[v,v+[.02,0,0,0],v+[0,.015,0,0],v+[0,0,4,0],v+[0,0,0,4]],maxiter=160,xatol=.001,fatol=1e-7)); v=r.x
    c0,c1=cost([1,0,0,0],a2,b2),r.fun
    if abs(v[0]-1)>.05 or np.hypot(v[2],v[3])>12: print(k,np.round(v,3),'%.4f -> %.4f'%(c0,c1),flush=True)
    t=cv2.warpAffine(t,mat(v),(765,520),flags=cv2.INTER_CUBIC|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE).clip(0,1); a=t[...,3:]; Image.fromarray(np.uint8(np.dstack([np.where(a>.01,t[...,:3]/np.maximum(a,.02),0).clip(0,1),a])*255+.5)).save(f'{od}/{k}.webp',quality=94,method=4)
