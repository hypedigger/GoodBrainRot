import numpy as np, numba as nb, trimesh, io
from PIL import Image, ImageDraw
def load(path):
    s=trimesh.load(path,process=False); g=list(s.geometry.values())[0] if hasattr(s,"geometry") else s
    M=np.eye(4)
    if hasattr(s,"graph"):
        try: M=s.graph.get(list(s.graph.nodes_geometry)[0])[0]
        except Exception: pass
    v=np.asarray(g.vertices)@M[:3,:3].T+M[:3,3]; f=np.asarray(g.faces); uv=np.asarray(g.visual.uv); m=g.visual.material
    n=np.asarray(g.vertex_normals)@M[:3,:3].T
    def im(x): return None if x is None else np.asarray(x.convert("RGB"))
    return dict(v=v.astype(np.float64),n=n.astype(np.float64),f=f.astype(np.int64),uv=uv.astype(np.float64),col=im(m.baseColorTexture),nrm=im(getattr(m,"normalTexture",None)),orm=im(getattr(m,"metallicRoughnessTexture",None)))
@nb.njit(cache=True)
def raster(sx,sy,sz,uv,n,f,tex,W,H,out,zb,L):
    th,tw=tex.shape[0],tex.shape[1]
    for t in range(f.shape[0]):
        a,b,c=f[t,0],f[t,1],f[t,2]
        x0=min(sx[a],sx[b],sx[c]);x1=max(sx[a],sx[b],sx[c]);y0=min(sy[a],sy[b],sy[c]);y1=max(sy[a],sy[b],sy[c])
        i0=max(0,int(np.floor(x0)));i1=min(W-1,int(np.ceil(x1)));j0=max(0,int(np.floor(y0)));j1=min(H-1,int(np.ceil(y1)))
        d=(sx[b]-sx[a])*(sy[c]-sy[a])-(sx[c]-sx[a])*(sy[b]-sy[a])
        if abs(d)<1e-12: continue
        for j in range(j0,j1+1):
            for i in range(i0,i1+1):
                px=i+.5;py=j+.5
                w1=((px-sx[a])*(sy[c]-sy[a])-(sx[c]-sx[a])*(py-sy[a]))/d; w2=((sx[b]-sx[a])*(py-sy[a])-(px-sx[a])*(sy[b]-sy[a]))/d; w0=1-w1-w2
                if w0<-1e-6 or w1<-1e-6 or w2<-1e-6: continue
                z=w0*sz[a]+w1*sz[b]+w2*sz[c]
                if z<=zb[j,i]: continue
                zb[j,i]=z
                u=w0*uv[a,0]+w1*uv[b,0]+w2*uv[c,0]; vv=w0*uv[a,1]+w1*uv[b,1]+w2*uv[c,1]
                tx=min(tw-1,max(0,int(u*tw))); ty=min(th-1,max(0,int((1-vv)*th)))
                nx=w0*n[a,0]+w1*n[b,0]+w2*n[c,0]; ny=w0*n[a,1]+w1*n[b,1]+w2*n[c,1]; nz=w0*n[a,2]+w1*n[b,2]+w2*n[c,2]
                l=np.sqrt(nx*nx+ny*ny+nz*nz)+1e-9; s=0.45+0.75*max(0.0,(nx*L[0]+ny*L[1]+nz*L[2])/l)
                for k in range(3): out[j,i,k]=min(255.0,tex[ty,tx,k]*s)
def ortho(m,view,size=900,box=None,tex=None,grid=None,vc=None):
    """view: side (from +X), front (from +Z), top, back, right"""
    v=m["v"]; ax={"side":(2,1,0,-1,1),"right":(2,1,0,1,-1),"front":(0,1,2,1,1),"back":(0,1,2,-1,-1),"top":(0,2,1,1,1),"below":(0,2,1,1,-1)}[view]
    h=v[:,ax[0]]*ax[3]; y=v[:,ax[1]]*(1 if view not in("top",) else -1); d=v[:,ax[2]]*ax[4]
    if view=="side": h=v[:,2]; 
    if view=="right": h=-v[:,2]
    lo=np.array([h.min(),y.min()]); hi=np.array([h.max(),y.max()]) 
    if box is not None: lo=np.array(box[:2],float); hi=np.array(box[2:],float)
    pad=0.03*(hi-lo).max() if box is None else 0; lo=lo-pad; hi=hi+pad; k=size/(hi-lo).max(); W,H=int((hi-lo)[0]*k),int((hi-lo)[1]*k)
    if view=="side": d=v[:,0]
    if view=="right": d=-v[:,0]
    sx=(h-lo[0])*k; sy=(hi[1]-y)*k
    out=np.full((H,W,3),235.0); zb=np.full((H,W),-1e18)
    T=m["col"] if tex is None else tex
    L={"side":(.8,.6,.1),"right":(-.8,.6,.1),"front":(.2,.6,.8),"back":(.2,.6,-.8),"top":(.2,.95,.2),"below":(.2,-.95,.2)}[view]; L=np.array(L)/np.linalg.norm(L)
    raster(sx,sy,d,m["uv"],m["n"],m["f"],T.astype(np.float64),W,H,out,zb,L)
    im=Image.fromarray(out.astype(np.uint8)); dr=ImageDraw.Draw(im)
    if grid:
        g=np.ceil(lo[0]/grid)*grid
        while g<hi[0]: x=(g-lo[0])*k; dr.line([(x,0),(x,H)],fill=(255,0,0) if abs(g)<1e-6 else (120,160,255)); dr.text((x+2,1),f"{(-g if view in('right','back') else g):.2f}",fill=(0,0,0)); g+=grid
        g=np.ceil(lo[1]/grid)*grid
        while g<hi[1]: yy=(hi[1]-g)*k; dr.line([(0,yy),(W,yy)],fill=(255,0,0) if abs(g)<1e-6 else (120,160,255)); dr.text((2,yy+1),f"{(-g if view=='top' else g):.2f}",fill=(0,0,0)); g+=grid
    im.proj=lambda p:None
    return im,(lo,hi,k)
