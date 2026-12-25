"""python land.py names : panoramas + grounds -> assets/museum (webp). The ground takes the mean colour of the foreground of its panorama."""
import sys,os,numpy as np; from PIL import Image,ImageFilter
A="app/src/main/assets/museum"; R=".tmp/musee/ref"
# name: panorama, ground source (file, box or None), rows of the panorama giving the ground colour
L={"savanna":("savanna_22",("p_savanna_22",(0,560,460,1020)),(560,700)),"kopje":("kopje_22",("p_kopje_22",(500,560,960,1020)),(560,700)),"ice":("ice_22",("g_snow",None),(640,760)),"antarctic":("antarctic_22",("g_snow",None),(620,760)),
"river":("river_22",("g_mud",None),(860,1000)),"meadow":("meadow_22",("p_meadow_22",(300,560,760,1020)),(560,700)),"jungle":("jungle_22",("g_jungle",None),(830,960)),"cretaceous":("cretaceous_22",("g_cret",None),(740,900)),"hall":("hall_21",("g_hall",None),(700,860)),"reef":("reef_21",("g_sand",None),None),"ocean":("ocean_21",None,None),"aerial":("aerial_71",None,None)}
def tile(im,s=1024):
    a=np.asarray(im.convert("RGB").resize((s,s),Image.LANCZOS)).astype(float); lo=np.asarray(im.convert("RGB").resize((s,s)).filter(ImageFilter.GaussianBlur(s/7))).astype(float); a=a-lo*.9+lo.mean((0,1))*.9
    b=np.roll(a,(s//2,s//2),(0,1)); x=np.abs(np.linspace(-1,1,s)); w=np.clip((np.maximum(x[None],x[:,None])-.55)/.4,0,1); rng=np.random.RandomState(4); n=np.asarray(Image.fromarray((rng.rand(24,24)*255).astype(np.uint8)).resize((s,s),Image.BICUBIC))/255.; w=np.clip(w+(n-.5)*.9*(w>0)*(w<1),0,1); w=w*w*(3-2*w)
    return a*(1-w[...,None])+b*w[...,None]
def go(names):
    os.makedirs(A,exist_ok=True)
    for n in names:
        p,g,rows=L[n]; P=Image.open(f"{R}/p_{p}.png").convert("RGB"); P.save(f"{A}/p_{n}.webp",quality=74,method=6); t=0
        if g:
            im=Image.open(f"{R}/{g[0]}.png"); im=im.crop(g[1]) if g[1] else im; a=tile(im)
            if rows: m=np.asarray(P)[rows[0]:rows[1]].astype(float).mean((0,1)); a=a*(m/a.mean((0,1)))
            Image.fromarray(np.clip(a,0,255).astype(np.uint8)).resize((768,768),Image.LANCZOS).save(f"{A}/g_{n}.webp",quality=74,method=6); t=os.path.getsize(f"{A}/g_{n}.webp")//1024
        print(n,os.path.getsize(f"{A}/p_{n}.webp")//1024,t)
BOX={"scales":(540,120,1000,580),"elephant":(210,290,800,880)}
def pore(k,seed,src=None):
    """skin grain: heights only, 512, tileable"""
    im=Image.open(f"{R}/s_{k}_{seed}.png").crop(BOX.get(k,(0,0,1024,1024))).convert("L").convert("RGB"); a=tile(im,1024).mean(-1); a=np.asarray(Image.fromarray(np.clip(a,0,255).astype(np.uint8)).resize((512,512),Image.LANCZOS)).astype(float); lo,hi=np.percentile(a,1),np.percentile(a,99); a=np.clip((a-lo)/(hi-lo),0,1); a=np.clip(.5+(a-a.mean())*1.0,0,1); Image.fromarray((a*255).astype(np.uint8)).convert("RGB").save(f"{A}/s_{k}.webp",quality=80,method=6); print(k,os.path.getsize(f"{A}/s_{k}.webp")//1024)
if __name__=="__main__":
    for a in sys.argv[1:]:
        if ":" in a: pore(*a.split(":"))
        else: go([a])
