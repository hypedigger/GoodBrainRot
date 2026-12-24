"""slim.py: takes away the skin nobody can see. The generated skins are double shells; their inner side shows through when a leg stretches it."""
import numpy as np, numba as nb, struct, sys
from scipy.spatial import cKDTree
@nb.njit(cache=True)
def ids(sx,sy,sz,f,W,H,zb,out):
    for t in range(f.shape[0]):
        a,b,c=f[t,0],f[t,1],f[t,2]; d=(sx[b]-sx[a])*(sy[c]-sy[a])-(sx[c]-sx[a])*(sy[b]-sy[a])
        if abs(d)<1e-12: continue
        i0=max(0,int(np.floor(min(sx[a],sx[b],sx[c]))));i1=min(W-1,int(np.ceil(max(sx[a],sx[b],sx[c]))));j0=max(0,int(np.floor(min(sy[a],sy[b],sy[c]))));j1=min(H-1,int(np.ceil(max(sy[a],sy[b],sy[c]))))
        for j in range(j0,j1+1):
            for i in range(i0,i1+1):
                px=i+.5;py=j+.5; w1=((px-sx[a])*(sy[c]-sy[a])-(sx[c]-sx[a])*(py-sy[a]))/d; w2=((sx[b]-sx[a])*(py-sy[a])-(px-sx[a])*(sy[b]-sy[a]))/d
                if w1<0 or w2<0 or w1+w2>1: continue
                z=(1-w1-w2)*sz[a]+w1*sz[b]+w2*sz[c]
                if z>zb[j,i]: zb[j,i]=z; out[j,i]=t
def seen(v,f,n=260,S=1300):
    c=(v.max(0)+v.min(0))/2; R=np.linalg.norm(v-c,axis=1).max(); hit=np.zeros(len(f),int); k=np.arange(n)+.5; ph=np.arccos(1-2*k/n); th=np.pi*(1+5**.5)*k
    for p,t in zip(ph,th):
        d=np.array([np.cos(t)*np.sin(p),np.cos(p),np.sin(t)*np.sin(p)]); a=np.cross(d,[0,1,0.01]); a/=np.linalg.norm(a); b=np.cross(d,a); q=v-c
        zb=np.full((S,S),-1e18); o=np.full((S,S),-1,np.int64); ids((q@a/R+1)*S/2,(q@b/R+1)*S/2,q@d,f,S,S,zb,o); u,m=np.unique(o[o>=0],return_counts=True); hit[u]+=m
    return hit
def hidden(v,n,f,thick=.02):
    """faces never seen from outside whose back leans against a face that is seen"""
    s=np.ptp(v,axis=0).max(); hit=seen(v,f); vis=hit>1; cen=v[f].mean(1); fn=np.cross(v[f[:,1]]-v[f[:,0]],v[f[:,2]]-v[f[:,0]]); l=np.linalg.norm(fn,axis=1,keepdims=True); fn/=l+1e-15; nn=n[f].mean(1); sg=np.sign((fn*nn).sum(1)); sg[sg==0]=1; fn*=sg[:,None]
    T=cKDTree(cen[vis]); bad=np.zeros(len(f),bool); h=np.where(~vis)[0]; Q=fn[vis]; C=cen[vis]
    for i,q in zip(h,T.query_ball_point(cen[h],thick*s)):
        if not q: continue
        d=C[q]-cen[i]; back=-(d@fn[i]); side=np.linalg.norm(d+back[:,None]*fn[i],axis=1); op=Q[q]@fn[i]
        if ((op<-.3)&(back>-.001*s)&(side<np.maximum(.006*s,back))).any(): bad[i]=True
    return vis,bad
def read(b):
    from pack import unpack; b=unpack(b)
    h=struct.unpack_from("<iiiiii",b,0); p=24+24+h[5]*44
    for _ in range(h[4]): p+=1+b[p]+16
    V=np.frombuffer(b,np.uint8,h[1]*28,p).reshape(-1,28).copy(); w=h[1]>65535; F=np.frombuffer(b,"<u4" if w else "<u2",h[2],p+h[1]*28).astype(np.int64).reshape(-1,3); sc=np.frombuffer(b,"<f4",3,24); of=np.frombuffer(b,"<f4",3,36)
    pos=V[:,:6].copy().view("<i2")/32767*sc+of; nor=V[:,8:11].copy().view("i1")/127.; return h,b[24:p],V,F,pos.astype(float),nor.astype(float)
if __name__=="__main__":
    for k in sys.argv[1:]:
        h,_,V,F,P,N=read(open(f"app/src/main/assets/museum/{k}.mus","rb").read()); vis,bad=hidden(P,N,F); print(k,"v",len(V),"t",len(F),"seen",f"{vis.mean():.2f}","inner",f"{bad.mean():.2f}","unsure",f"{(~vis&~bad).mean():.2f}",flush=True)
