import sys,numpy as np,cv2,maxflow
from PIL import Image,ImageDraw
from scipy import ndimage as ndi
W="candy cloud cyber desert forest haunted industrial jungle market military pirate ruins space tundra volcano".split()
def split(b):
    """front view cluster -> mask of the whole middle balloon with its stem; the rest is the side balloons"""
    ch,cw=b.shape[:2]; a=b[...,3]>24; ys,xs=np.nonzero(a); y0,y1=ys.min(),ys.max(); x0,x1=np.percentile(xs,[.5,99.5]); wd=x1-x0
    top=a[y0+4:y0+int((y1-y0)*.12)+5]; cx=np.nonzero(top)[1].mean()
    im=cv2.GaussianBlur(cv2.cvtColor(b[...,2::-1].copy(),cv2.COLOR_BGR2LAB).astype(float),(0,0),.8)
    def costs(im,al):
        out=[]
        for dy,dx,w in((0,1,1),(1,0,1),(1,1,.7),(1,-1,.7)):
            q=np.roll(np.roll(im,-dy,0),-dx,1); d=np.sqrt(((im-q)**2).sum(-1)); dark=np.clip((60-im[...,0])/60,0,1)
            out.append((dy,dx,w*(.05+np.exp(-(d/11)**2))*(1-.6*dark)*np.minimum(al,np.roll(np.roll(al,-dy,0),-dx,1))+1e-4))
        return out
    al=b[...,3]/255.
    yy,xx=np.mgrid[:ch,:cw]; r=wd*.2
    src=a&(abs(xx-cx)<wd*.09)&(yy<y0+(y1-y0)*.97)
    side=a&(abs(xx-cx)>wd*.30)
    g=maxflow.Graph[float](); N=g.add_grid_nodes((ch,cw))
    for dy,dx,c in costs(im,al):
        st=np.zeros((3,3)); st[1+dy,1+dx]=1
        if dx==-1: c[:,0]=0
        if dx==1: c[:,-1]=0
        if dy: c[-1]=0
        g.add_grid_edges(N,weights=c,structure=st,symmetric=True)
    g.add_grid_tedges(N,src*1e6,side*1e6); g.maxflow(); m=~g.get_grid_segments(N)&a
    # a balloon is symmetric: what one side shows clean fills the outline of the other
    l,n=ndi.label(m); m=l==1+int(np.argmax(ndi.sum(m,l,range(1,n+1))))
    return m,cx,(y0,y1,x0,x1)
if __name__=='__main__':
    S=Image.new('RGB',(5*390,3*420),(70,110,90))
    for i,w in enumerate(W):
        z=np.array(Image.open(f'bal/{w}_bal.png'));cw,ch=z.shape[1]//6,z.shape[0]//9; b=z[:ch,:cw]
        m,cx,bb=split(b); c=b.copy(); c[...,3]=np.where(m,b[...,3],0); s=b.copy(); s[...,3]=np.where(m,0,b[...,3])
        X,Y=i%5*390,i//5*420
        for im,dx,dy,sz in((b,0,14,190),(c,195,14,190),(s,0,214,190)):
            t=Image.fromarray(im[:int(ch*.62)]); t.thumbnail((sz,sz)); S.paste(t,(X+dx,Y+dy),t)
        ImageDraw.Draw(S).text((X+2,Y),w,fill='white')
    S.save('bal/split.png')
