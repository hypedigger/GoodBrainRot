import numpy as np, cv2, sys; from PIL import Image
A="app/src/main/assets/museum"; S=512; Q=4
def save(k,a,q=82):
    lo,hi=np.percentile(a,.5),np.percentile(a,99.5); a=np.clip((a-lo)/(hi-lo),0,1); a=np.clip(.5+a-a.mean(),0,1); Image.fromarray((a*255).astype(np.uint8)).convert("RGB").save(f"{A}/s_{k}.webp",quality=q,method=6)
def hair(n=9000,lmin=50,lmax=110,seed=2,th=(1,2)):
    r=np.random.RandomState(seed); Z=S*2; a=np.full((Z,Z),70,np.uint8)
    fx=lambda x,y:.16*np.sin(2*np.pi*x/Z*2+1)+.13*np.sin(2*np.pi*(y/Z*2+x/Z))+.10*np.sin(2*np.pi*(y/Z-x/Z*3))
    for i in range(n):
        x,y=r.rand(2)*Z; L=r.uniform(lmin,lmax)*1.6; p=[]; an=r.normal(0,.10)
        for t in np.linspace(0,1,7): g=fx(x,y)+an; p.append((x,y)); x+=np.sin(g)*L/6; y+=np.cos(g)*L/6
        p=np.array(p); c=int(r.uniform(60,235)); w=int(r.randint(th[0],th[1]+1))
        for ox in (-Z,0,Z):
            for oy in (-Z,0,Z):
                z=p+(ox,oy)
                if z.max(0).min()<0 or z.min(0).max()>Z: continue
                cv2.polylines(a,[np.round(z*16).astype(np.int32)],False,c,w,cv2.LINE_AA,4)
    return np.asarray(Image.fromarray(a).resize((S,S),Image.LANCZOS)).astype(float)
def feather(cols=12,rows=20,seed=4):
    r=np.random.RandomState(seed); Z=S*2; a=np.zeros((Z,Z)); w=Z/cols; h=Z/rows; yy,xx=np.mgrid[0:Z,0:Z].astype(float)
    for j in range(rows+3,-4,-1):
        for i in range(-1,cols+1):
            jj,ii=j%rows,i%cols; q=np.random.RandomState(jj*97+ii*13+seed); cx=(i+.5+(jj%2)*.5+q.uniform(-.1,.1))*w; cy=(j+q.uniform(-.15,.15))*h; rx=w*.62*q.uniform(.92,1.08); ry=h*2.3
            x0,x1=int(max(0,cx-rx)),int(min(Z,cx+rx+1)); y0,y1=int(max(0,cy-h)),int(min(Z,cy+ry+1))
            if x0>=x1 or y0>=y1: continue
            X=(xx[y0:y1,x0:x1]-cx)/rx; Y=(yy[y0:y1,x0:x1]-cy)/ry; d=X*X+np.maximum(Y,0)**2.4; m=d<1; v=.30+.62*np.clip(Y,0,1)-.20*X*X+.05*np.sin((Y*3-abs(X)*1.6)*38)-.10*np.exp(-(X/.05)**2); v*=q.uniform(.92,1.06); e=np.clip((1-d)/.10,0,1); s=a[y0:y1,x0:x1]; s[m]=(s*(1-e)*.55+v*e)[m]
    return np.asarray(Image.fromarray((np.clip(a,0,1.2)/1.2*255).astype(np.uint8)).resize((S,S),Image.LANCZOS)).astype(float)
def per(k,r): # periodic noise
    a=np.tile(r.rand(k,k).astype(np.float32),(3,3)); return cv2.resize(a,(S*3,S*3),interpolation=cv2.INTER_CUBIC)[S:2*S,S:2*S]-.5
def whale(seed=3):
    r=np.random.RandomState(seed); a=.5+.10*per(9,r)+.08*per(24,r)+.06*per(80,r)+.05*per(220,r); b=np.zeros((S,S),np.uint8)
    for i in range(130):
        x,y=r.rand(2)*S; t=r.uniform(0,np.pi); L=r.uniform(20,130); p=np.array([(x,y),(x+np.cos(t)*L,y+np.sin(t)*L)])
        for ox in (-S,0,S):
            for oy in (-S,0,S): cv2.polylines(b,[np.round((p+(ox,oy))*16).astype(np.int32)],False,int(r.uniform(40,130)),1,cv2.LINE_AA,4)
    return (a-b/255.*.30)*255
if __name__=="__main__":
    save("hair",hair()); save("coat",hair(5200,150,300,9,(2,4))); save("feather",feather()); save("whale",whale())
    from os.path import getsize; print({k:getsize(f"{A}/s_{k}.webp")//1024 for k in ("hair","coat","feather","whale")})
    im=[np.asarray(Image.open(f"{A}/s_{k}.webp")) for k in ("hair","coat","feather","whale")]; Image.fromarray(np.concatenate(im,1)).save(".tmp/musee/sheet.jpg")
