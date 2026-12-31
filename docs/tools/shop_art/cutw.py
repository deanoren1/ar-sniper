s=open('cut.py').read()
a=s.index("order='''"); b=s.index("'''",a+10)+3
O='''c0df8b0a mortar g
a71ccf67 grenade_launcher g
59ddac5c minigun g
c9d6c90f flamethrower g
175d9d6a rocket_pod g
fdc8f19b tesla_blaster g
20dc9234 time_freezer g
a04a45a0 portal_gun g
5fcce5ed shotgun g
adff9a2c frost_cannon g
74ea6b97 pulse_rifle g
2d44236f gravity_gun g
545a9e46 shield_projector g
0aa45cee drone_launcher g
9a2852c9 smg g
f85e42c3 bio_rifle m
0c4ccbf1 rocket_launcher m'''
s=s[:a]+"order='''"+O+"'''"+s[b:]
s=s.replace("1798699570000","1798709570000").replace("'gravity_gun'","'none'")
s=s.replace("        if st[i,4]<250: o[lab==i]=0","        if i!=1+st[1:,4].argmax(): o[lab==i]=0")
s=s.replace("(5*640,5*450)","(5*640,4*450)")
exec(s)
