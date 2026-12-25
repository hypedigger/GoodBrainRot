"""sky.py: gives an old panorama a new sky: graft(old image, donor, donor sky height 0..1, horizon of the old one 0..1)"""
import numpy as np, cv2, sys; from PIL import Image
def graft(a,d,dh,hz,mirror=False,warm=1.0):
    a=np.asarray(a.convert("RGB")).astype(np.float32); d=np.asarray(d.convert("RGB")).astype(np.float32); H,W=a.shape[:2]; h=int(hz*H)
    # the old sky: a smooth surface fitted on what looks like sky, a few rounds
    Y,X=np.mgrid[0:h:6,0:W:6]; x=X/W-.5; y=Y/h-.5; B=np.stack([x*0+1,x,y,x*x,x*y,y*y,x**3,x*x*y,x*y*y,y**3],-1).reshape(-1,10); P=a[:h:6,::6].reshape(-1,3); ok=(Y.ravel()<.45*h)|((P.mean(1)>np.percentile(P.mean(1),55)))
    for _ in range(12): C=np.linalg.lstsq(B[ok],P[ok],rcond=None)[0]; ok=np.abs(B@C-P).max(1)<(14 if _<6 else 9)
    Y,X=np.mgrid[0:h,0:W].astype(np.float32); x=X/W-.5; y=Y/h-.5; F=sum(q[...,None]*c for q,c in zip([x*0+1,x,y,x*x,x*y,y*y,x**3,x*x*y,x*y*y,y**3],C))
    m=np.clip(1-(np.abs(a[:h]-F).max(2)-10)/14,0,1)
    # only what is joined to the top is sky
    n,l=cv2.connectedComponents((m>.3).astype(np.uint8),connectivity=8); top=np.unique(l[2]); keep=np.isin(l,top[top>0]); big=np.bincount(l.ravel()); keep|=(big[l]<900)&(m>.3)&(np.arange(h)[:,None]<.8*h) ; m=m*cv2.dilate(keep.astype(np.uint8),np.ones((3,3),np.uint8))
    m=cv2.GaussianBlur(m,(0,0),.8); s=cv2.resize(d[:int(dh*H)],(W,h),interpolation=cv2.INTER_CUBIC); s=s[:,::-1] if mirror else s
    k=np.array([.93,.99,1.06],np.float32)*1.04; low=a.copy()*1.0; low=np.clip(low*k,0,255) # the land under a blue sky is less yellow
    low[:h]=low[:h]*(1-m[...,None])+s*m[...,None]; return Image.fromarray(np.clip(low,0,255).astype(np.uint8))
def field(a,hz,land=.62,air=1.12):
    """the dry fields a little paler, the sky a little bluer"""
    a=a.astype(np.float32); H=a.shape[0]; y=(np.arange(H)+.5)/H; g=a@np.array([.3,.59,.11],np.float32); k=np.where(y>hz-.004,land,air).astype(np.float32); k=cv2.GaussianBlur(k[:,None],(1,9),2); return np.clip(g[...,None]+(a-g[...,None])*k[...,None],0,255).astype(np.uint8)
if __name__=="__main__":
    R=".tmp/musee/ref/"
    for k,mir in (("p_kopje_101",True),("p_savanna_102",False)): graft(Image.open(R+"p_cretaceous_22.png"),Image.open(R+k+".png"),.60,.61,mir).save(R+f"p_cretaceous_{120+mir}.png")
    graft(Image.open(R+"p_cretaceous_21.png"),Image.open(R+"p_savanna_101.png"),.55,.66).save(R+"p_cretaceous_122.png")
    # the river: a hut on the far bank goes behind reeds
    a=np.asarray(Image.open(R+"p_river_103.png").convert("RGB")).copy(); H,W=a.shape[:2]; y0,y1,x0,x1=int(.555*H),int(.622*H),int(.565*W),int(.79*W); q=a[y0:y1,int(.30*W):int(.30*W)+x1-x0]; w=np.zeros((y1-y0,x1-x0,1),np.float32); w[6:-6,30:-30]=1; w=cv2.GaussianBlur(w,(41,9),0)[...,None]; a[y0:y1,x0:x1]=(a[y0:y1,x0:x1]*(1-w)+q*w).astype(np.uint8); y0,y1,x0,x1=int(.53*H),int(.585*H),int(.89*W),int(.96*W); q=a[y0:y1,int(.69*W):int(.69*W)+x1-x0]; w=np.zeros((y1-y0,x1-x0,1),np.float32); w[10:-10,18:-18]=1; w=cv2.GaussianBlur(w,(31,15),0)[...,None]; a[y0:y1,x0:x1]=(a[y0:y1,x0:x1]*(1-w)+q*w).astype(np.uint8); Image.fromarray(a).save(R+"p_river_130.png")
    # clouds come down towards the horizon, where the camera looks: heights above the horizon (trees, start and end of the clouds)
    for i,o,hz,t,c0,c1 in (("savanna_102","savanna_140",.65,.085,.155,.315),("savanna_101","savanna_141",.645,.085,.13,.33),("kopje_101","kopje_141",.69,.10,.145,.34),("kopje_102","kopje_140",.68,.105,.14,.34),("river_130","river_140",.59,.095,.115,.29)):
        a=np.asarray(Image.open(R+f"p_{i}.png").convert("RGB")); a=field(a,hz) if "river" not in i else a; H,W=a.shape[:2]; g=t+(c0-t)*.35; e=g+(c1-c0)/1.4; h=hz-(np.arange(H)+.5)/H; src=np.where(h<t,h,np.interp(h,[t,g,e,hz],[t,c0,c1,hz])); my=((hz-src)*H-.5).astype(np.float32); print(o,"clouds",round(g*90),round(e*90),"degrees")
        Image.fromarray(cv2.remap(a,np.tile(np.arange(W,dtype=np.float32),(H,1)),np.tile(my[:,None],(1,W)),cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE)).save(R+f"p_{o}.png")
