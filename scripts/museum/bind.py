"""mesh (glb) + rig (python dict) -> assets/museum/<id>.mus + webp. Voxel geodesic binding."""
import numpy as np, numba as nb, struct, sys, os, json
from scipy import ndimage as nd
from PIL import Image
sys.path.insert(0,".tmp/musee")
import meshio
@nb.njit(cache=True)
def solid(v,f,o,h,nx,ny,nz):
    """parity fill along x with several rays is fragile; count winding along z columns instead, majority of 3 axes done by caller"""
    cnt=np.zeros((nx,ny,nz+1),np.int32)
    for t in range(f.shape[0]):
        a=v[f[t,0]];b=v[f[t,1]];c=v[f[t,2]]
        ax=(a[0]-o[0])/h;ay=(a[1]-o[1])/h;bx=(b[0]-o[0])/h;by=(b[1]-o[1])/h;cx=(c[0]-o[0])/h;cy=(c[1]-o[1])/h
        d=(bx-ax)*(cy-ay)-(cx-ax)*(by-ay)
        if abs(d)<1e-14: continue
        for i in range(max(0,int(np.floor(min(ax,bx,cx)-.5))),min(nx-1,int(np.ceil(max(ax,bx,cx))))+1):
            for j in range(max(0,int(np.floor(min(ay,by,cy)-.5))),min(ny-1,int(np.ceil(max(ay,by,cy))))+1):
                px=i+.5+1e-5;py=j+.5+1.7e-5
                w1=((px-ax)*(cy-ay)-(cx-ax)*(py-ay))/d;w2=((bx-ax)*(py-ay)-(px-ax)*(by-ay))/d
                if w1<0 or w2<0 or w1+w2>1: continue
                z=a[2]+w1*(b[2]-a[2])+w2*(c[2]-a[2]); k=int(np.ceil((z-o[2])/h-.5)); k=min(max(k,0),nz)
                cnt[i,j,k]+=1 if d>0 else -1
    out=np.zeros((nx,ny,nz),np.bool_)
    for i in range(nx):
        for j in range(ny):
            s=0
            for k in range(nz):
                s+=cnt[i,j,k]
                if s!=0: out[i,j,k]=True
    return out
@nb.njit(cache=True)
def geo(ins,seeds,sd,maxd):
    """bucket-queue dijkstra on 26-neighbours (unit = voxel)"""
    nx,ny,nz=ins.shape; D=np.full((nx,ny,nz),1e9,np.float32); B=int(maxd*4)+8
    head=np.full(B,-1,np.int64); cap=4000000; nxt=np.empty(cap,np.int64); idx=np.empty(cap,np.int64); n=0
    for s in range(seeds.shape[0]):
        i,j,k=seeds[s]
        if sd[s]<D[i,j,k]:
            D[i,j,k]=sd[s]; b=min(B-1,int(sd[s]*4)); idx[n]=(i*ny+j)*nz+k; nxt[n]=head[b]; head[b]=n; n+=1
    for b in range(B):
        while head[b]>=0:
            e=head[b]; head[b]=nxt[e]; q=idx[e]; k=q%nz; r=q//nz; j=r%ny; i=r//ny; d=D[i,j,k]
            if int(d*4)<b: continue
            for a in range(-1,2):
                for c in range(-1,2):
                    for g in range(-1,2):
                        if a==0 and c==0 and g==0: continue
                        x=i+a;y=j+c;z=k+g
                        if x<0 or y<0 or z<0 or x>=nx or y>=ny or z>=nz or not ins[x,y,z]: continue
                        dd=d+np.sqrt(float(a*a+c*c+g*g))
                        if dd<D[x,y,z] and n<cap:
                            D[x,y,z]=dd; bb=min(B-1,int(dd*4)); idx[n]=q+(a*ny+c)*nz+g; nxt[n]=head[bb]; head[bb]=n; n+=1
    return D
def voxels(m,res=190):
    v=m["v"]; lo=v.min(0); hi=v.max(0); h=(hi-lo).max()/res; o=lo-3*h; dims=np.ceil((hi-lo)/h).astype(int)+6
    f=m["f"]; A=solid(v,f,o,h,*dims)
    B=solid(v[:,[1,2,0]],f,o[[1,2,0]],h,dims[1],dims[2],dims[0]).transpose(2,0,1); C=solid(v[:,[2,0,1]],f,o[[2,0,1]],h,dims[2],dims[0],dims[1]).transpose(1,2,0)
    ins=(A.astype(int)+B+C)>=2
    # the skin itself (thin ears, fins) always counts
    p=np.floor((sample(v,f,h*.6)-o)/h).astype(int); ins[p[:,0],p[:,1],p[:,2]]=True
    return ins,o,h
def sample(v,f,h):
    a,b,c=v[f[:,0]],v[f[:,1]],v[f[:,2]]; L=np.maximum(np.linalg.norm(b-a,axis=1),np.maximum(np.linalg.norm(c-a,axis=1),np.linalg.norm(c-b,axis=1))); n=np.clip(np.ceil(L/h).astype(int),1,60); out=[]
    for k in np.unique(n):
        s=n==k; i,j=np.meshgrid(np.arange(k+1),np.arange(k+1),indexing="ij"); q=(i+j)<=k; u=i[q]/k; w=j[q]/k
        out.append((a[s][:,None]*(1-u-w)[None,:,None]+b[s][:,None]*u[None,:,None]+c[s][:,None]*w[None,:,None]).reshape(-1,3))
    return np.concatenate(out)
def weights(m,bones,segs,power=3.0,smooth=6,tight={}):
    """bones: names; segs: {bone: [(p,q),...]} in metres"""
    ins,o,h=voxels(m); dims=np.array(ins.shape); v=m["v"]; vi=np.clip(np.floor((v-m["n"]*h*.6-o)/h).astype(int),0,dims-1)
    ok=ins[vi[:,0],vi[:,1],vi[:,2]]; vi2=np.clip(np.floor((v-o)/h).astype(int),0,dims-1); vi[~ok]=vi2[~ok]
    W=np.zeros((len(v),len(bones))); pts=np.argwhere(ins); from scipy.spatial import cKDTree; tree=cKDTree(pts)
    for b,name in enumerate(bones):
        if name not in segs: continue
        s=[]
        for p,q in segs[name]:
            n=max(2,int(np.linalg.norm(np.subtract(q,p))/h*1.5)); s.append(np.array(p)[None]*(1-np.linspace(0,1,n))[:,None]+np.array(q)[None]*np.linspace(0,1,n)[:,None])
        s=(np.concatenate(s)-o)/h-.5; d,i=tree.query(s); D=geo(ins,pts[i].astype(np.int64),d.astype(np.float32)*1.0,float(dims.max())*1.6)
        g=D[vi[:,0],vi[:,1],vi[:,2]]; W[:,b]=np.where(g<1e8,1.0/(np.maximum(g,0.7)**(power*tight.get(name,1.0))+1e-6)*tight.get(name+"_k",1.0),0)
    lost=W.sum(1)<=0
    if lost.any(): W[lost,0]=1
    W/=W.sum(1,keepdims=True)
    # smooth on the mesh (welded)
    key=np.round(v/ (h*.05)).astype(np.int64); _,inv=np.unique(key,axis=0,return_inverse=True); inv=inv.ravel(); n=inv.max()+1; X=np.zeros((n,W.shape[1])); c=np.bincount(inv,minlength=n)[:,None]; np.add.at(X,inv,W); X/=c
    from scipy.sparse import coo_matrix
    f=inv[m["f"]]; e=np.concatenate([f[:,[0,1]],f[:,[1,2]],f[:,[2,0]]]); e=np.concatenate([e,e[:,::-1]]); A=coo_matrix((np.ones(len(e)),(e[:,0],e[:,1])),shape=(n,n)).tocsr(); A.data[:]=1; dg=np.maximum(np.asarray(A.sum(1)).ravel(),1)
    for _ in range(smooth): X=.4*X+.6*(A@X)/dg[:,None]
    return X[inv]
@nb.njit(cache=True,parallel=True)
def occlude(p,n,ins,o,h,dirs,R):
    out=np.zeros(p.shape[0],np.float32); nx,ny,nz=ins.shape
    for i in nb.prange(p.shape[0]):
        s=0.0;t=0.0
        for k in range(dirs.shape[0]):
            c=dirs[k,0]*n[i,0]+dirs[k,1]*n[i,1]+dirs[k,2]*n[i,2]
            if c<=0.05: continue
            t+=c; hit=False
            for q in range(3,R):
                x=int((p[i,0]+dirs[k,0]*h*q+n[i,0]*h*1.5-o[0])/h);y=int((p[i,1]+dirs[k,1]*h*q+n[i,1]*h*1.5-o[1])/h);z=int((p[i,2]+dirs[k,2]*h*q+n[i,2]*h*1.5-o[2])/h)
                if x<0 or y<0 or z<0 or x>=nx or y>=ny or z>=nz: break
                if ins[x,y,z]: hit=True; break
            if not hit: s+=c
        out[i]=s/max(t,1e-6)
    return out
def ao(m,R=60):
    ins,o,h=voxels(m,150); k=np.arange(160)+.5; ph=np.arccos(1-2*k/160); th=np.pi*(1+5**.5)*k; d=np.stack([np.cos(th)*np.sin(ph),np.cos(ph),np.sin(th)*np.sin(ph)],1)
    a=occlude(m["v"],m["n"],ins,o,h,d,R); return np.clip(a*1.12,0,1)
def write(path,m,names,parents,pivots,W,extra,eyes,furry=None):
    v,n,uv,f=m["v"],m["n"],m["uv"],m["f"]; lo,hi=v.min(0),v.max(0); sc=(hi-lo)/2+1e-6; of=(hi+lo)/2
    W=np.pad(W,((0,0),(0,max(0,4-W.shape[1]))))
    idx=np.argsort(-W,axis=1)[:,:4]; w=np.take_along_axis(W,idx,1); w/=w.sum(1,keepdims=True); wq=np.round(w*255).astype(int); wq[:,0]+=255-wq.sum(1)
    nfur=0
    if furry is not None: t=furry[f].max(1)>0; f=np.concatenate([f[t],f[~t]]); nfur=int(t.sum())*3
    rec=np.zeros(len(v),dtype=[("p","<i2",3),("x","<i2"),("n","i1",4),("uv","<u2",2),("b","u1",4),("w","u1",4),("e","u1",4)])
    rec["p"]=np.round((v-of)/sc*32767); nn=n/np.maximum(np.linalg.norm(n,axis=1,keepdims=True),1e-9); rec["n"][:,:3]=np.round(nn*127); rec["uv"]=np.round(np.clip(np.stack([uv[:,0],1-uv[:,1]],1),0,1)*65535); rec["b"]=idx; rec["w"]=np.clip(wq,0,255); rec["e"]=np.round(np.clip(extra,0,1)*255)
    b=struct.pack("<iiiiii",0x3153554D,len(v),f.size,nfur,len(names),len(eyes))+struct.pack("<6f",*sc,*of)
    for c,r,nr,asp,up in eyes: b+=struct.pack("<11f",*c,r,*nr,asp,*up)
    for k,nm in enumerate(names): b+=bytes([len(nm)])+nm.encode()+struct.pack("<i3f",parents[k],*pivots[k])
    b+=rec.tobytes()+(f.astype("<u4") if len(v)>65535 else f.astype("<u2")).tobytes()
    from pack import pack; b=pack(b); open(path,"wb").write(b); print(path,len(v),"v",f.shape[0],"t",len(b)//1024,"KB")
