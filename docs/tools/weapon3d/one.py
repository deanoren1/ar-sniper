"""one.py out.png id : a whole sheet captured in one picture (1329x887) -> 1536x1024"""
import sys,glob; from PIL import Image
for o,k in zip(sys.argv[1::2],sys.argv[2::2]):
    im=Image.open(glob.glob(f'/tmp/claude-tool-results/*/*{k}.png')[0]).convert('RGB'); w=im.width; h=round(w*1024/1536); S=Image.new('RGB',(w,h),(0,255,0)); S.paste(im.crop((0,0,w,min(h,im.height-1))),(0,0)); S.resize((1536,1024),3).save(o)
