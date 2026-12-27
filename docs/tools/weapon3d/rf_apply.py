import glob,os,torch,sys; from rf_net import *; from PIL import Image
A='/home/claude/ar-sniper/app/src/main/assets/weapon_v10/'; O='/home/claude/rel/app/src/main/assets/weapon_v10/'; net=U(); net.load_state_dict(torch.load('rf/net-1.pt')); n=0
for p in sorted(glob.glob(A+'*.webp')):
    s=cv2.imread(p,-1); a=s[...,3]
    # colours under half transparent edges: take them from the nearest solid pixel, so the edge has no grey line
    with torch.no_grad(): y=net(torch.from_numpy(prep(s)).permute(2,0,1)[None])[0].permute(1,2,0).numpy()
    ed=(a>0)&(a<250); solid=(a>=250).astype(np.float32); k=np.ones((5,5),np.float32); w=cv2.filter2D(solid,-1,k); m=cv2.filter2D(y*solid[...,None],-1,k)/np.maximum(w,1)[...,None]; y=np.where((ed&(w>0))[...,None],m,y)
    y[a==0]=0; o=np.dstack([np.uint8(y.clip(0,1)[...,::-1]*255+.5),a]); Image.fromarray(o).save(O+os.path.basename(p),quality=92,method=5); n+=1
print(n)
def sh(f,n):
    im=cv2.imread(f+n,-1).astype(np.float32); al=im[...,3:]/255; return np.uint8(im[...,:3]*al+np.array([110,70,60])*(1-al))
r=[np.hstack([cv2.resize(sh(f,n)[:445 if 'rel' in n else 520],(480,330)) for n in ns]) for ns in (['c00_r4.webp','c06_r2.webp','c10_r3.webp','c15_r6.webp'],['c19_r1.webp','reload_00.webp','reload_06.webp','reload_10.webp']) for f in (A,O)]
cv2.imwrite('rf/final.png',np.vstack(r))
