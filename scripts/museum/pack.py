"""pack.py: MUS1 (plain, 28 bytes a point) <-> MUS2 (the same thing written so that the APK's own compression works well)
MUS2: same header and bones, then one stream per value: difference with the previous point, zigzag, low bytes then high bytes; triangles: distance to the newest point."""
import numpy as np, struct, sys, os, zlib
A="app/src/main/assets/museum"
COMP=[(0,2),(2,2),(4,2),(8,1),(9,1),(10,1),(12,2),(14,2),(16,1),(17,1),(18,1),(19,1),(20,1),(21,1),(22,1),(23,1),(24,1),(25,1),(26,1),(27,1)]
def head(b):
    h=struct.unpack_from("<iiiiii",b,0); p=48+h[5]*44
    for _ in range(h[4]): p+=1+b[p]+16
    return h,p
def walk(F):
    """triangles in the order of a walk over the skin: neighbours follow each other"""
    n=len(F); e={}
    for t,(a,b,c) in enumerate(F.tolist()):
        for x,y in ((a,b),(b,c),(c,a)): e.setdefault((x,y) if x<y else (y,x),[]).append(t)
    L=F.tolist(); done=[False]*n; o=[]
    for s in range(n):
        if done[s]: continue
        done[s]=True; st=[s]
        while st:
            t=st.pop(); o.append(t); a,b,c=L[t]
            for x,y in ((a,b),(b,c),(c,a)):
                for q in e[(x,y) if x<y else (y,x)]:
                    if not done[q]: done[q]=True; st.append(q)
    return F[o]
def pack(b):
    h,p=head(b); assert h[0]==0x3153554D; nv,ni,nf=h[1],h[2],h[3]; V=np.frombuffer(b,np.uint8,nv*28,p).reshape(-1,28).copy(); F=np.frombuffer(b,"<u4" if nv>65535 else "<u2",ni,p+nv*28).astype(np.int64).reshape(-1,3)
    F=np.concatenate([walk(F[:nf//3]),walk(F[nf//3:])]) if nf else walk(F)
    u,i=np.unique(F.ravel(),return_index=True); order=u[np.argsort(i)]; new=np.full(nv,-1); new[order]=np.arange(len(order)); V=V[order]; F=new[F]; nv=len(order)
    P=V[:,0:6].copy().view("<i2"); P[:]=np.clip(np.round(P/4.)*4,-32764,32764); V[:,0:6]=P.view(np.uint8); U=V[:,12:16].copy().view("<u2"); U[:]=np.minimum(np.round(U/4.)*4,65532); V[:,12:16]=U.view(np.uint8)
    N=V[:,8:11].copy().view("i1").astype(int); N=np.clip(np.round(N/2.)*2,-126,126).astype("i1"); V[:,8:11]=N.view(np.uint8); X=V[:,24:28].astype(int); V[:,24:28]=np.where(X>=252,255,np.round(X/4.)*4).astype(np.uint8)
    # weights: in steps of 4, the sum stays 255 ; a bone with no weight is written as the first one
    W=V[:,20:24].astype(int); W=np.round(W/4.).astype(int)*4; W[:,1:]=np.minimum(W[:,1:],252); W[:,0]=255-W[:,1:].sum(1); assert W[:,0].min()>=0; V[:,20:24]=W; B=V[:,16:20]; Z=W==0; B[Z]=np.repeat(B[:,:1],4,1)[Z]
    out=[struct.pack("<iiiiii",0x3253554D,nv,ni,nf,h[4],h[5]),b[24:p]]
    for o,s in COMP:
        if s==2: x=V[:,o:o+2].copy().view("<i2" if o<6 else "<u2")[:,0].astype(np.int64)>>2; d=np.diff(x,prepend=0); d=((d+8192)&16383)-8192; z=np.where(d>=0,2*d,-2*d-1).astype("<u2"); out+=[(z&255).astype(np.uint8).tobytes(),(z>>8).astype(np.uint8).tobytes()]
        else: x=V[:,o].astype(np.int64); d=((np.diff(x,prepend=0)+128)&255)-128; out.append(np.where(d>=0,2*d,-2*d-1).astype(np.uint8).tobytes())
    f=F.ravel(); top=np.maximum.accumulate(np.concatenate([[-1],f[:-1]]))+1; g=(top-f).astype("<u4"); assert g.min()>=0
    out+=[((g>>(8*k))&255).astype(np.uint8).tobytes() for k in range(3)]
    return b"".join(out)
def unpack(b):
    h,p=head(b)
    if h[0]==0x3153554D: return b
    nv,ni=h[1],h[2]; V=np.zeros((nv,28),np.uint8); q=p; un=lambda z:np.where(z&1,-(z+1)//2,z//2)
    for o,s in COMP:
        z=np.frombuffer(b,np.uint8,nv,q).astype(np.int64); q+=nv
        if s==2: z=z|(np.frombuffer(b,np.uint8,nv,q).astype(np.int64)<<8); q+=nv
        x=np.cumsum(un(z)); 
        if s==2: V[:,o:o+2]=((x*4)&65535).astype("<u2").reshape(-1,1).view(np.uint8)
        else: V[:,o]=(x&255).astype(np.uint8)
    g=sum(np.frombuffer(b,np.uint8,ni,q+ni*k).astype(np.int64)<<(8*k) for k in range(3)); f=[]; top=0
    for d in g.tolist(): i=top-d; f.append(i); top=max(top,i+1)
    return struct.pack("<i",0x3153554D)+b[4:p]+V.tobytes()+np.array(f,"<u4" if nv>65535 else "<u2").tobytes()
def check(b,r):
    h,p=head(b); g,_=head(r); v=lambda x,h: np.frombuffer(x,np.uint8,h[1]*28,p).reshape(-1,28)[:,:6].copy().view("<i2").astype(int)
    i=lambda x,h: np.frombuffer(x,"<u4" if h[1]>65535 else "<u2",h[2],p+h[1]*28).astype(int)
    a=np.sort(v(b,h)[i(b,h)].reshape(-1,3,3).sum(1),0); c=np.sort(v(r,g)[i(r,g)].reshape(-1,3,3).sum(1),0); assert abs(a-c).max()<20,abs(a-c).max()
if __name__=="__main__":
    t0=t1=t2=0
    for n in sorted(os.listdir(A)):
        if not n.endswith(".mus"): continue
        if sys.argv[1:] and sys.argv[1]!="write" and n[:-4] not in sys.argv[1:]: continue
        b=open(f"{A}/{n}","rb").read()
        if b[:4]==b"MUS2": continue
        c=pack(b); r=unpack(c); check(b,r)
        z0,z1=len(zlib.compress(b,9)),len(zlib.compress(c,9)); t0+=len(b); t1+=z0; t2+=z1; print(n,len(b)//1024,z0//1024,z1//1024,flush=True)
        if "write" in sys.argv: open(f"{A}/{n}","wb").write(c)
    print("total KB",t0//1024,t1//1024,t2//1024)
