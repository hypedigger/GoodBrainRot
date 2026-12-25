import numpy as np; from PIL import Image, ImageFilter
p="app/src/main/assets/museum/g_jungle.webp"; a=np.asarray(Image.open(".tmp/musee/out/g_jungle_before.webp").convert("RGB")).astype(float)/255; h,w=a.shape[:2]
def soft(x,r,f=ImageFilter.GaussianBlur):
    t=np.tile(x,(3,3)+(1,)*(x.ndim-2)); return np.asarray(Image.fromarray(np.uint8(np.clip(t,0,1)*255)).filter(f(r))).astype(float)[h:2*h,w:2*w]/255
l=a@[.3,.59,.11]; green=np.clip((a[...,1]-np.maximum(a[...,0],a[...,2]))/.10,0,1); near=soft(l,1.6); base=soft(l,30)
k=np.clip((near-base-.13)/.10,0,1)*(1-green); k=soft(soft(k,5,ImageFilter.MaxFilter),1.2)[...,None]*(1-green[...,None])
leaf=a*np.array([.50,.36,.22]); o=a*(1-k)+leaf*k; g=soft(green,1.5)[...,None]; o=o*(1-g)+o*np.array([.66,.74,.62])*g
Image.fromarray(np.uint8(np.clip(o,0,1)*255)).save(p,quality=86,method=6); Image.fromarray(np.uint8(np.clip(o,0,1)*255)).save(".tmp/musee/j.png")
