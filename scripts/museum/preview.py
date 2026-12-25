"""python preview.py id "frame,yaw,pitch,zoom[,w,h] ..." out.jpg  -> desktop render with the app's own shaders (headless Chrome, software GL)"""
import re,sys,base64,json,subprocess,os,time
W=os.getcwd().replace("\\","/"); PV=".tmp/musee/pv"; AS="app/src/main/assets/museum"
def shaders():
    s=open("app/src/main/java/com/goodbrainrot/app/ui/museum/MuseumShaders.kt",encoding="utf8").read(); d={}
    for m in re.finditer(r'const val (\w+) = (LIGHT \+ )?"""(.*?)"""',s,re.S): d[m[1]]=(d["LIGHT"] if m[2] else "")+m[3]
    return d
def b64(p):
    b=open(p,"rb").read()
    if p.endswith(".mus"): from pack import unpack; b=unpack(b)
    return base64.b64encode(b).decode()
def main(kid,views,out,cell=(700,700),cols=None,nofur=False,flat=False):
    J=json.load(open(f"{PV}/{kid}.json")); sh=shaders(); res={"mus":b64(f"{AS}/{kid}.mus")}; img={"col":f"{AS}/{kid}_c.webp","nor":f"{AS}/{kid}_n.webp","pano":f"{AS}/{J['pano']}.webp"}
    if J.get("pore"): img["pore"]=f"{AS}/s_{J['pore']}.webp"
    if J["ground"]: img["ground"]=f"{AS}/{J['ground']}.webp"
    if J["card"]: img["card"]=f"{AS}/{J['card']}.webp"
    for t in J["things"]: img["t_"+t["id"]]=f"{AS}/{t['id']}_c.webp"; res["t_"+t["id"]]=b64(f"{AS}/{t['id']}.mus")
    if "grass" in J: res["grass"]=b64(f"{PV}/{kid}_grass.bin")
    if J["card"]: res["cards"]=b64(f"{PV}/{kid}_cards.bin")
    img={k:"data:image/webp;base64,"+b64(v) for k,v in img.items() if os.path.exists(v)}
    vs=[[float(a) for a in v.split(",")] for v in views.split()]; cols=cols or min(3,len(vs)); rows=-(-len(vs)//cols)
    html=open(".tmp/musee/preview.html",encoding="utf8").read().replace("/*DATA*/",f"const J={json.dumps(J)},SH={json.dumps(sh)},RES={json.dumps(res)},IMG={json.dumps(list(img))},VS={json.dumps(vs)},CW={cell[0]},CH={cell[1]},COLS={cols},ROWS={rows},NOFUR={json.dumps(nofur)};").replace("<!--IMGS-->","".join(f'<img id="i_{k}" src="{v}">' for k,v in img.items()))
    p=f"{PV}/{kid}_view.html"; open(p,"w",encoding="utf8").write(html); png=out.rsplit(".",1)[0]+"_raw.png"
    r=subprocess.run([r"C:\Program Files\Google\Chrome\Application\chrome.exe","--headless=new","--use-angle=swiftshader","--enable-unsafe-swiftshader","--ignore-gpu-blocklist","--hide-scrollbars",f"--user-data-dir={W}/.tmp/musee/chrome",f"--window-size={cell[0]*cols},{cell[1]*rows}","--virtual-time-budget=60000","--timeout=200000",f"--screenshot={W}/{png}","--enable-logging=stderr",f"file:///{W}/{p}"],capture_output=True,text=True,encoding="utf8",errors="replace",timeout=280)
    for l in r.stderr.splitlines():
        if "CONSOLE" in l: print(l[:900])
    from PIL import Image
    Image.open(png).convert("RGB").save(out,quality=90); print(out)
if __name__=="__main__":
    a=sys.argv; c=tuple(int(x) for x in a[4].split("x")) if len(a)>4 else (700,700); main(a[1],a[2],a[3],c,int(a[5]) if len(a)>5 else None,"nofur" in a)
