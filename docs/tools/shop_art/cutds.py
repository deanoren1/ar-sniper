s=open('/home/claude/work/shopart/cut.py').read()
a=s.index("order='''"); b=s.index("'''",a+10)+3
O='''5469ffad ds_frame g
61e098d9 ds_shotfx g
050e4277 ds_medal g
cba582cd ds_ic_flag g
2bab37fa ds_ic_stats g
8fb39fa3 ds_ic_pencil g'''
s=s[:a]+"order='''"+O+"'''"+s[b:]
s=s.replace("1798699570000","1798709570000").replace("'gravity_gun'","'none'")
s=s.replace("        if st[i,4]<250: o[lab==i]=0","        if i!=1+st[1:,4].argmax(): o[lab==i]=0")
s=s.replace("(5*640,5*450)","(5*640,4*450)")
s=s.replace("out/arm_w_","dsout/").replace("'out'","'dsout'").replace('(620/im.width,440/im.height)','(420/im.width,420/im.height)')
exec(s)
