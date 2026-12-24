"""photo.py: paints the fine detail of the reference picture back on the generated skin.
camera found by silhouette, then by likeness; then an optical flow puts every feature in place. python photo.py mesh out.jpg (test)"""
import numpy as np, cv2, sys, numba as nb; from PIL import Image; from scipy.optimize import minimize
sys.path.insert(0,".tmp/musee"); import meshio, rig
M=".tmp/musee/mesh/"; R=".tmp/musee/ref/"
@nb.njit(cache=True)
def draw(sx,sy,sz,uv,f,tex,W,H,out,zb,fid):
    th,tw=tex.shape[0],tex.shape[1]
    for t in range(f.shape[0]):
        a,b,c=f[t,0],f[t,1],f[t,2]; d=(sx[b]-sx[a])*(sy[c]-sy[a])-(sx[c]-sx[a])*(sy[b]-sy[a])
        if abs(d)<1e-9: continue
        for j in range(max(0,int(min(sy[a],sy[b],sy[c]))),min(H-1,int(max(sy[a],sy[b],sy[c]))+1)+1):
            for i in range(max(0,int(min(sx[a],sx[b],sx[c]))),min(W-1,int(max(sx[a],sx[b],sx[c]))+1)+1):
                px=i+.5;py=j+.5; w1=((px-sx[a])*(sy[c]-sy[a])-(sx[c]-sx[a])*(py-sy[a]))/d; w2=((sx[b]-sx[a])*(py-sy[a])-(px-sx[a])*(sy[b]-sy[a]))/d; w0=1-w1-w2
                if w0<0 or w1<0 or w2<0: continue
                z=w0*sz[a]+w1*sz[b]+w2*sz[c]
                if z>=zb[j,i]: continue
                zb[j,i]=z; fid[j,i]=t; u=w0*uv[a,0]+w1*uv[b,0]+w2*uv[c,0]; v=w0*uv[a,1]+w1*uv[b,1]+w2*uv[c,1]
                x=min(tw-1,max(0,int(u*tw))); y=min(th-1,max(0,int((1-v)*th)))
                for k in range(3): out[j,i,k]=tex[y,x,k]
def cam(p,v,S):
    """yaw, pitch, distance, shift x y, size -> picture coordinates and depth"""
    q=v@(rig.rotmat(0,p[1])@rig.rotmat(-p[0])).T; z=p[2]-q[:,2]; f=p[5]*p[2]; return (q[:,0]*f/z+p[3]+.5)*S,(.5-(q[:,1]*f/z+p[4]))*S,z
def shot(p,m,S,tex): 
    x,y,z=cam(p,m["v"],S); o=np.zeros((S,S,3)); zb=np.full((S,S),1e9); fi=np.full((S,S),-1,np.int64); draw(x,y,z,m["uv"],m["f"],tex,S,S,o,zb,fi); return o,zb,fi
def fit(m,ph,al,yaws=range(-80,81,10)):
    v=m["v"]; sm=dict(m); T=cv2.resize(m["col"],(512,512),interpolation=cv2.INTER_AREA).astype(float)
    def cost(p,S,like=False):
        o,zb,fi=shot(p,m,S,T); a=cv2.resize(al,(S,S),interpolation=cv2.INTER_AREA)>.5; s=fi>=0; iou=(a&s).sum()/max(1,(a|s).sum())
        if not like: return -iou
        g=lambda x:cv2.GaussianBlur(x.mean(2).astype(np.float32),(0,0),1.2); A=g(cv2.resize(ph,(S,S),interpolation=cv2.INTER_AREA)); B=g(o); k=a&s; A=A[k]-A[k].mean(); B=B[k]-B[k].mean(); return -iou-.6*(A*B).sum()/np.sqrt((A*A).sum()*(B*B).sum()+1e-9)
    c=(v.max(0)+v.min(0))/2; m["v"]=v-c; r=np.linalg.norm(m["v"],axis=1).max(); best=[]
    for y in yaws:
        p=np.array([y,8,r*3.2,0,0,.45/r]); x,yy,z=cam(p,m["v"],1); w=max(np.ptp(x),np.ptp(yy)); p[5]*=.909/w; x,yy,z=cam(p,m["v"],1); p[3]=.5-(x.max()+x.min())/2; p[4]=(yy.max()+yy.min())/2-.5; best.append((cost(p,128,True),y,p))
    best.sort(key=lambda t:t[0]); print([(round(a,2),b) for a,b,_ in best[:4]],flush=True); out=None
    for _,_,p in best[:3]:
        sc=np.array([6,5,r*.8,.02,.02,.02/r*.5]); sp=np.vstack([np.zeros(6),np.eye(6)]); q=minimize(lambda d:cost(p+d*sc,160,True),np.zeros(6),method="Nelder-Mead",options=dict(initial_simplex=sp,maxiter=260,xatol=.01,fatol=1e-4)); p2=p+q.x*sc
        q=minimize(lambda d:cost(p2+d*sc*.2,320,True),np.zeros(6),method="Nelder-Mead",options=dict(initial_simplex=sp,maxiter=160)); p3=p2+q.x*sc*.2
        if out is None or q.fun<out[0]: out=(q.fun,p3)
    print("camera",np.round(out[1],3),"score",round(out[0],3),flush=True); return out[1],c
def apply(m,name,S=2048,yaw=None):
    """m: a mesh as loaded, before any turn. returns the new colour picture and the weight picture"""
    ph=np.asarray(Image.open(f"{R}_{name}.png").convert("RGB")).astype(np.float32); al=np.asarray(Image.open(f"{R}_{name}_a.png").convert("L")).astype(np.float32)/255
    m=dict(m); p,c=fit(m,ph,al) if yaw is None else fit(m,ph,al,(yaw-10,yaw,yaw+10)); N=1024; o,zb,fi=shot(p,m,N,m["col"].astype(float)); s=fi>=0; a=(al>.9)&s
    # colours of both made alike for the flow
    g=lambda x,k:(lambda y:np.clip((y-cv2.GaussianBlur(y*k,(0,0),25)/np.maximum(cv2.GaussianBlur(k,(0,0),25),1e-3))*2.2+128,0,255)*k+128*(1-k))(x.mean(2).astype(np.float32)); k=a.astype(np.float32); A=g(o,k).astype(np.uint8); B=g(ph,k).astype(np.uint8)
    d=cv2.DISOpticalFlow_create(cv2.DISOPTICAL_FLOW_PRESET_MEDIUM); d.setVariationalRefinementAlpha(40.); d.setFinestScale(2); fl=cv2.GaussianBlur(d.calc(A,B,None),(0,0),5); print("shift px",np.percentile(np.linalg.norm(fl[a],axis=1),[50,90]).round(1)); lim=np.minimum(1,14/np.maximum(np.linalg.norm(fl,axis=2),1e-3))[...,None]; fl=fl*lim
    Y,X=np.mgrid[0:N,0:N].astype(np.float32); W=cv2.remap(ph,X+fl[...,0],Y+fl[...,1],cv2.INTER_CUBIC); WA=cv2.remap(al,X+fl[...,0],Y+fl[...,1],cv2.INTER_LINEAR)
    # back to the skin
    P,Nn,ok=rig.texmap(m,S); P=P.astype(np.float64); x,y,z=cam(p,P.reshape(-1,3),N); x=x.reshape(S,S).astype(np.float32); y=y.reshape(S,S).astype(np.float32); z=z.reshape(S,S)
    zz=cv2.remap(np.where(zb<1e8,zb,99).astype(np.float32),x-.5,y-.5,cv2.INTER_NEAREST); r=np.linalg.norm(m["v"],axis=1).max(); Ro=rig.rotmat(0,p[1])@rig.rotmat(-p[0]); n=Nn@Ro.T; eye=np.stack([x/N-.5,-(y/N-.5),np.full_like(x,0)],-1); dirv=P@Ro.T; dirv=np.array([0,0,p[2]])-dirv; dirv/=np.linalg.norm(dirv,axis=2,keepdims=True); f=(n*dirv).sum(2)
    edge=cv2.erode((WA>.95).astype(np.uint8),np.ones((9,9),np.uint8)).astype(np.float32); w=np.clip((f-.30)/.35,0,1)*(z<zz+r*.012)*cv2.remap(edge,x-.5,y-.5,cv2.INTER_LINEAR)*ok; w=cv2.GaussianBlur(w.astype(np.float32),(0,0),3)*(w>0)
    C=cv2.remap(W,x-.5,y-.5,cv2.INTER_CUBIC); col=cv2.resize(m["col"],(S,S),interpolation=cv2.INTER_CUBIC).astype(np.float32)
    # detail and hue from the picture, broad light from both so that no edge shows
    b=lambda q,kk:cv2.GaussianBlur(q*kk[...,None],(0,0),40)/np.maximum(cv2.GaussianBlur(kk,(0,0),40),1e-3)[...,None]; kk=(w>.05).astype(np.float32); C=np.clip(C*np.clip((b(col,kk)*.5+b(C,kk)*.5)/np.maximum(b(C,kk),3),.6,1.6),0,255)
    return np.clip(col*(1-w[...,None])+C*w[...,None],0,255).astype(np.uint8),w,(p,c,o,W)
def bake(k,yaw=None):
    m=meshio.load(f"{M}{k}.glb"); col,w,(p,c,o,W)=apply(m,k,yaw=yaw); Image.fromarray(col).save(f"{M}{k}_ph.png"); Image.fromarray((w.clip(0,1)*255).astype(np.uint8)).save(f"{M}{k}_pw.png")
    m2=dict(m); m2["v"]=m["v"]-c; a,_,_=shot(p,m2,1024,m["col"].astype(float)); b,_,_=shot(p,m2,1024,col.astype(float)); q=p.copy(); q[0]+=30*(-1 if p[0]>0 else 1); e,_,_=shot(q,m2,1024,col.astype(float)); ph=np.asarray(Image.open(f"{R}_{k}.png").convert("RGB"))
    Image.fromarray(np.clip(np.hstack([a,b,ph,e]),0,255).astype(np.uint8)).save(f".tmp/musee/ph_{k}.jpg",quality=92)
if __name__=="__main__":
    for a in sys.argv[1:]: k,_,y=a.partition(":"); print(k); bake(k,float(y) if y else None)
