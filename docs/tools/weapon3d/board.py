import cv2,sys,numpy as np
d,o=sys.argv[1:3]
def s(c,r):
    im=cv2.imread(f'{d}/c{c:02d}_r{r}.webp',-1).astype(np.float32); a=im[...,3:]/255; v=np.uint8(im[...,:3]*a+np.array([120,150,120])*(1-a)); v=cv2.resize(v[40:],(268,168),interpolation=cv2.INTER_AREA); cv2.putText(v,f'{c},{r}',(3,14),0,.45,(255,255,255),1,cv2.LINE_AA); return v
C=[int(x) for x in sys.argv[3].split(',')]
cv2.imwrite(o,np.vstack([np.hstack([s(c,r) for c in C]) for r in range(9)]),[1,88])
