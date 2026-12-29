"""cap.py id=weapon:k (or top+bottom=weapon:k for a sheet captured in two halves) ... : captured picture -> weapon/pk.png"""
import sys,glob,cv2,numpy as np
for a in sys.argv[1:]:
    i,t=a.split('='); w,k=t.split(':'); im=np.vstack([cv2.imread(glob.glob(f'/tmp/claude-tool-results/*/*{x}.png')[0])[:,:,:3] for x in i.split('+')]); h=round(im.shape[1]*2/3); im=im[:min(h,im.shape[0]-1)]; im=cv2.copyMakeBorder(im,0,h-im.shape[0],0,0,cv2.BORDER_REPLICATE); cv2.imwrite(f'{w}/p{k}.png',cv2.resize(im,(1536,1024),interpolation=cv2.INTER_CUBIC))
