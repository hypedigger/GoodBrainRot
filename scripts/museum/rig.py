"""Helpers to describe a skeleton on a generated mesh. python rig.py look id [grid] : reference views ; python rig.py make id"""
import numpy as np, sys, os, importlib, math
from scipy import ndimage as nd
sys.path.insert(0,".tmp/musee"); import meshio, bind
from PIL import Image
AS="app/src/main/assets/museum"
def rotmat(yaw=0,pitch=0,roll=0):
    a,b,c=[math.radians(t) for t in (yaw,pitch,roll)]; Y=np.array([[math.cos(a),0,math.sin(a)],[0,1,0],[-math.sin(a),0,math.cos(a)]]); X=np.array([[1,0,0],[0,math.cos(b),-math.sin(b)],[0,math.sin(b),math.cos(b)]]); Z=np.array([[math.cos(c),-math.sin(c),0],[math.sin(c),math.cos(c),0],[0,0,1]]); return Y@X@Z
def symmetric_yaw(m,lo=-40,hi=40):
    """yaw that makes the animal most symmetric left/right"""
    from scipy.spatial import cKDTree
    v=m["v"][::max(1,len(m["v"])//4000)]; best=(9,0)
    for stage,step in ((np.arange(lo,hi+.1,4),4),(None,1),(None,.25)):
        ys=stage if stage is not None else best[1]+np.arange(-4,5)*step
        for y in ys:
            p=v@rotmat(y).T; q=p.copy(); c=np.median(p[:,0]); 
            for dc in (-.02,-.01,0,.01,.02):
                r=p.copy(); r[:,0]=2*(c+dc)-r[:,0]; d=np.minimum(cKDTree(p).query(r)[0],.06).mean()
                if d<best[0]: best=(d,y,c+dc)
    return best
class Body:
    def __init__(s,cfg):
        s.cfg=cfg; m=meshio.load(cfg["glb"]); ph=cfg["glb"].replace(".glb","_ph.png")
        if cfg.get("photo",True) and os.path.exists(ph): m["col"]=np.asarray(Image.open(ph).convert("RGB")); s.pw=np.asarray(Image.open(ph.replace("_ph","_pw")).convert("L")).astype(np.float32)/255
        else: s.pw=None
        R=rotmat(cfg.get("yaw",0),cfg.get("pitch",0),cfg.get("roll",0)); m["v"]=m["v"]@R.T; m["n"]=m["n"]@R.T
        if cfg.get("sym",True): d,y,c=symmetric_yaw(m,*cfg.get("symrange",(-20,20))); print("symmetry",round(d,4),"yaw",y); R=rotmat(y); m["v"]=m["v"]@R.T; m["n"]=m["n"]@R.T; m["v"][:,0]-=0; s.c=(m["v"][:,0].max()+m["v"][:,0].min())/2
        v=m["v"]; k=cfg["real"]/(np.ptp(v[:,{"x":0,"y":1,"z":2}[cfg["axis"]]])); v*=k
        v[:,1]-=np.percentile(v[:,1],0.02) if cfg.get("ground",True) else (v[:,1].max()+v[:,1].min())/2
        v[:,0]-=np.median(v[:,0]) if "cx" not in cfg else cfg["cx"]; v[:,2]-=(v[:,2].max()+v[:,2].min())/2; v[:,0]-=cfg.get("dx",0)
        if cfg.get("fix"): cfg["fix"](m)
        s.m=m; s._vox=None
    def vox(s):
        if s._vox is None: s._vox=bind.voxels(s.m,220)
        return s._vox
    def cut(s,ax,val,near,grow=0):
        """centre of the slice piece nearest to `near` (3D point) on plane axis=val"""
        ins,o,h=s.vox(); i="xyz".index(ax); k=int(np.clip((val-o[i])/h,0,ins.shape[i]-1)); sl=np.take(ins,k,axis=i); sl=nd.binary_fill_holes(sl); lab,n=nd.label(sl); r=[a for a in range(3) if a!=i]; q=[(near[a]-o[a])/h-.5 for a in r]
        if n==0: return np.array(near,float)
        pts=np.argwhere(lab>0); d=((pts-q)**2).sum(1); l=lab[tuple(pts[d.argmin()])]; c=np.argwhere(lab==l).mean(0); p=np.zeros(3); p[i]=val; p[r[0]]=(c[0]+.5)*h+o[r[0]]; p[r[1]]=(c[1]+.5)*h+o[r[1]]; return p
    def near(s,p,k=1):
        from scipy.spatial import cKDTree
        d,i=cKDTree(s.m["v"]).query(p,k=k); return s.m["v"][i],s.m["n"][i]
    def ray(s,h,y,yaw=0,pitch=0):
        """front-most skin point seen at (h,y) from a camera turned by yaw (degrees, + = towards the animal's left) and pitch"""
        R=(rotmat(0,pitch)@rotmat(-yaw)); v=s.m["v"]@R.T; f=s.m["f"]; a,b_,c=v[f[:,0]],v[f[:,1]],v[f[:,2]]; d=(b_[:,0]-a[:,0])*(c[:,1]-a[:,1])-(c[:,0]-a[:,0])*(b_[:,1]-a[:,1]); d=np.where(abs(d)<1e-14,1e-14,d)
        w1=((h-a[:,0])*(c[:,1]-a[:,1])-(c[:,0]-a[:,0])*(y-a[:,1]))/d; w2=((b_[:,0]-a[:,0])*(y-a[:,1])-(h-a[:,0])*(b_[:,1]-a[:,1]))/d; ok=(w1>=0)&(w2>=0)&(w1+w2<=1); z=np.where(ok,a[:,2]+w1*(b_[:,2]-a[:,2])+w2*(c[:,2]-a[:,2]),-1e9); i=z.argmax()
        assert ok.any(),("nothing under",h,y); return np.array([h,y,z[i]])@R
def repose(b,names,par,piv,W,turns):
    """straighten the rest pose: turn joints (degrees yaw,pitch,roll), move the skin, its normals and the joints"""
    n=len(names); T=dict(turns); G=[None]*n
    for i in range(n):
        M=np.eye(4); 
        if names[i] in T: q=rotmat(*T[names[i]]); M[:3,:3]=q; M[:3,3]=piv[i]-q@piv[i]
        G[i]=M if par[i]<0 else G[par[i]]@M
    G=np.array(G); idx=np.argsort(-W,axis=1)[:,:4]; w=np.take_along_axis(W,idx,1); w/=w.sum(1,keepdims=True); A=(G[idx]*w[...,None,None]).sum(1); v=b.m["v"]; b.m["v"]=np.einsum("nij,nj->ni",A[:,:3,:3],v)+A[:,:3,3]; m=np.einsum("nij,nj->ni",A[:,:3,:3],b.m["n"]); b.m["n"]=m/np.linalg.norm(m,axis=1,keepdims=True)
    return [G[i][:3,:3]@piv[i]+G[i][:3,3] for i in range(n)],G
def face(kid,yaw,pitch,box,grid,out,cfg=None):
    b=Body(cfg or get(kid)["cfg"]); R=(rotmat(0,pitch)@rotmat(-yaw)); m=dict(b.m); m["v"]=m["v"]@R.T; m["n"]=m["n"]@R.T; meshio.ortho(m,"front",900,box=box,grid=grid)[0].save(out)
def look(kid,grid=None,views=("side","front","top","back")):
    cfg=get(kid)["cfg"]; b=Body(cfg); m=b.m; g=grid or cfg["real"]/12; ims=[meshio.ortho(m,v,900,grid=g)[0] for v in views]; W=max(i.width for i in ims); 
    for v,i in zip(views,ims): i.save(f".tmp/musee/look_{kid}_{v}.png")
    print(m["v"].min(0).round(2),m["v"].max(0).round(2),len(m["v"]),len(m["f"]),m["col"].shape); return b
import numba as nb
@nb.njit(cache=True)
def _pm(uv,f,A,S,out,hit):
    for t in range(f.shape[0]):
        a,b,c=f[t,0],f[t,1],f[t,2]; ax,ay,bx,by,cx,cy=uv[a,0]*S,(1-uv[a,1])*S,uv[b,0]*S,(1-uv[b,1])*S,uv[c,0]*S,(1-uv[c,1])*S
        d=(bx-ax)*(cy-ay)-(cx-ax)*(by-ay)
        if abs(d)<1e-12: continue
        for j in range(max(0,int(min(ay,by,cy))-1),min(S-1,int(max(ay,by,cy))+1)+1):
            for i in range(max(0,int(min(ax,bx,cx))-1),min(S-1,int(max(ax,bx,cx))+1)+1):
                px=i+.5;py=j+.5; w1=((px-ax)*(cy-ay)-(cx-ax)*(py-ay))/d; w2=((bx-ax)*(py-ay)-(px-ax)*(by-ay))/d; w0=1-w1-w2; m=min(w0,w1,w2)
                if m<-0.35 or m<=hit[j,i]-1e-9: continue
                hit[j,i]=min(m,0.0)
                for k in range(A.shape[1]): out[j,i,k]=w0*A[a,k]+w1*A[b,k]+w2*A[c,k]
def texmap(m,S):
    """position and normal of every texel"""
    A=np.concatenate([m["v"],m["n"]],1); out=np.zeros((S,S,6)); hit=np.full((S,S),-9.0); _pm(m["uv"],m["f"],A,S,out,hit); return out[...,:3],out[...,3:],hit>-9
def heal(m,col,bad,good,radius=.25,k=6):
    """repaint the texels `bad` with the colour of the nearest `good` ones (functions of position, normal)"""
    from scipy.spatial import cKDTree
    S=col.shape[0]; P,N,ok=texmap(m,S); B=ok&bad(P,N,col.astype(float)); G=ok&good(P,N,col.astype(float)); g=np.argwhere(G)[::3]; t=cKDTree(P[g[:,0],g[:,1]]); b=np.argwhere(B); d,i=t.query(P[b[:,0],b[:,1]],k=k); o=col.copy(); c=col[g[i][...,0],g[i][...,1]].astype(float); w=1/(d+1e-3); o[b[:,0],b[:,1]]=(c*w[...,None]).sum(1)/w.sum(1)[:,None]; print("healed",len(b)); return o
def max_edge(uv,f): t=uv[f]; return np.max([np.linalg.norm(t[:,i]-t[:,(i+1)%3],axis=1) for i in range(3)],axis=0)
def mirror(b,near=.03,where=None):
    """what the picture saw on one side is carried to the other side"""
    if b.pw is None: return
    from scipy.spatial import cKDTree
    col=b.m["col"]; S=col.shape[0]; f=b.m["f"]; e=max_edge(b.m["uv"],f); mm=dict(b.m); mm["f"]=f[e<.08]; print("stretched faces",int((e>=.08).sum())); P,N,ok=texmap(mm,S); w=b.pw; size=np.ptp(b.m["v"],axis=0).max(); src=np.argwhere(ok&(w>.55)); src=src[::2]; dst=np.argwhere(ok&(w<.75)&(np.ones((S,S),bool) if where is None else where(P)))
    q=P[dst[:,0],dst[:,1]]*np.array([-1,1,1]); t=cKDTree(P[src[:,0],src[:,1]]); d,i=t.query(q,k=3,workers=4,distance_upper_bound=near*size); hit=np.isfinite(d[:,0]); dst,d,i=dst[hit],d[hit],np.minimum(i[hit],len(src)-1); n0=N[dst[:,0],dst[:,1]]*np.array([-1,1,1]); n1=N[src[i[:,0],0],src[i[:,0],1]]; g=np.clip(((n0*n1).sum(1)/(np.linalg.norm(n0,axis=1)*np.linalg.norm(n1,axis=1)+1e-9)-.2)/.4,0,1)*np.clip(1.5-d[:,0]/(near*size)*1.5,0,1)
    k=1/(np.where(np.isfinite(d),d,9e9)+size*2e-4); c=(col[src[i][...,0],src[i][...,1]].astype(np.float32)*k[...,None]).sum(1)/k.sum(1)[:,None]; o=col.astype(np.float32); T=np.zeros((S,S),np.float32); C=o.copy(); T[dst[:,0],dst[:,1]]=g*(1-np.clip(w[dst[:,0],dst[:,1]]/.75,0,1)); C[dst[:,0],dst[:,1]]=c
    import cv2
    T=np.minimum(T,cv2.GaussianBlur(T,(0,0),3)*1.15); m=(T>.1).astype(np.float32)[...,None]; bl=lambda x:cv2.GaussianBlur(x*m,(0,0),30)/np.maximum(cv2.GaussianBlur(m,(0,0),30)[...,None],1e-3); o=o*(1-T[...,None])+C*T[...,None]; b.m["col"]=np.clip(o,0,255).astype(np.uint8); b.pw=np.maximum(w,T); print("mirrored",round(float(hit.mean()),2),"seen",round(float((b.pw[ok]>.5).mean()),2))
def get(kid): return importlib.import_module("rigs").RIGS[kid]()
def make(kid,tex=None):
    r=get(kid); b=Body(r["cfg"]); J=r["joints"](b); names=list(J); par=[names.index(J[n][0]) if J[n][0] else -1 for n in names]; piv=[np.array(J[n][1],float) for n in names]
    assert all(p<i for i,p in enumerate(par)),"parents first"
    segs={}; opt=r.get("opt",{})
    for i,n in enumerate(names):
        if n in opt.get("mute",[]): continue
        kids=[k for k in range(len(names)) if par[k]==i and names[k] not in opt.get("nolink",[])]
        ends=[piv[k] for k in kids] or [np.array(opt.get("tips",{}).get(n,piv[i]),float)]
        if n in opt.get("tips",{}): ends=[np.array(opt["tips"][n],float)]
        segs[n]=[(piv[i],e) for e in ends]
        if n in opt.get("segs",{}): segs[n]=[(np.array(a,float),np.array(c,float)) for a,c in opt["segs"][n]]
    W=bind.weights(b.m,names,segs,opt.get("power",3.0),opt.get("smooth",6),opt.get("tight",{}))
    if "weights" in r: W=r["weights"](b,names,W)
    eyes=r["eyes"](b) if "eyes" in r else []
    if r.get("mirror",True): mirror(b,r.get("near",.03))
    col=b.m["col"]
    if "paint" in r: col=r["paint"](b,col)
    a=bind.ao(b.m); v=b.m["v"]; ex=np.zeros((len(v),4)); ex[:,0]=a
    if "extra" in r: r["extra"](b,names,W,ex)
    if "repose" in opt:
        piv,G=repose(b,names,par,piv,W,opt["repose"]); hd=G[names.index("head")]; eyes=[(tuple(hd[:3,:3]@np.array(c)+hd[:3,3]),q,tuple(hd[:3,:3]@np.array(nn)),a_,tuple(hd[:3,:3]@np.array(u))) for c,q,nn,a_,u in eyes]
    z=r["cfg"].get("k",1.0); b.m["v"]=b.m["v"]*z; piv=[p*z for p in piv]; eyes=[(tuple(np.array(c)*z),q*z,n,a_,u) for c,q,n,a_,u in eyes]
    os.makedirs(AS,exist_ok=True); bind.write(f"{AS}/{kid}.mus",b.m,names,par,piv,W,ex,eyes,ex[:,1] if r.get("fur") else None)
    s=tex or r.get("tex",2048); Image.fromarray(col).resize((s,s),Image.LANCZOS).save(f"{AS}/{kid}_c.webp",quality=r.get("q",74),method=6)
    if r.get("nor",True) and b.m["nrm"] is not None: s2=r.get("ntex",1024); Image.fromarray(b.m["nrm"]).resize((s2,s2),Image.LANCZOS).save(f"{AS}/{kid}_n.webp",quality=70,method=6)
    dom=W.argmax(1); rng=np.random.RandomState(3); pal=rng.randint(60,255,(len(names),3)); 
    # weights picture: colours by bone
    tx=np.zeros((1,len(names),3),np.uint8); tx[0]=pal; mm=dict(b.m); mm["uv"]=np.stack([(dom+.5)/len(names),np.full(len(dom),.5)],1); 
    ims=[meshio.ortho(mm,vw,700,tex=tx)[0] for vw in ("side","front","right","back")]; w=sum(i.width for i in ims); S=Image.new("RGB",(w,max(i.height for i in ims)),"white"); x=0
    for i in ims: S.paste(i,(x,0)); x+=i.width
    S.save(f".tmp/musee/w_{kid}.png"); print({k:os.path.getsize(f"{AS}/{kid}{k}")//1024 for k in (".mus","_c.webp","_n.webp") if os.path.exists(f"{AS}/{kid}{k}")})
if __name__=="__main__":
    if sys.argv[1]=="look": look(sys.argv[2],float(sys.argv[3]) if len(sys.argv)>3 else None)
    else:
        for k in sys.argv[2:]: make(k)
