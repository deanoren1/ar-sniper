import numpy as np,glob,sys
from PIL import Image
from scipy.ndimage import label,zoom
from ai_edge_litert.interpreter import Interpreter
B='app/src/main/assets/'
it=Interpreter(model_path=B+'deeplab_v3.tflite',num_threads=4);it.allocate_tensors();I=it.get_input_details()[0];O=it.get_output_details()
if len(sys.argv)<2: print(I['shape'],I['dtype'],[(o['shape'],o['name']) for o in O])
def prob(im):
    a=np.asarray(im.resize((257,257),2),np.float32)/127.5-1; it.set_tensor(I['index'],a[None].astype(I['dtype'])); it.invoke(); y=it.get_tensor(O[0]['index'])[0]; e=np.exp(y-y.max(-1,keepdims=True)); return (e/e.sum(-1,keepdims=True))[...,15]
def detect(im):
    w,h=im.size;k=max(1,(max(w,h)+1023)//1024);W,H=(w+k-1)//k,(h+k-1)//k;P=np.zeros((H,W),np.float32)
    def tile(x,y,sw,sh):
        p=prob(im.crop((x,y,x+sw,y+sh))); a,b=(sw+k-1)//k,(sh+k-1)//k; q=np.asarray(Image.fromarray(p).resize((a,b),2)); Y,X=y//k,x//k; s=P[Y:Y+b,X:X+a]; np.maximum(s,q[:s.shape[0],:s.shape[1]],out=s)
    tile(0,0,w,h)
    for f in (.6,.3):
        s=int(min(w,h)*f);st=int(s*.7); ys=list(range(0,h-s,st))+[h-s]; xs=list(range(0,w-s,st))+[w-s]
        for y in ys:
            for x in xs: tile(x,y,s,s)
    return P
def clear(P):
    L,n=label(P>=.5); R=[]
    for i in range(1,n+1):
        m=L==i;c=m.sum()
        if c>=P.size*.0006: R.append((round(c/P.size,4),round(float((P[m]>=.9).mean()),2),'KEEP' if c>=P.size*.0025 and (P[m]>=.9).mean()>=.35 else '-'))
    return R
F=sys.argv[1:] or sorted(glob.glob(B+'journey/lab/*_photo.jpg'))[::3]+sorted(glob.glob(B+'journey/[!l]*/*_photo.jpg'))[::4]
n=0
for f in F:
    R=clear(detect(Image.open(f).convert('RGB')))
    if R: print(f.split('journey/')[-1],sorted(R)[::-1][:5])
    n+=1
print(n,'photos')
