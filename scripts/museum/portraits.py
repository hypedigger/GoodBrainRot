"""portraits.py id... : round portraits from our own renders (view, then crop x0,y0,side as fractions)"""
import sys; sys.path.insert(0,".tmp/musee"); import preview; from PIL import Image
V=dict(tiger=("0,0.45,0.05,0.5",None),elephant=("0,0.55,0.04,0.62",None),giraffe=("0,0.75,0.0,0.36",None),polar_bear=("0,0.55,0.05,0.55",None),horse=("0,0.75,0.03,0.42",None),humpback=("0,0.75,0.0,0.62",None),penguin=("0,0.65,0.05,0.5",None),turtle=("0,0.6,0.25,0.75",None),eagle=("0,0.5,0.15,0.5",None),shark=("0,0.6,0.0,0.6",None),trex=("0,0.6,0.02,0.5",None),brachio=("0,0.6,0.02,0.62",None),gorilla=("0,0.5,0.05,0.6",None),lion=("0,0.5,0.05,0.55",None),crocodile=("0,-0.62,0.08,0.62",None))
ids=sys.argv[1:] or list(V); S=Image.new("RGB",(300*7,300*(-(-len(ids)//7))))
for i,k in enumerate(ids):
    v,c=V[k]; o=f".tmp/musee/pt_{k}.jpg"; preview.main(k,v,o,(720,720),1); im=Image.open(o)
    if c: x,y,s=[int(t*720) for t in c]; im=im.crop((x,y,x+s,y+s))
    im=im.resize((288,288),Image.LANCZOS); im.save(f"app/src/main/res/drawable-nodpi/mu_{k}.webp",quality=86,method=6); S.paste(im,((i%7)*300,i//7*300))
S.save(".tmp/musee/p1.jpg")
