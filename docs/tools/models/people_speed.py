import time,glob,numpy as np,mediapipe as mp
from mediapipe.tasks import python as P
from mediapipe.tasks.python import vision as V
from PIL import Image
from ai_edge_litert.interpreter import Interpreter
M='app/src/main/assets/deeplab_v3.tflite'
s=V.ImageSegmenter.create_from_options(V.ImageSegmenterOptions(base_options=P.BaseOptions(model_asset_path=M),output_category_mask=True,output_confidence_masks=True))
im=Image.open('app/src/main/assets/journey/candy/s1_photo.jpg').convert('RGB'); print(im.size)
S=min(im.size); c=im.crop((0,0,S,S))
res={}
for side in (513,257):
    a=np.asarray(c.resize((side,side),2)).copy()
    for n in range(8):
        if n==2: t=time.time()
        r=s.segment(mp.Image(image_format=mp.ImageFormat.SRGB,data=a)); p=r.confidence_masks[15].numpy_view().copy()
    print('mediapipe',side,'%.3f s per tile'%((time.time()-t)/6),p.shape); res[side]=p.squeeze()
it=Interpreter(M,num_threads=2);it.allocate_tensors();I=it.get_input_details()[0];O=it.get_output_details()[0]
for n in range(8):
    if n==2: t=time.time()
    a=np.asarray(c.resize((257,257),2),np.float32)/127.5-1; it.set_tensor(I['index'],a[None]); it.invoke(); y=it.get_tensor(O['index'])[0]; e=np.exp(y-y.max(-1,keepdims=True)); q=e[...,15]/e.sum(-1)
print('direct %.3f s per tile'%((time.time()-t)/6),O['shape'])
b=np.asarray(Image.fromarray(res[513].astype(np.float32)).resize((257,257),2)); print('max diff direct/513',abs(q-b).max(),'mean',abs(q-b).mean())
