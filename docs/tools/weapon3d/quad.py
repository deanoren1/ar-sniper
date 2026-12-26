"""quad.py out.png id_tl id_tr id_bl id_br : joins 4 captures into one 1536x1024 sheet"""
import sys,glob; from PIL import Image
S=Image.new('RGB',(1536,1024),(0,255,0))
for i,k in enumerate(sys.argv[2:6]): im=Image.open(glob.glob(f'/tmp/claude-tool-results/*/*{k}.png')[0]).convert('RGB'); S.paste(im.crop((0,0,768,512)),(i%2*768,i//2*512))
S.save(sys.argv[1])
