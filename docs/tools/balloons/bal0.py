import sys,numpy as np,cv2,maxflow
from PIL import Image
from scipy import ndimage as ndi
D='/home/claude/rel/app/src/main/res/drawable-nodpi/'
DEATH={(5,c) for c in range(6)}|{(6,3),(6,4),(6,5)}
def cut(full,old):
    ch,cw=full.shape[:2]; a=full[...,3]>24; o=old[...,3]>24
    lab,n=ndi.label(ndi.binary_opening(o,iterations=3))
    if n==0: return None
    s=ndi.sum(o,lab,range(1,n+1)); b=lab==1+int(np.argmax(s)); ys,xs=np.nonzero(b); t,bt=ys.min(),ys.max()
    fy=np.nonzero(a.sum(1)>4)[0].min()
    if t-fy<ch*.12: return None
    yy=np.arange(ch)[:,None]
    sink=ndi.binary_erosion(b,iterations=2)&(yy>t+(bt-t)*.38)
    src=ndi.binary_erosion(a,iterations=2)&(yy<fy+(t-fy)*.62)
    if sink.sum()<50 or src.sum()<50: return None
    lab3=cv2.cvtColor(full[...,:3][...,::-1].copy(),cv2.COLOR_BGR2LAB).astype(float); lab3=cv2.GaussianBlur(lab3,(0,0),.8)
    dark=np.clip((70-lab3[...,0])/70,0,1)
    g=maxflow.Graph[float](); N=g.add_grid_nodes((ch,cw)); al=full[...,3]/255.
    for dy,dx,w in((0,1,1),(1,0,1),(1,1,.7),(1,-1,.7)):
        q=np.roll(np.roll(lab3,-dy,0),-dx,1); d=np.sqrt(((lab3-q)**2).sum(-1))
        cap=w*(.12+np.exp(-(d/14)**2))*np.minimum(al,np.roll(np.roll(al,-dy,0),-dx,1))*(1-.55*dark)+1e-4
        st=np.zeros((3,3)); st[1+dy,1+dx]=1
        if dx==-1: cap[:,0]=0
        if dx==1: cap[:,-1]=0
        if dy: cap[-1]=0
        g.add_grid_edges(N,weights=cap,structure=st,symmetric=True)
    g.add_grid_tedges(N,src*1e6,sink*1e6); g.maxflow()
    return g.get_grid_segments(N)   # True = sink side = body
def cells(w):
    F=np.array(Image.open(D+f'rig2_{w}_3_0.webp').convert('RGBA'));O=np.array(Image.open(D+f'rig2_{w}_3_0_b0.webp').convert('RGBA'))
    cw,ch=F.shape[1]//6,F.shape[0]//9; out=F.copy(); bal=np.zeros_like(F); fail=[]
    for r in range(9):
        for c in range(6):
            if (r,c) in DEATH: continue
            sl=np.s_[r*ch:r*ch+ch,c*cw:c*cw+cw]; f=F[sl]
            m=cut(f,O[sl])
            if m is None: fail.append((r,c)); continue
            m=m.astype(bool); body=f.copy(); body[...,3]=np.where(m,f[...,3],0)
            # drop detached crumbs above the body (rope ends, drips of balloon)
            l,n=ndi.label(body[...,3]>24,np.ones((3,3)))
            if n>1:
                sz=ndi.sum(np.ones_like(l),l,range(1,n+1)); big=1+int(np.argmax(sz)); top=np.nonzero(l==big)[0].min()
                for k in range(1,n+1):
                    if k!=big and sz[k-1]<400 and np.nonzero(l==k)[0].max()<top+6: body[...,3][l==k]=0
            out[sl]=body; b=f.copy(); b[...,3]=np.where(m,0,f[...,3]); bal[sl]=b
    return F,out,bal,fail,cw,ch
if __name__=='__main__':
    for w in sys.argv[1:]:
        F,o,b,fail,cw,ch=cells(w); Image.fromarray(o).save(f'bal/{w}_b0.png'); Image.fromarray(b).save(f'bal/{w}_bal.png'); print(w,fail,flush=True)
