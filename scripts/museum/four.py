import sys; from PIL import Image
k=sys.argv[1]; vs=(sys.argv[3].split(",") if len(sys.argv)>3 else ("side","front","top","back")); a=[Image.open(f".tmp/musee/look_{k}_{v}.png") for v in vs]
w=max(x.width for x in a); h1=max(x.height for x in a[:2]); h2=max([x.height for x in a[2:]]+[1]); S=Image.new("RGB",(2*w,h1+h2),"white")
for i,x in enumerate(a): S.paste(x,(i%2*w,i//2*h1))
S.save(sys.argv[2])
