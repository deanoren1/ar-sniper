"""bigboard.py <weapon dir> <out.jpg>: all 189 views, 21 columns x 9 rows, + stray pieces check"""
import sys,cv2,numpy as np
R=[]; bad=[]
for r in range(9):
    L=[]
    for c in range(21):
        s=cv2.imread(f'{sys.argv[1]}/c{c:02d}_r{r}.webp',-1); n,l,st,_=cv2.connectedComponentsWithStats((s[...,3]>8).astype(np.uint8)); a=sorted(int(x[4]) for x in st[1:])[:-1]
        if sum(x for x in a if x>300): bad.append((c,r,sum(a)))
        s=s.astype(np.float32); k=s[...,3:]/255; L.append(cv2.resize(s[...,:3]*k+190*(1-k),(152,103),interpolation=cv2.INTER_AREA))
    R.append(np.hstack(L))
b=np.vstack(R); h=b.shape[1]//21; cv2.imwrite(sys.argv[2],np.vstack([b[:,:h*11],b[:,h*10:]]).astype(np.uint8)); print('stray pieces',bad)
