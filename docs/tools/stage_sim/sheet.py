import re,sys,cv2,numpy as np
R=[dict(re.findall(r'(\w+)=(\S+)',l),st=l.split()[2],n=l.split()[0],i=int(l.split()[1])) for l in open('/home/claude/work/h/learn/cal.txt')]
kind,thr,floor,out=sys.argv[1],float(sys.argv[2]),sys.argv[3],sys.argv[4]
S=[r for r in R if r['st']==kind and float(r['sides'])>=thr and (floor=='any' or r['floor']==floor) and float(r['area'])>=.25 and float(r['area'])<25]
print(len(S),'stages',len({r['n'] for r in S})); rng=np.random.default_rng(1); pick=[S[i] for i in rng.permutation(len(S))[:40]]; T=[]
for r in pick:
    w,s=r['n'].split(':'); P=f'app/src/main/assets/journey/{w}/s{s}'; im=cv2.imread(P+'_photo.jpg'); im=cv2.resize(im,(960,540)); b=np.fromfile(P+'_photo.sam2.bin',np.uint8)[1:].reshape(-1,256,256)[r['i']]; m=cv2.resize(b,(960,540))>128
    im[m]=(im[m]*.5+np.array([0,140,255])*.5).astype(np.uint8); x0,y0,x1,y1=map(float,r['box'].split(',')); cx,cy=(x0+x1)/2*960,(y0+y1)/2*540; hw=max((x1-x0)*960*.9,(y1-y0)*540*.9*16/9,130)
    a,c,bb,d=[int(v) for v in (max(0,cx-hw),max(0,cy-hw*9/16),min(960,cx+hw),min(540,cy+hw*9/16))]; t=cv2.resize(im[c:d,a:bb],(256,170)); cv2.putText(t,f"{r['n']} {r['lab'][:9]} {r['sides']}",(3,12),0,.42,(0,255,255),1); T.append(t)
while len(T)%8: T.append(np.zeros_like(T[0]))
cv2.imwrite(out,np.vstack([np.hstack(T[i:i+8]) for i in range(0,len(T),8)]),[1,85])
