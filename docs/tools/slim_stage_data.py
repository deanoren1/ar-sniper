"""Makes the pre-computed stage data compress much better, with the same file format and the same result in the game.
SAM masks: only the outline matters, so values away from it become flat; values next to it stay exact.
Scene analysis: depth keeps 11 bits of precision (0.05%). Run on every new *.sam2.bin / *.bin.gz."""
import sys,glob,gzip,struct,zlib,numpy as np
def sam(p):
    d=np.frombuffer(open(p,'rb').read(),np.uint8); n=int(d[0]); m=d[1:1+n*65536].reshape(n,256,256); pos=m>128
    # the game interpolates between neighbouring cells, so only cells next to the edge matter: those stay exact
    P=np.pad(pos,((0,0),(1,1),(1,1)),mode='edge'); mx=np.zeros_like(pos); mn=np.ones_like(pos)
    for dy in range(3):
        for dx in range(3):
            w=P[:,dy:dy+256,dx:dx+256]; mx|=w; mn&=w
    o=np.where(mx!=mn,m,np.where(pos,255,0)).astype(np.uint8); r=d[:1].tobytes()+o.tobytes()
    if r!=d.tobytes(): open(p,'wb').write(r)
def ana(p):
    b=gzip.open(p).read(); h=b[:16]; _,w,hh,_=struct.unpack('>iiii',h); n=w*hh
    dep=np.frombuffer(b[16+n:],'>f4').astype(np.float32); i=dep.view(np.uint32); j=((i.astype(np.uint64)+0x800)&0xFFFFF000).astype(np.uint32)
    j=np.where(np.isfinite(dep),j,i); r=h+b[16:16+n]+j.view(np.float32).astype('>f4').tobytes()
    if r!=b: gzip.GzipFile(p,'wb',9,mtime=0).write(r)
for p in (sys.argv[1:] or glob.glob('app/src/main/assets/journey/*/*.sam2.bin')+glob.glob('app/src/main/assets/journey/*/*.bin.gz')): (sam if p.endswith('sam2.bin') else ana)(p)
