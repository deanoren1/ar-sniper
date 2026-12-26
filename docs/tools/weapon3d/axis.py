import json,re,numpy as np,cv2
R='/home/claude/ar-sniper/'
src=open(R+'app/src/main/java/com/arsniper/ui/game/WeaponMatrix.kt').read()
def arr(n): return [float(v[:-1]) for v in re.search(n+r' = floatArrayOf\((.*?)\)',src).group(1).split(', ')]
MX,MY=arr('MATRIX_MUZZLE_X'),arr('MATRIX_MUZZLE_Y')
def axis(c,r):
    im=cv2.imread(R+f'app/src/main/assets/weapon_v10/c{c:02d}_r{r}.webp',-1); h,w=im.shape[:2]
    m=np.array([(MX[r*21+c]-.15278)/.66389*w,(MY[r*21+c]-.19753)/.80247*h])
    b=im[...,:3].astype(int); wh=((b.min(2)>150)&(b.max(2)-b.min(2)<28)&(im[...,3]>200)).astype(np.uint8); wh=cv2.morphologyEx(wh,cv2.MORPH_CLOSE,np.ones((9,9)))
    n,lab,st,ce=cv2.connectedComponentsWithStats(wh); best=None
    for i in range(1,n):
        if st[i,4]>900 and (best is None or ce[i][1]+st[i,4]/200>ce[best][1]+st[best,4]/200): best=i
    p=ce[best]; ys,xs=np.where(lab==best); u=(m-p)/np.hypot(*(m-p)); nn=np.array([-u[1],u[0]]); q=np.stack([xs,ys],1)-p
    a=q@u; o=q@nn; return m,p,u,nn,np.percentile(a,3),np.percentile(np.abs(o),92),im
