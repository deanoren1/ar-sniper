
import numpy as np,glob
from PIL import Image
from ai_edge_litert.interpreter import Interpreter
import urllib.request
pr=np.frombuffer(urllib.request.urlopen("https://huggingface.co/mlboydaisuke/SAM2-hiera-tiny-LiteRT/resolve/main/sam2_prompt.bin").read(),np.float32); g,pe,na=pr[:256],pr[256:512],pr[512:768]
IE=256*64*64;F0=32*256*256;F1=64*128*128
def load(p): i=Interpreter(model_path=p,num_threads=4); i.allocate_tensors(); return i
def run(i,x): i.set_tensor(i.get_input_details()[0]["index"],x.reshape(i.get_input_details()[0]["shape"])); i.invoke(); return i.get_tensor(i.get_output_details()[0]["index"]).reshape(-1).copy()
M={"a":(load("sam2_encoder.tflite"),load("sam2_decoder.tflite")),"b":(load("sam_encoder8.sbp.tflite"),load("sam_decoder8.sbp.tflite"))}
I=[]
for p in sorted(glob.glob("app/src/main/assets/journey/lab/*_photo.jpg"))[::16][:8]:
    a=(np.asarray(Image.open(p).convert("RGB").resize((1024,1024),2),np.float32)/255-np.array([.485,.456,.406],np.float32))/np.array([.229,.224,.225],np.float32); x=a.transpose(2,0,1).astype(np.float32)
    F={k:run(M[k][0],x) for k in M}
    for r in (.45,.6,.75):
        for c in range(1,10,2):
            cx=2*((c/10*1024+.5)/1024)-1; cy=2*((r*1024+.5)/1024)-1; pj=2*np.pi*(cx*g[:128]+cy*g[128:]); sp=np.concatenate([np.sin(pj)+pe[:128],np.cos(pj)+pe[128:],na]).astype(np.float32)
            o={k:run(M[k][1],np.concatenate([F[k][:IE],sp,F[k][IE:IE+F0+F1]])).reshape(-1,65536)[:3]>0 for k in M}
            for m in range(3):
                u=(o["a"][m]|o["b"][m]).sum()
                if u>40: I.append((o["a"][m]&o["b"][m]).sum()/u)
I=np.array(I); print("RES masks",len(I),"IoU mean %.3f median %.3f, above 0.9: %.2f, above 0.6: %.2f"%(I.mean(),np.median(I),(I>.9).mean(),(I>.6).mean()))
