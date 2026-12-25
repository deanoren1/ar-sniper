"""Stage-map node icons: puts a painted 3x2 icon sheet (cells 1-5 = stages, from ChatGPT) into the gold node frames.
usage: map_nodes.py <world> <sheet.png> [cells_w cells_h [only these stages ...]]   (sheet = the 1536x1024 grid, any scale, top-left aligned)
Output: res/drawable-nodpi/jw_pn_<world>_1..5.webp, same size and star slots as the cyber nodes."""
import sys
from PIL import Image, ImageDraw, ImageFilter
D='app/src/main/res/drawable-nodpi/'
DX={1:0,2:-2.7,3:-3.5,4:-4.1,5:0}
S=4
def mask(n,size):
    """white = the window that shows the scene (frame, badge, ribbon and star bar stay)"""
    W,H=size; m=Image.new('L',(W*S,H*S),0); d=ImageDraw.Draw(m); k=S/2
    def p(pts,f): d.polygon([((x+DX[n]*2)*k,y*k) for x,y in pts],fill=f)
    def r(x0,y0,x1,y1,rad,f): d.rounded_rectangle([(x0+DX[n]*2)*k,y0*k,(x1+DX[n]*2)*k,y1*k],rad*k,fill=f)
    if n<5:
        r(54,152,645,716,118,255)
        p([(228,60),(348,0),(470,60),(470,160),(348,226),(228,160)],0)
        r(133,580,566,730,46,0)
    else:
        r(62,222,802,914,165,255)
        p([(306,160),(433,100),(560,160),(560,278),(433,342),(306,278)],0)
        p([(240,150),(625,150),(622,236),(560,250),(306,250),(246,246)],0)
        r(183,653,685,792,22,0)
        p([(126,740),(190,724),(230,785),(230,838),(134,838),(156,786)],0)
        p([(740,740),(680,724),(640,785),(640,838),(734,838),(714,786)],0)
        r(212,776,652,914,46,0)
    return m.resize(size,Image.LANCZOS)
def clean_rim(im,n):
    """the frames come from the cyber nodes, whose star bar has a neon purple rim: make the rim dark brown (stages 1-4)"""
    if n>4: return im
    W,H=im.size; r=lambda i:(65+DX[n]+i,288+i*0.6,285+DX[n]-i,366)
    ring=Image.new('L',(W*S,H*S),0); d=ImageDraw.Draw(ring)
    for i,f in ((0,255),(7,0)): d.rounded_rectangle([v*S for v in r(i)],(24-i)*S,fill=f)
    ring=ring.resize((W,H),Image.LANCZOS).load(); px=im.load()
    for y in range(280,366):
        for x in range(55,min(W,296)):
            R,G,B,A=px[x,y]
            if ring[x,y]>90 and A and B>G+6 and R<B*2.2:
                v=min(255,int((R+G+B)/3)); v=min(v,95); px[x,y]=(v,int(v*.42),int(v*.2),A)
    return im
def main():
    w,f=sys.argv[1:3]; only=[int(v) for v in sys.argv[5:]] or range(1,6); sh=Image.open(f).convert('RGB')
    gw,gh=(float(sys.argv[3]),float(sys.argv[4])) if len(sys.argv)>4 else sh.size
    c=gw/3
    for n in only:
        base=Image.open(f'{D}jw_pn_cyber_{n}.webp').convert('RGBA'); m=mask(n,base.size)
        x=((n-1)%3)*c; y=((n-1)//3)*c; pad=c*0.016
        cell=sh.crop((int(x+pad),int(y+pad),int(x+c-pad),int(y+c-pad)))
        # the scene is centred in the window; the badge covers its top and the star bar its bottom
        b=(26+DX[n],74,324+DX[n],360) if n<5 else (29,109,403,459)
        ww=round(b[2]-b[0]); hh=round(b[3]-b[1]); side=max(ww,hh)
        cell=cell.resize((side,side),Image.LANCZOS)
        cx=(side-ww)//2; cy=(side-hh)//2; cell=cell.crop((cx,cy,cx+ww,cy+hh))
        sc=Image.new('RGB',base.size); sc.paste(cell,(round(b[0]),round(b[1])))
        # soft inner shadow, so the scene sits inside the frame
        sm=m.filter(ImageFilter.GaussianBlur(5)).point(lambda v:max(0,min(255,int((v-128)*2.0+60))))
        sc=Image.composite(sc,Image.new('RGB',base.size,(20,8,4)),sm.point(lambda v:int(110+v*145/255)))
        out=base.copy(); out.paste(sc,(0,0),m); out.putalpha(base.getchannel('A'))
        out=clean_rim(out,n)
        out.save(f'{D}jw_pn_{w}_{n}.webp',quality=92,method=6)
if __name__=='__main__': main()
