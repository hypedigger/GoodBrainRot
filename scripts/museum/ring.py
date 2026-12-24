"""ring.py: two pictures of the same country joined into one full circle, without any mirror ; python ring.py [names]"""
import numpy as np, cv2, sys, os; from PIL import Image
R=".tmp/musee/ref/p_"; A="app/src/main/assets/museum/p_"; F=110 # width of the joins
# name: first picture, its horizon, second picture, its horizon, part of the second one that is used
L={"savanna":("savanna_140",.65,"savanna_141",.645,(0,1)),"kopje":("kopje_140",.68,"kopje_141",.69,(0,1)),"river":("river_140",.59,"river_140",.59,(1,0)),"cretaceous":("cretaceous_121",.63,"cretaceous_122",.705,(.17,1)),
"ice":("ice_22",.58,"ice_21",.672,(0,1)),"antarctic":("antarctic_22",.57,"antarctic_21",.548,(0,1)),"meadow":("meadow_22",.46,"meadow_21",.553,(0,1)),"aerial":("aerial_71",.5,"aerial_72",.5,(0,1)),"ocean":("ocean_21",.45,"ocean_22",.45,(0,1)),"reef":("reef_21",.42,"reef_22",.42,(0,1)),"hall":("hall_21",.6,"hall_21",.6,(1,0))}
SKY=("meadow","river","cretaceous","savanna","kopje")
def half(n,h,to,crop):
    a=np.asarray(Image.open(R+n+".png").convert("RGB")).astype(np.float32); H,W=a.shape[:2]; f=crop[0]>crop[1]; x0,x1=sorted(crop); w=1024+F; X=np.linspace(x0*W,x1*W-1,w,dtype=np.float32); X=X[::-1].copy() if f else X
    y=(np.arange(1024)+.5)/1024; Y=np.where(y<to,y/to*h,h+(y-to)/(1-to)*(1-h))*H-.5; a=cv2.GaussianBlur(a,(0,0),.7); return cv2.remap(a,np.tile(X,(1024,1)),np.tile(Y.astype(np.float32)[:,None],(1,w)),cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
def ring(k,q=74):
    a,ha,b,hb,c=L[k]; a=half(a,ha,ha,(0,1)); b=half(b,hb,ha,c); m=lambda z:cv2.GaussianBlur(np.median(z,1).reshape(1024,1,3),(1,0) if 0 else (1,181),45); b=np.clip(b*np.clip(m(a)/np.maximum(m(b),4),.6,1.6),0,255)
    # the light is evened out on both sides of each join
    w=a.shape[1]; r=np.clip(1-np.arange(w)/(w*.55),0,1); r=(r*r*(3-2*r))[None,:,None].astype(np.float32); d=m(a[:,-F:])-m(b[:,:F]); a=a-d/2*r[:,::-1]; b=b+d/2*r; d=m(b[:,-F:])-m(a[:,:F]); b=b-d/2*r[:,::-1]; a=a+d/2*r
    t=np.linspace(0,1,F)[None,:,None]; t=t*t*(3-2*t); o=np.zeros((1024,2048,3),np.float32); o[:,F:1024]=a[:,F:1024]; o[:,1024+F:]=b[:,F:1024]; o[:,1024:1024+F]=a[:,1024:]*(1-t)+b[:,:F]*t; o[:,:F]=b[:,1024:]*(1-t)+a[:,:F]*t
    if k in SKY: y=(np.arange(1024)+.5)/1024; z=(o@np.array([.3,.59,.11],np.float32))[...,None]; u=np.clip((ha-y)/.05,0,1)[:,None,None]; bl=np.clip((o[...,2:]-o[...,:1]+28)/50,0,1); o=o+((z+(o-z)*1.35)*np.array([.93,.985,1.05],np.float32)-o)*u*bl # a clearer blue
    Image.fromarray(np.clip(o,0,255).astype(np.uint8)).save(A+k+".webp",quality=q,method=6); print(k,os.path.getsize(A+k+".webp")//1024)
if __name__=="__main__":
    for k in sys.argv[1:] or L: ring(k)
