"""Every rig2 monster sheet has its own painted projectile in cell (row 7, col 4). This cuts them to assets/ownshot/<sheet>.webp
and writes index.txt: name  trail(deg, 0=right, y down | spin | up)  hit(splat fire boom orb rock spike)  colour  cx cy core-diameter
Sheets where the cell shows the monster itself, and the balloon monsters (their bomb is drawn per world) are left out."""
import os,sys,numpy as np
from PIL import Image
from scipy import ndimage as ndi
R=sys.argv[1]; D=R+'/app/src/main/res/drawable-nodpi/'; O=R+'/app/src/main/assets/ownshot/'; os.makedirs(O,exist_ok=True)
T='''candy_0_0 spin rock|candy_0_1 spin rock|candy_1_0 180 orb|candy_2_0 up splat F06AB0|candy_2_1 180 splat FF7FB0|candy_4_0 spin orb
cloud_0_0 spin rock|cloud_0_1 up spike|cloud_1_0 spin orb|cloud_2_0 up splat C58BE6|cloud_2_1 spin splat 4FD6A0|cloud_4_0 -45 orb
crystal_0_0 180 rock|crystal_0_1 162 spike|crystal_1_0 spin orb|crystal_2_0 up splat B46BFF|crystal_2_1 -62 spike|crystal_4_0 180 orb
cyber_0_0 180 rock|cyber_0_1 180 orb|cyber_1_0 180 orb|cyber_2_0 180 spike|cyber_2_1 180 orb|cyber_4_0 172 splat 3FC4FF
desert_0_0 spin rock|desert_0_1 up rock|desert_1_0 spin rock|desert_2_1 -90 spike|desert_4_0 spin orb
forest_0_0 spin rock|forest_0_1 168 rock|forest_1_0 spin rock|forest_2_0 150 spike|forest_2_1 spin rock|forest_4_0 165 spike
haunted_0_0 up rock|haunted_0_1 158 spike|haunted_1_0 -90 orb|haunted_2_0 up splat 8BE02A|haunted_2_1 180 orb|haunted_4_0 spin splat 4CE03A
industrial_0_0 180 rock|industrial_0_1 180 rock|industrial_1_0 spin rock|industrial_2_0 135 rock|industrial_2_1 168 splat 3E2C22|industrial_4_0 spin orb
jungle_0_1 spin rock|jungle_2_1 180 spike
market_0_0 spin rock|market_0_1 spin orb|market_1_0 180 fire|market_2_0 170 fire|market_4_0 172 spike|market_4_1 145 spike
pirate_0_0 spin rock|pirate_0_1 up rock|pirate_1_0 180 splat 5A2A6E|pirate_2_0 up splat 6FDB35|pirate_2_1 up rock|pirate_4_0 -90 boom
ruins_0_0 spin orb|ruins_0_1 spin rock|ruins_2_0 up spike|ruins_2_1 spin rock
space_0_0 180 rock|space_0_1 180 orb|space_1_0 180 orb|space_2_0 180 rock|space_2_1 180 spike|space_4_0 180 orb
tundra_0_0 spin rock
underwater_0_0 180 rock|underwater_0_1 172 rock|underwater_1_0 up splat 5FD0FF|underwater_2_0 162 rock|underwater_2_1 up splat 5A3AC8|underwater_4_1 165 rock
volcano_0_0 -45 rock|volcano_0_1 up spike|volcano_1_0 up splat FF7A1E|volcano_2_0 -55 fire|volcano_4_0 -60 fire
f_candy_4_1 up splat FFA6D0|f_cloud_4_1 spin fire|f_crystal_4_1 180 orb|f_cyber_4_1 180 orb|f_desert_4_1 up orb|f_forest_4_1 150 spike|f_haunted_4_1 -82 orb
f_market_1_1 176 fire|f_pirate_4_1 -72 orb|f_ruins_4_0 spin orb|f_space_4_1 180 orb|f_underwater_1_1 178 boom|f_underwater_4_0 155 spike|f_volcano_1_1 -52 fire|f_volcano_4_1 -52 fire'''
rows=[]; sheet=[]
for e in T.replace('\n','|').split('|'):
    p=e.split(); n='rig2'+('' if p[0].startswith('f_') else '_')+p[0]
    f=D+n+'.webp'
    if not os.path.exists(f): print('missing',n); continue
    z=np.array(Image.open(f).convert('RGBA')); cw,ch=z.shape[1]//6,z.shape[0]//9; c=z[7*ch:8*ch,4*cw:5*cw].copy()
    a=c[...,3]>20; l,k=ndi.label(ndi.binary_dilation(a,iterations=6)); 
    if k>1:   # bleed from the neighbour cell at the edge
        s=ndi.sum(a,l,range(1,k+1)); 
        for i in range(1,k+1):
            ys,xs=np.nonzero(l==i)
            if i!=1+int(np.argmax(s)) and (ys.min()<8 or ys.max()>ch-9 or xs.min()<3 or xs.max()>cw-4) and s[i-1]<s.max()*.12: c[...,3][l==i]=0
    a=c[...,3]>20; ys,xs=np.nonzero(a); c=c[ys.min():ys.max()+1,xs.min():xs.max()+1]; a=c[...,3]>60; ys,xs=np.nonzero(a); w=c[...,3][a]/255.
    if p[1] in('spin','up'):
        cx,cy=(xs.min()+xs.max())/2,(ys.min()+ys.max())/2; dia=.86*max(np.ptp(xs),np.ptp(ys))
    else:
        t=np.deg2rad(float(p[1])); u=np.array([np.cos(t),np.sin(t)]); v=np.array([-u[1],u[0]])
        al=xs*u[0]+ys*u[1]; pe=xs*v[0]+ys*v[1]; lo,hi=np.percentile(al,[.5,99.5]); pl,ph=np.percentile(pe,[2,98]); th=max(ph-pl,.45*(hi-lo)); th=min(th,hi-lo)
        q=u*(lo+th*.5)+v*np.average(pe,weights=w); cx,cy=q; dia=th*.95
    rgb=c[a][:,:3].astype(float); mx=rgb.max(1); sat=(mx-rgb.min(1))/np.maximum(mx,1); g=(sat>.45)&(mx>110)
    col=p[3] if len(p)>3 else ('%02X%02X%02X'%tuple(int(x) for x in (rgb[g].mean(0) if g.sum()>50 else (255,224,160))))
    Image.fromarray(c).save(O+n+'.webp',quality=90,method=6); rows.append(f'{n} {p[1]} {p[2]} {col} {cx:.1f} {cy:.1f} {dia:.1f}')
open(O+'index.txt','w').write('\n'.join(rows)+'\n'); print(len(rows)); 
