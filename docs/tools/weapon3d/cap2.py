"""cap2.py : reads every captured picture with a code strip (weapon, sheet, half) and writes <weapon>/p<k>.png; used pictures move to captures_old"""
import glob,cv2,numpy as np,shutil,os
W=['grenade_launcher','time_freezer','gravity_gun','shield_projector','drone_launcher']; P={}
for f in sorted(glob.glob('/tmp/claude-tool-results/*/*.png'),key=os.path.getmtime):
    im=cv2.imread(f)
    if im is None or im.shape[1]!=1314 or im.shape[0]<445: continue
    r=im[443:449].mean((0,2)); v=sum((r[int((b*70+30)*1.5)]>128)<<b for b in range(12))
    if not v&1: continue
    P[(v>>7,(v>>2)&31,(v>>1)&1)]=(im[:438],f)
done={}
for (w,k,i) in list(P):
    if i==0 and (w,k,1) in P:
        im=np.vstack([P[(w,k,0)][0],P[(w,k,1)][0]]); cv2.imwrite(f'{W[w]}/p{k}.png',cv2.resize(im,(1536,1024),interpolation=cv2.INTER_CUBIC)); done.setdefault(W[w],[]).append(k)
        for h in (0,1): shutil.move(P[(w,k,h)][1],'captures_old/')
for w in done: print(w,sorted(done[w]))
