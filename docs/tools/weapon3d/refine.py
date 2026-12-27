"""moves every painted view as a whole (affine only, the drawing is never bent) onto the common shape learned from all 189"""
import sys,os,glob; from nr_net import *; from PIL import Image
fd,nt,pd,od=sys.argv[1:5]; os.makedirs(od,exist_ok=True); net=U(); net.load_state_dict(torch.load(nt)); S=[]
g=lambda v:cv2.cvtColor(np.uint8((v[...,:3]+.35*(1-v[...,3:])).clip(0,1)*255),cv2.COLOR_RGB2GRAY)
for p in [f'{pd}/{q}.webp' for q in sys.argv[5].split(',')] if len(sys.argv)>5 else sorted(glob.glob(pd+'/c??_r?.webp')):
    k=os.path.basename(p)[:6]; t=painted(p); y=predict(net,f'{fd}/{k}.npz'); z=np.load(f'{fd}/{k}.npz')['m']
    M=np.eye(2,3)
    for it in range(2):
        q=cv2.warpAffine(t,M,(765,520),flags=cv2.INTER_LINEAR|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE)
        d=cv2.DISOpticalFlow_create(2); d.setFinestScale(1); fl=d.calc(g(y),g(q),None); w=cv2.Laplacian(cv2.GaussianBlur(g(y),(0,0),1.5),cv2.CV_32F); w=np.abs(w)*(y[...,3]>.8)*np.where(z,1,.0); ys,xs=np.where(w>np.percentile(w[w>0],70)); 
        a=np.stack([xs,ys],1).astype(np.float32); b=a+fl[ys,xs]; A,inl=cv2.estimateAffine2D(a,b,ransacReprojThreshold=2.5,maxIters=3000)
        M=(np.vstack([M,[0,0,1]])@np.vstack([A,[0,0,1]]))[:2]
    s=np.sqrt(abs(np.linalg.det(M[:,:2]))); c=M@np.array([382,300,1])-[382,300]
    al=lambda m_:cv2.warpAffine(t,m_,(765,520),flags=cv2.INTER_LINEAR|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE); iou=lambda v:np.minimum(v[...,3],y[...,3]).sum()/np.maximum(v[...,3],y[...,3]).sum(); er=lambda v:np.abs(v-y)[y[...,3]>.8].mean()
    if not(.93<s<1.07) or np.abs(c).max()>22:
        T_=np.float64([[1,0,np.clip(c[0],-10,10)],[0,1,np.clip(c[1],-10,10)]]); e=[er(al(M)),er(al(T_)),er(al(np.eye(2,3)))]; print('try',k,round(s,3),np.round(e,4)); wide=.8<s<1.25 and e[0]<min(e[1:])
    else: wide=True
    if not wide: print('CHECK',k,round(s,3),np.round(c,1)); M=np.float64([[1,0,np.clip(c[0],-10,10)],[0,1,np.clip(c[1],-10,10)]])
    t=cv2.warpAffine(t,M,(765,520),flags=cv2.INTER_CUBIC|cv2.WARP_INVERSE_MAP,borderMode=cv2.BORDER_REPLICATE).clip(0,1)
    a=t[...,3:]; o=np.dstack([np.where(a>.01,t[...,:3]/np.maximum(a,.02),0).clip(0,1),a]); Image.fromarray(np.uint8(o*255+.5)).save(f'{od}/{k}.webp',quality=92,method=5); S.append((float(np.hypot(*c)),k))
S.sort(); print(len(S),'median shift %.2f'%S[len(S)//2][0],'largest',S[-3:])
