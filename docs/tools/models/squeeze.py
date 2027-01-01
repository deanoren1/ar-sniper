import numpy as np, sys, os, time, zlib, struct, glob, subprocess
from ai_edge_litert import schema_py_generated as S
import flatbuffers
from PIL import Image
def prune(src,dst,keep):
    raw=open(src,'rb').read(); m=S.ModelT.InitFromPackedBuf(raw,0); g=m.subgraphs[0]
    print('kinds',{}, 'external',sum(1 for b in m.buffers if b.offset>1),'embedded',sum(1 for b in m.buffers if b.data is not None and len(b.data)))
    for b in m.buffers:
        if b.offset and b.offset>1:
            b.data=np.frombuffer(raw,np.uint8,b.size,b.offset); b.offset=0; b.size=0
    outs=list(g.outputs); prod={int(t):k for k,o in enumerate(g.operators) for t in o.outputs}
    need=set(); st=[int(outs[i]) for i in keep]
    while st:
        t=st.pop()
        if t in prod and prod[t] not in need:
            need.add(prod[t]); st+=[int(x) for x in g.operators[prod[t]].inputs if x>=0]
    g.operators=[o for k,o in enumerate(g.operators) if k in need]
    drop=[outs[i] for i in range(len(outs)) if i not in keep]
    g.outputs=np.array([outs[i] for i in keep],np.int32)
    used=set(int(x) for o in g.operators for x in list(o.inputs)+list(o.outputs) if x>=0)|set(int(x) for x in list(g.inputs)+list(g.outputs))
    # tensors renumbered so nothing unused stays in the file
    mp={};T=[]
    for i,t in enumerate(g.tensors):
        if i in used: mp[i]=len(T);T.append(t)
    f=lambda a:np.array([mp[int(x)] if x>=0 else -1 for x in a],np.int32)
    for o in g.operators: o.inputs=f(o.inputs);o.outputs=f(o.outputs)
    g.inputs=f(g.inputs);g.outputs=f(g.outputs);g.tensors=T
    for s in (m.signatureDefs or []):
        s.outputs=[x for x in s.outputs if int(x.tensorIndex) in mp and int(x.tensorIndex) in [int(outs[i]) for i in keep]]
        for x in list(s.inputs)+list(s.outputs): x.tensorIndex=mp[int(x.tensorIndex)]
    keepb={0}|{t.buffer for t in T}|{x.buffer for x in (m.metadata or [])}|set(int(x) for x in (m.metadataBuffer if m.metadataBuffer is not None else []))
    bm={};B=[]
    for i,b in enumerate(m.buffers):
        if i in keepb: bm[i]=len(B);B.append(b)
    for t in T: t.buffer=bm[t.buffer]
    for x in (m.metadata or []): x.buffer=bm[x.buffer]
    if m.metadataBuffer is not None: m.metadataBuffer=np.array([bm[int(x)] for x in m.metadataBuffer],np.int32)
    m.buffers=B
    bl=flatbuffers.Builder(1024); bl.Finish(m.Pack(bl),file_identifier=b'TFL3'); open(dst,'wb').write(bl.Output()); print(dst,os.path.getsize(dst),'ops',len(g.operators))
BL=64
def squeeze(src,dst,bits):
    """SBP1: the file itself, with every fp16/fp32 weight as <bits>-bit numbers in blocks of 64 with one fp16 scale each"""
    raw=open(src,'rb').read(); m=S.Model.GetRootAs(raw,0); segs=[]
    base=np.frombuffer(raw,np.uint8)
    for i in range(m.SubgraphsLength()):
        g=m.Subgraphs(i)
        for k in range(g.TensorsLength()):
            t=g.Tensors(k); b=m.Buffers(t.Buffer())
            if t.Type() not in (S.TensorType.FLOAT16,S.TensorType.FLOAT32): continue
            if b.Offset()>1: off,n=b.Offset(),b.Size()
            elif b.DataLength()>0:
                n=b.DataLength(); d=b.DataAsNumpy(); off=d.__array_interface__['data'][0]-base.__array_interface__['data'][0]
            else: continue
            w=2 if t.Type()==S.TensorType.FLOAT16 else 4
            if n//w<4096: continue
            segs.append((off,n//w,w))
    segs=sorted(set(segs)); q=(1<<(bits-1))-1; out=bytearray(raw); pos=0
    co=zlib.compressobj(9); f=open(dst,'wb'); f.write(b'SBP1'+struct.pack('>qii',len(raw),len(segs),bits)); 
    def put(x): f.write(co.compress(x))
    for off,n,w in segs:
        assert off>=pos
        put(struct.pack('>qii',off-pos,n,w)); put(raw[pos:off])
        a=np.frombuffer(raw,'<f2' if w==2 else '<f4',n,off).astype(np.float32); p=np.pad(a,(0,-n%BL)).reshape(-1,BL)
        s=(np.abs(p).max(1)/q).astype('<f2'); s=np.where((s.astype(np.float32)*q<np.abs(p).max(1)*0.999),np.nextafter(s,np.float16(np.inf)),s).astype('<f2')
        sf=s.astype(np.float32)[:,None]; z=np.clip(np.rint(p/np.where(sf>0,sf,1)),-q,q).astype(np.int8)
        put(s.tobytes()); put(z.reshape(-1)[:n].tobytes())
        r=(z*sf).reshape(-1)[:n].astype('<f2' if w==2 else '<f4'); out[off:off+n*w]=r.tobytes(); pos=off+n*w
    put(struct.pack('>qii',len(raw)-pos,0,0)); put(raw[pos:]); f.write(co.flush()); f.close(); open(dst+'.tflite','wb').write(out)
    print(dst,bits,'bits',os.path.getsize(src),'->',os.path.getsize(dst),'weights',sum(x[1] for x in segs))
if __name__=='__main__':
    prune('m.tflite','p.tflite',[0,2])
    for b in (8,6,5): squeeze('p.tflite',f'tips{b}.sbp',b)
    for n in ('encoder','decoder'):
        squeeze(f'sam2_{n}.tflite',f'sam_{n}8.sbp',8); squeeze(f'sam2_{n}.tflite',f'sam_{n}6.sbp',6)
    from ai_edge_litert.interpreter import Interpreter
    def load(p): 
        i=Interpreter(model_path=p,num_threads=4); i.allocate_tensors(); return i
    def pick(i,n): return next(o['index'] for o in i.get_output_details() if int(np.prod(o['shape']))==n)
    P=sorted(glob.glob('app/src/main/assets/journey/lab/*_photo.jpg'))[::11][:12]
    def tiles():
        for p in P:
            im=Image.open(p).convert('RGB'); w,h=im.size; s=int(h*.75)
            for x,y in ((0,h-s),((w-s)//2,0)):
                a=np.asarray(im.crop((x,y,x+s,y+s)).resize((448,448),2),np.float32)/255; yield a.transpose(2,0,1)[None]
    X=list(tiles()); ref=None
    for f in ('m.tflite','p.tflite','tips8.sbp.tflite','tips6.sbp.tflite','tips5.sbp.tflite'):
        i=load(f); a=i.get_input_details()[0]['index']; R=[];t=time.time()
        for x in X:
            i.set_tensor(a,x); i.invoke(); R.append((i.get_tensor(pick(i,448*448)).reshape(-1).copy(),i.get_tensor(pick(i,150*65536)).reshape(150,-1).argmax(0)))
        dt=(time.time()-t)/len(X)
        if ref is None: ref=R
        ag=[float((r[1]==q[1]).mean()) for r,q in zip(R,ref)]; de=[float(np.median(np.abs(np.log(np.maximum(r[0],.05)/np.maximum(q[0],.05))))) for r,q in zip(R,ref)]
        print(f,'sec/tile %.2f'%dt,'same label mean %.4f min %.4f'%(np.mean(ag),min(ag)),'depth change median %.4f worst %.4f'%(np.mean(de),max(de)),flush=True); del i
    i=load('sam2_encoder.tflite'); print('sam enc in',[(d['shape'],d['dtype']) for d in i.get_input_details()],'out',[d['shape'] for d in i.get_output_details()])
    sh=i.get_input_details()[0]['shape']; ref=None
    for f in ('sam2_encoder.tflite','sam_encoder8.sbp.tflite','sam_encoder6.sbp.tflite'):
        i=load(f); R=[];t=time.time()
        for p in P[:6]:
            n=max(sh[1:]); a=np.asarray(Image.open(p).convert('RGB').resize((n,n),2),np.float32)/255; a=(a-[.485,.456,.406])/[.229,.224,.225]; a=a.astype(np.float32)
            a=(a.transpose(2,0,1) if sh[1]==3 else a)[None]; i.set_tensor(i.get_input_details()[0]['index'],a); i.invoke(); R.append([i.get_tensor(d['index']).copy() for d in i.get_output_details()])
        if ref is None: ref=R
        print(f,'sec %.2f'%((time.time()-t)/6),'rel err',[round(float(np.mean([np.linalg.norm(r[k]-q[k])/np.linalg.norm(q[k]) for r,q in zip(R,ref)])),4) for k in range(len(R[0]))],flush=True)
