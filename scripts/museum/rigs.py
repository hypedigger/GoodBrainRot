import numpy as np
import rig as R
RIGS={}
def rig(f): RIGS[f.__name__]=f; return f
def snap(b,p,ax="y",y=None):
    q=np.array(p,float); c=b.cut(ax,q["xyz".index(ax)],q); return c
def leg(b,J,n,par,pts,free=(0,),r=0.0):
    """4 joints; those not in `free` are moved to the centre of the limb at that height; the last is on the ground"""
    o=[]
    for i,p in enumerate(pts):
        p=np.array(p,float)
        if i==len(pts)-1: c=b.cut("y",max(p[1],b.cfg["real"]*.008),p); c[1]=0; p=c
        elif i not in free: p=b.cut("y",p[1],p)
        o.append(p)
    for i,p in enumerate(o): J[f"{n}{i}"]=(par if i==0 else f"{n}{i-1}",p)
def chain(J,n,par,pts):
    for i,p in enumerate(pts): J[f"{n}{i}"]=(par if i==0 else f"{n}{i-1}",np.array(p,float))
def mirror(p): return (-p[0],p[1],p[2])
def smooth(m,sel,n=30,k=.6):
    """relax the vertices where sel(position)=weight 0..1 (welded)"""
    from scipy.sparse import coo_matrix
    v=m["v"]; key=np.round(v/(np.ptp(v,0).max()*2e-5)).astype(np.int64); _,inv=np.unique(key,axis=0,return_inverse=True); inv=inv.ravel(); N=inv.max()+1; c=np.bincount(inv,minlength=N)[:,None]
    P=np.zeros((N,3)); np.add.at(P,inv,v); P/=c; f=inv[m["f"]]; e=np.concatenate([f[:,[0,1]],f[:,[1,2]],f[:,[2,0]]]); e=np.concatenate([e,e[:,::-1]]); A=coo_matrix((np.ones(len(e)),(e[:,0],e[:,1])),shape=(N,N)).tocsr(); A.data[:]=1; dg=np.maximum(np.asarray(A.sum(1)).ravel(),1)[:,None]
    w=sel(P)[:,None]*k
    for _ in range(n): P=P*(1-w)+w*(A@P)/dg
    m["v"]=P[inv]; F=np.cross(P[f[:,1]]-P[f[:,0]],P[f[:,2]]-P[f[:,0]]); M=np.zeros((N,3)); [np.add.at(M,f[:,i],F) for i in range(3)]; M/=np.linalg.norm(M,axis=1,keepdims=True)+1e-12; z=np.minimum(1,w[inv]*4); m["n"]=m["n"]*(1-z)+M[inv]*z; m["n"]/=np.linalg.norm(m["n"],axis=1,keepdims=True)+1e-12
def drop(m,sel):
    """remove the faces whose three corners satisfy sel(position)"""
    z=sel(m["v"]); f=m["f"]; f=f[~z[f].all(1)]; u,i=np.unique(f,return_inverse=True); n=len(m["v"]); m["f"]=i.reshape(-1,3).astype(f.dtype)
    for k in list(m):
        if k!="f" and hasattr(m[k],"shape") and m[k].ndim<3 and len(m[k])==n: m[k]=m[k][u]
def fill(m,most=60):
    """close the small holes with fans"""
    v=m["v"]; key=np.round(v/(np.ptp(v,0).max()*2e-5)).astype(np.int64); _,first,inv=np.unique(key,axis=0,return_index=True,return_inverse=True); inv=inv.ravel(); f=inv[m["f"]]; f=f[(f[:,0]!=f[:,1])&(f[:,1]!=f[:,2])&(f[:,2]!=f[:,0])]
    e={}
    for t in f:
        for i in range(3): e[(t[i],t[(i+1)%3])]=1
    nxt={}
    for a,b in e:
        if (b,a) not in e: nxt.setdefault(b,[]).append(a)
    add=[]; nh=0
    for s0 in list(nxt):
        while nxt.get(s0):
            loop=[s0]; c=nxt[s0].pop(); 
            while c!=s0 and nxt.get(c) and len(loop)<=most: loop.append(c); c=nxt[c].pop()
            if c==s0 and 3<=len(loop)<=most: nh+=1; q=[first[k] for k in loop]; add+=[(q[0],q[i],q[i+1]) for i in range(1,len(q)-1)]
    if add: m["f"]=np.concatenate([m["f"],np.array(add,m["f"].dtype)])
    print("holes closed",nh,"triangles",len(add))
def inner(m,at,z0,z1,k):
    """the skin is a double shell: draw its inner side (normals towards the axis x,y=at) inwards, so that it never crosses the outer side"""
    v,n=m["v"],m["n"]; r=v[:,:2]-np.array(at); l=np.linalg.norm(r,axis=1)+1e-9; d=(n[:,:2]*r).sum(1)/l; w=ramp(-d,.15,.45)*ramp(v[:,2],z0,z0+.1)*(1-ramp(v[:,2],z1-.15,z1))*(1-ramp(abs(v[:,0]-at[0]),.41,.46)); q=1-(1-k)*w; print("inner skin",(w>.5).sum()); v[:,0]=at[0]+r[:,0]*q; v[:,1]=at[1]+r[:,1]*q
def core(m,c,r,like,spread=.022):
    """a rounded stuffing under a torn skin, coloured like the skin near `like`"""
    n=len(m["v"]); u=np.linspace(0,np.pi,9); t=np.linspace(0,2*np.pi,17); d=np.array([(np.sin(a)*np.cos(b),np.cos(a),np.sin(a)*np.sin(b)) for a in u for b in t]); i=np.argmin(((m["v"]-np.array(like))**2).sum(1)); f=[]
    for a in range(8):
        for b in range(16): q=a*17+b; f+=[(q,q+1,q+17),(q+1,q+18,q+17)]
    add=dict(v=np.array(c)+d*np.array(r),n=d/np.array(r)); add["n"]/=np.linalg.norm(add["n"],axis=1,keepdims=True); add["uv"]=m["uv"][i]+d[:,[0,2]]*spread
    for k in list(m):
        if k!="f" and hasattr(m[k],"shape") and m[k].ndim<3 and len(m[k])==n: m[k]=np.concatenate([m[k],add.get(k,np.repeat(m[k][i:i+1],len(d),0)).astype(m[k].dtype)])
    m["f"]=np.concatenate([m["f"],(np.array(f)+n).astype(m["f"].dtype)])
def ramp(x,a,b): return np.clip((x-a)/(b-a),0,1)
def flat(b,sel):
    """calm the normal map where sel(P,N)"""
    n=b.m["nrm"]; P,N,ok=R.texmap(b.m,n.shape[0]); w=(sel(P,N)*ok)[...,None]; b.m["nrm"]=np.clip(n*(1-w)+np.array([128,128,255.])*w,0,255).astype(np.uint8)
def eyeball(b,at,r,side,push=.35,asp=.62,up=(0,1,0)):
    """at: approximate centre of the eye on the skin -> centre slightly under the skin"""
    assert len(at)==4 or b.near(np.array(at,float),1)[0] is not None
    if len(at)==4: at=b.ray(*at)
    p,n=b.near(at,24); c=np.array(at,float); nn=n.mean(0); nn/=np.linalg.norm(nn)+1e-9; c=c-nn*r*push; return (tuple(c),r,tuple(nn),asp,up)
@rig
def elephant():
    def joints(b):
        J={}; J["root"]=("",(0,2.3,-.2)); J["hips"]=("root",(0,2.35,-.9)); J["chest"]=("root",(0,2.4,.45)); J["neck0"]=("chest",(0,2.8,1.05)); J["head"]=("neck0",(0,2.85,1.42)); J["jaw"]=("head",(0,2.38,1.45))
        for s,x in (("L",1),("R",-1)):
            J["ear"+s]=("head",(.50*x,2.95,1.55)); J["ear"+s+"1"]=("ear"+s,(.88*x,2.95,1.47)); J["tusk"+s]=("head",(.36*x,2.3,1.95))
        t=[(0,2.45,1.97)]+[tuple(b.cut("y",y,(0,y,2.08))) for y in (2.15,1.85,1.55,1.27,1.0,.75)]+[(0,.53,2.14),(0,.46,1.97)]; t=[(0,q[1],q[2]) for q in t]
        chain(J,"trunk","head",t)
        chain(J,"tail","hips",[(0,2.45,-2.02),b.cut("y",2.1,(0,2.1,-2.17)),b.cut("y",1.75,(0,1.75,-2.22)),b.cut("y",1.4,(-.1,1.4,-2.3)),b.cut("y",1.05,(-.15,1.05,-2.35))])
        for s,x in (("l",1),("r",-1)):
            leg(b,J,"f"+s,"chest",[(.36*x,2.05,.78),(.33*x,.98,.88),(.33*x,.30,.88),(.33*x,0,.88)]); leg(b,J,"h"+s,"hips",[(.40*x,1.95,-1.42),(.33*x,1.05,-1.35),(.33*x,.30,-1.33),(.33*x,0,-1.25)])
        return J
    segs={"tail0":[((0,2.36,-2.16),(0,2.1,-2.17))],"hips":[((0,2.35,-1.9),(0,2.6,-1.5)),((0,2.6,-1.6),(0,2.6,-.4)),((0,2.0,-1.3),(0,2.0,-.4))],"chest":[((0,2.6,-.2),(0,2.7,.95)),((0,1.9,-.2),(0,1.9,.9))],"neck0":[((0,2.9,1.08),(0,2.7,1.35))],"head":[((0,3.1,1.5),(0,3.0,1.8)),((0,2.75,1.6),(0,2.6,1.95)),((.3,2.7,1.8),(-.3,2.7,1.8))]}
    for s,x in (("L",1),("R",-1)): segs["ear"+s]=[((.62*x,2.95,1.53),(.86*x,2.95,1.48))]; segs["ear"+s+"1"]=[((.95*x,2.95,1.46),(1.3*x,2.95,1.42))]; segs["tusk"+s]=[((.38*x,2.18,2.05),(.48*x,1.87,2.4))]
    for s,x in (("l",1),("r",-1)): segs["f"+s+"0"]=[((.36*x,1.65,.8),(.33*x,1.0,.88))]; segs["h"+s+"0"]=[((.38*x,1.6,-1.42),(.33*x,1.1,-1.35))]
    ridge=lambda P:(1-ramp(abs(P[...,0]-.03),.05,.16))*(1-ramp(P[...,2],.3,.8))*ramp(P[...,1],2.6,2.9)
    def fix(m): smooth(m,ridge,40)
    def paint(b,col):
        flat(b,lambda P,N:ridge(P)); P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); tint(c,ok&(P[...,1]<1.45)&(P[...,2]<-2.05),(.62,.56,.50)); col=np.clip(c,0,255).astype(np.uint8); return R.heal(b.m,col,lambda P,N,c:(abs(P[...,0]-.03)<.07)&(P[...,2]<.5)&(P[...,1]>2.55)&(c.mean(-1)>c.mean()*1.02),lambda P,N,c:(abs(P[...,0]-.03)<.3)&(abs(P[...,0]-.03)>.09)&(P[...,2]<.6)&(P[...,1]>2.5))
    def extra(b,names,W,ex):
        for s in "LR": ex[:,1]=np.maximum(ex[:,1],ramp(W[:,names.index("tusk"+s)],.6,.9)*(b.m["v"][:,1]<2.22)*(b.m["v"][:,2]>2.0))
    return dict(extra=extra,cfg=dict(glb=".tmp/musee/mesh/elephant.glb",axis="y",real=3.6,k=.955,symrange=(-4,4),fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail4":(-.12,.7,-2.37),"trunk8":(0,.62,1.80)},smooth=8),
        eyes=lambda b:[eyeball(b,(.39,2.79,1.86),.044,1),eyeball(b,(-.39,2.79,1.86),.044,-1)],paint=paint)

def voronoi(P,size,seed=5,squash=(1,1,1)):
    """distances to the first and second nearest random cells, cell number"""
    from scipy.spatial import cKDTree
    r=np.random.RandomState(seed); Q=P/np.array(squash)/size; lo=np.floor(Q.min(0))-2; hi=np.ceil(Q.max(0))+2; g=np.stack(np.meshgrid(*[np.arange(a,b) for a,b in zip(lo,hi)],indexing="ij"),-1).reshape(-1,3); g=g+r.rand(*g.shape)*.8; d,i=cKDTree(g).query(Q,k=2); return d[:,0]*size,d[:,1]*size,i[:,0]
@rig
def giraffe():
    def joints(b):
        J={}; J["root"]=("",(0,2.45,-.5)); J["hips"]=("root",(0,2.45,-1.0)); J["chest"]=("root",(0,2.55,-.2))
        chain(J,"neck","chest",[(.02,2.95,.12),(.05,3.45,.30),(.09,3.95,.47),(.14,4.42,.66)]); J["head"]=("neck3",(.19,4.86,.86)); J["jaw"]=("head",(.24,4.70,1.05))
        J["earL"]=("head",(.47,4.98,.92)); J["earR"]=("head",(.08,4.98,1.04))
        chain(J,"tail","hips",[(0,2.42,-1.40),(0,2.1,-1.50),(0,1.7,-1.49),(0,1.35,-1.45)])
        for s,x in (("l",1),("r",-1)):
            leg(b,J,"f"+s,"chest",[(.24*x,2.45,.18),(.26*x,1.95,.16),(.26*x,1.08,.20),(.26*x,.22,.15),(.26*x,0,.2)]); leg(b,J,"h"+s,"hips",[(.24*x,2.4,-1.1),(.27*x,1.85,-.95),(.26*x,1.2,-1.22),(.27*x,.22,-1.22),(.27*x,0,-1.15)],free=(0,1))
        return J
    segs={"hips":[((0,2.45,-1.25),(0,2.45,-.6))],"chest":[((0,2.6,-.5),(0,2.8,.05)),((0,2.2,-.3),(0,2.3,.1))],"head":[((.2,4.88,.95),(.35,4.78,1.25)),((.2,5.0,1.0),(.28,5.0,1.15))],"jaw":[((.30,4.63,1.2),(.42,4.53,1.45))],"tail0":[((0,2.32,-1.5),(0,2.1,-1.5))],"earL":[((.50,5.02,.86),(.56,5.08,.74))],"earR":[((.02,5.0,1.03),(-.14,5.08,1.0))]}
    for s,x in (("l",1),("r",-1)): segs["f"+s+"0"]=[((.25*x,2.25,.17),(.26*x,1.95,.16))]; segs["h"+s+"0"]=[((.25*x,2.25,-1.08),(.27*x,1.9,-.96))]
    rump=lambda P:ramp(-P[...,2],.75,.95)*ramp(P[...,1],1.35,1.5)*ramp(abs(P[...,0]),.06,.12)
    knob=lambda P:1-ramp(np.sqrt((abs(P[...,0])-.45)**2+(P[...,1]-2.78)**2+(P[...,2]+.50)**2),.14,.32)
    def fix(m): smooth(m,rump,22); smooth(m,knob,60)
    def paint(b,col):
        flat(b,lambda P,N:rump(P)*.8); P,N,ok=R.texmap(b.m,col.shape[0]); y,x=np.where(ok&(P[...,2]<.05)&(P[...,1]>1.15)); p=P[y,x]; wob=.035*np.stack([np.sin(p[:,1]*9+p[:,2]*7),np.sin(p[:,2]*11+p[:,0]*5),np.sin(p[:,0]*8+p[:,1]*10)],1)
        size=.17+.10*ramp(p[:,1],1.3,2.2); q=p+wob; d1,d2,i=voronoi(q,.27); e=d2-d1; r=np.random.RandomState(1).rand(100000); br=np.array([112,62,26])*(.82+.36*r[i%100000])[:,None]*(1.18-.35*ramp(e,.02,.16))[:,None]; cr=np.array([214,178,128]); m=ramp(e,.030,.052)[:,None]; c=cr*(1-m)+br*m
        # the pattern fades out on the legs, the belly, and where the neck patches begin
        w=ramp(-p[:,2],.0,.30)*ramp(p[:,1],1.25,1.75)*ramp(p[:,1]+.0*p[:,2],1.95-.6*(p[:,2]<-.75),2.15-.6*(p[:,2]<-.75)); w=(w*(1-.9*ramp(-N[y,x][:,1],.45,.8)))[:,None]; o=col.astype(float); l=o[y,x].mean(1,keepdims=True); o[y,x]=o[y,x]*(1-w)+c*(.9+.1*l/ (l.mean()+1e-6))*w; col=np.clip(o,0,255).astype(np.uint8)
        # tail tuft: black, not grey
        t=ok&(P[...,2]<-1.33)&(P[...,1]<1.62)&(abs(P[...,0])<.2)&(col.std(-1)<16); col=col.copy(); col[t]=(col[t]*.22).astype(np.uint8); return col
    return dict(cfg=dict(glb=".tmp/musee/mesh/giraffe.glb",axis="y",real=5.3,sym=False,dx=-.055,fix=fix),joints=joints,opt=dict(mute=["root","jaw"],segs=segs,tips={"tail3":(0,.6,-1.47)},smooth=8,repose=[("neck0",(0,0,4)),("head",(-27,0,-2))]),
        eyes=lambda b:[eyeball(b,(-1.128,4.882,90,0),.044,1,push=.6,asp=.7),eyeball(b,(1.129,4.872,-60,0),.044,-1,push=.6,asp=.7)],paint=paint)

@rig
def horse():
    X={"fl":.11,"fr":-.20,"hl":.19,"hr":-.21}
    def joints(b):
        J={}; J["root"]=("",(0,1.35,-.2)); J["hips"]=("root",(0,1.42,-.7)); J["chest"]=("root",(0,1.35,.15))
        chain(J,"neck","chest",[(0,1.52,.42),(.0,1.74,.64),(.04,1.95,.83)]); J["head"]=("neck2",(.12,2.08,.97))
        J["earL"]=("head",(.235,2.16,1.01)); J["earR"]=("head",(.075,2.16,1.09))
        chain(J,"tail","hips",[(0,1.66,-1.02),(0,1.50,-1.22),(0,1.18,-1.25),(0,.84,-1.24),(0,.52,-1.23)])
        for n,x in X.items():
            u=.13 if x>0 else -.17
            if n[0]=="f": leg(b,J,n,"chest",[(u,1.32,.50),(u,1.0,.43),(x,.56,.43),(x,.20,.40),(x,0,.48)],free=(0,1))
            else: leg(b,J,n,"hips",[(u,1.42,-.78),(x*.9,1.0,-.68),(x,.66,-1.02),(x,.20,-.98),(x,0,-.87)],free=(0,1))
        return J
    segs={"hips":[((0,1.45,-1.0),(0,1.45,-.45))],"chest":[((0,1.4,-.3),(0,1.5,.45)),((0,1.15,-.3),(0,1.15,.45))],"head":[((.14,2.05,1.0),(.26,1.75,1.18))],"earL":[((.255,2.2,1.02),(.28,2.29,1.05))],"earR":[((.08,2.2,1.12),(.085,2.29,1.18))],"tail0":[((0,1.63,-1.13),(0,1.5,-1.22))]}
    for n,x in X.items(): u=.13 if x>0 else -.17; segs[n+"0"]=[((u,1.22,.48),(u,1.0,.43))] if n[0]=="f" else [((u*1.1,1.3,-.78),(x*.9,1.0,-.68))]
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); grey=c.mean(-1)
        # pale bits of tail and mane: they were never seen, paint them like the rest
        t=ok&(P[...,2]<-1.0)&(grey>46)&(P[...,1]>.2)&(np.abs(c[...,0]-c[...,2])<60)&((P[...,2]<-1.11)|(P[...,1]<1.0)); k=(30+.10*np.clip(grey,0,160)); c[t]=np.stack([k*1.06,k*.98,k*.92],-1)[t]
        m=ok&(P[...,2]>.1)&(P[...,1]>1.5)&(grey>95)&(np.abs(c[...,0]-c[...,2])<40)&(P[...,2]<.95); c[m]=(38,34,32); 
        l=ok&(P[...,2]<-.75)&(P[...,1]<.5)&(P[...,1]>.16)&(grey>70); c[l]=(36,32,30); E=[(e[0],) for e in b.eyes_at] if hasattr(b,'eyes_at') else [(np.array(b.ray(-1.055,1.972,90,0)),),(np.array(b.ray(1.083,1.966,-60,0)),)]
        for (e,) in E: d=np.sqrt(((P-e)**2).sum(-1)); w=(ok*ramp(d,.026,.034)*(1-ramp(d,.09,.12))*(1-ramp(grey,55,90)))[...,None]*.75; c=c*(1-w)+np.array([96,56,38.])*w
        return np.clip(c,0,255).astype(np.uint8)
    return dict(cfg=dict(glb=".tmp/musee/mesh/horse.glb",axis="y",real=2.3,sym=False),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail4":(0,.2,-1.22)},smooth=6,repose=[("neck2",(-6,0,2)),("head",(-20,0,0))]),
        eyes=lambda b:[eyeball(b,(-1.055,1.972,90,0),.024,1,push=.6,asp=.75),eyeball(b,(1.083,1.966,-60,0),.024,-1,push=.6,asp=.75)],paint=paint)
@rig
def humpback():
    def joints(b):
        J={}; J["root"]=("",(0,3.2,.6)); J["head"]=("root",(0,3.5,3.7)); chain(J,"spine","root",[(0,3.4,-.6),(0,3.5,-1.9),(0,3.5,-3.1),(0,3.45,-4.1),(0,3.2,-5.0)])
        for s,x in (("L",1),("R",-1)): chain(J,"fin"+s,"root",[(1.25*x,2.95,3.0),(2.1*x,1.95,2.3),(2.8*x,1.05,1.5)])
        return J
    segs={"root":[((0,3.2,-.4),(0,3.2,3.2))],"head":[((0,3.8,4.2),(0,4.0,6.4))]}
    for s,x in (("L",1),("R",-1)): segs["fin"+s+"0"]=[((1.6*x,2.65,2.8),(2.1*x,1.95,2.3))]
    def fix(m):
        v=m["v"]; t=np.clip(abs(v[:,0])/1.76,0,1); f=-4.85-1.2*t**2; g=-7.02+1.0*t**2.2; u=np.clip((v[:,2]-f)/(g-f-1e-3),0,1); f2=-4.75-2.0*t**1.35; g2=-6.05-.95*np.minimum(1,t*1.4)**.7*(1-.12*t); z=f2*(1-u)+np.minimum(g2,f2-.02)*u; w=ramp(-v[:,2],4.65,5.15); v[:,2]=v[:,2]*(1-w)+z*w; v[:,0]*=1+.38*w
        smooth(m,lambda P:.55*ramp(P[...,2],4.9,5.6)*ramp(4.45-P[...,1],0,.2),9); smooth(m,lambda P:ramp(-P[...,2],4.6,5.0)*.5,6)
    return dict(cfg=dict(glb=".tmp/musee/mesh/humpback.glb",axis="z",real=14.0,symrange=(-3,3),fix=fix),joints=joints,opt=dict(segs=segs,tips={"spine4":(0,3.0,-6.3),"finL2":(3.35,.2,.7),"finR2":(-3.35,.2,.7)},smooth=14),
        eyes=lambda b:[eyeball(b,(-4.2,3.74,90,0),.085,1,push=.5,asp=.7),eyeball(b,(4.2,3.74,-90,0),.085,-1,push=.5,asp=.7)])

@rig
def child():
    def joints(b):
        J={}; J["root"]=("",(0,.52,.07)); J["chest"]=("root",(0,.72,.06)); J["head"]=("chest",(0,.945,.07))
        for s,x in (("l",1),("r",-1)): chain(J,"arm"+s,"chest",[(.105*x,.86,.05),(.14*x,.68,.07),(.14*x,.55,.12)])
        for s,x in (("l",1),("r",-1)): chain(J,"leg"+s,"root",[(.06*x,.46,.07),(.07*x,.26,.05)])
        return J
    def fix(m): drop(m,lambda P:(P[:,1]<.011)&((P[:,2]<-.03)|(abs(P[:,0])>.13)|(abs(P[:,0])<.035)|(P[:,2]<.0)))
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); hair=ok&(P[...,1]>1.075)&(c.mean(-1)>88)&(np.ptp(c,axis=-1)<60)&((P[...,1]>1.10)|(P[...,2]<.1)); c[hair]=(74,48,38)
        back=ok&(P[...,1]>.55)&(P[...,1]<.90)&(abs(P[...,0])<.125)&(P[...,2]<.04)&(c[...,2]>c[...,1]*.62); c[back]=(196,170,48); return np.clip(c,0,255).astype(np.uint8)
    return dict(tex=1024,ntex=512,cfg=dict(glb=".tmp/musee/mesh/child.glb",axis="y",real=1.17,sym=False,fix=fix),joints=joints,opt=dict(segs={"root":[((0,.42,.07),(0,.60,.07))],"chest":[((0,.72,.06),(0,.88,.05))],"head":[((0,1.0,.07),(0,1.1,.08))]},smooth=6),paint=paint)
@rig
def car():
    def joints(b): return {"root":("",(0,.8,0)),"body":("root",(0,1.0,0))}
    def fix(m): drop(m,lambda P:P[:,1]<.022)
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); g=c.mean(-1); pale=ok&(g>95)&(np.ptp(c,axis=-1)<45)
        paintc=(18,118,122)
        c[pale&(P[...,1]>.62)&(P[...,1]<1.28)&(P[...,2]<-1.2)&(abs(P[...,0])<.74)&~((abs(P[...,0])<.2)&(P[...,1]<.99)&(P[...,1]>.8))]=paintc
        c[pale&(P[...,1]>1.0)&(abs(P[...,0])>.7)&(P[...,2]>.3)]=(30,34,36); c[pale&(P[...,1]>1.5)]=paintc; c[pale&(P[...,1]>.7)&(P[...,1]<.9)&(P[...,2]>.6)&(P[...,2]<1.1)]=paintc
        dark=ok&(g<14); c[dark]=(20,24,29); lamp=ok&(P[...,2]>1.4)&(P[...,1]>.70)&(P[...,1]<.95)&(abs(P[...,0])>.42)&(g<26)&((np.abs(N[...,0])>.05)); c[lamp]=(92,100,106)
        # one calm dark glass, a little lighter towards the top; rims less white
        x,y,z=abs(P[...,0]),P[...,1],P[...,2]; un=np.ptp(c,-1)<34+.10*c.max(-1); glass=ok&un&(y>1.07)&(y<1.56)&(x<.84)&~((y>1.5)&(x<.45)&(z>-1.3)&(z<.1)); t=ramp(y,1.05,1.55)[...,None]; q=np.array([17,23,27.])*(1-t)+np.array([38,50,57.])*t; c=np.where(glass[...,None],q,c)
        import cv2
        teal=ok&(c[...,1]>c[...,0]*1.5+6)&(c[...,2]>c[...,0]*1.5+6)&~glass; l=c.mean(-1).astype(np.float32); k=teal.astype(np.float32); m=cv2.GaussianBlur(l*k,(0,0),14)/np.maximum(cv2.GaussianBlur(k,(0,0),14),1e-3); v=np.clip(l/np.maximum(m,1),.5,1.0)**1.5; c=np.where(teal[...,None],np.array([15,82,88.])*v[...,None],c)
        rim=ok&(y<.60)&(x>.55)&un&(c.mean(-1)>105); c[rim]=c[rim]*.30+np.array([128,132,136.])*.62; return np.clip(c,0,255).astype(np.uint8)
    return dict(mirror=False,nor=False,tex=1024,ntex=512,cfg=dict(glb=".tmp/musee/mesh/car.glb",axis="z",real=4.0,sym=False,fix=fix),joints=joints,opt=dict(),paint=paint)
@rig
def polar_bear():
    X={"fl":.24,"fr":-.24,"hl":.25,"hr":-.26}
    body=lambda P:(1-ramp(P[...,2],.60,.78)*ramp(P[...,1],1.10,1.28))*ramp(P[...,1],.10,.17)*(1-ramp(P[...,2],.46,.52)*ramp(P[...,1],1.44,1.50))
    def joints(b):
        J={}; J["root"]=("",(0,1.0,-.2)); J["hips"]=("root",(0,1.0,-.62)); J["chest"]=("root",(0,1.0,.15)); chain(J,"neck","chest",[(0,1.17,.36),(0,1.30,.52)]); J["head"]=("neck1",(.03,1.42,.66)); J["earL"]=("head",(.21,1.53,.56)); J["earR"]=("head",(-.17,1.53,.82))
        J["jaw"]=("head",(.10,1.33,.80)); J["tail0"]=("hips",(0,1.10,-1.0))
        for n,x in X.items():
            if n[0]=="f": leg(b,J,n,"chest",[(x*.95,.95,.25),(x,.62,.16),(x,.14,.24),(x,0,.36)],free=(0,1))
            else: leg(b,J,n,"hips",[(x*.95,.90,-.62),(x,.52,-.66),(x,.12,-.80),(x,0,-.66)],free=(0,1))
        return J
    segs={"hips":[((0,1.05,-.85),(0,1.1,-.4))],"chest":[((0,1.1,-.1),(0,1.15,.35))],"head":[((.03,1.43,.70),(.17,1.38,.95))],"earL":[((.22,1.55,.56),(.25,1.58,.54))],"earR":[((-.18,1.55,.83),(-.2,1.58,.84))]}
    for n,x in X.items(): segs[n+"0"]=[((x*.95,.88,.25),(x,.62,.18))] if n[0]=="f" else [((x*.95,.85,-.62),(x,.52,-.66))]
    def fix(m): drop(m,lambda P:P[:,1]<.004); fill(m,500); smooth(m,body,45); smooth(m,lambda P:1-ramp(P[...,1],.11,.16),4); [core(m,(x,.055,z),(.088,.050,.14),(.33,.75,.2)) for x,z in ((.24,.36),(-.24,.36),(.25,-.70),(-.26,-.70))]
    def paint(b,col): flat(b,lambda P,N:body(P)*.85); return col
    def extra(b,names,W,ex):
        P=b.m["v"]; face=ramp(P[:,2],.62,.86)*ramp(P[:,1],1.12,1.24); ear=W[:,[i for i,n in enumerate(names) if n[:3]=="ear"]].sum(1); ex[:,1]=(1-.93*face)*(1-.72*ear)*(.4+.6*ramp(P[:,1],.08,.35)); ex[:,1]*=1-ramp(P[:,2],.93,.98)*ramp(P[:,1],1.2,1.25)
        ex[P[:,1]<.03,1]=0
    return dict(fur=True,extra=extra,cfg=dict(glb=".tmp/musee/mesh/polar_bear.glb",axis="y",real=1.6,yaw=-90,sym=False,fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail0":(0,1.0,-1.08)},smooth=8,repose=[("neck1",(-8,0,0)),("head",(-24,0,0))]),
        eyes=lambda b:[eyeball(b,(-.83,1.462,90,0),.017,1),eyeball(b,(.075,1.463,0,0),.017,-1)],paint=paint)
def tint(c,sel,rgb,mix=1.0):
    l=c.mean(-1,keepdims=True); k=c*(1-mix)+l*np.array(rgb)*mix; c[sel]=k[sel]
@rig
def shark():
    q=lambda x,y,z=0:(z*.507,y*.507,-(x-.765)*.507)
    def joints(b):
        J={}; J["root"]=("",q(.3,1.3)); J["head"]=("root",q(-2.0,1.25)); chain(J,"spine","root",[q(1.0,1.45),q(2.0,1.5),q(3.0,1.55),q(3.75,1.6)])
        for s,x in (("L",1),("R",-1)): chain(J,"fin"+s,"root",[q(-.75,.85,.9*x),q(-.3,.5,1.5*x)])
        return J
    segs={"root":[(q(1.0,1.35),q(-1.7,1.25))],"head":[(q(-2.2,1.2),q(-3.6,1.15))],"spine3":[(q(3.75,1.6),q(5.2,3.1)),(q(3.75,1.6),q(4.35,.5))]}
    for s,x in (("L",1),("R",-1)): segs["fin"+s+"0"]=[(q(-.6,.72,1.05*x),q(-.3,.5,1.5*x))]
    def fix(m): smooth(m,lambda P:.6*ramp(-P[...,2],.3,.5)*(1-ramp(-P[...,2],1.25,1.4))*(1-ramp(P[...,1],.62,.75)),12)
    return dict(cfg=dict(glb=".tmp/musee/mesh/shark.glb",axis="z",real=4.7,yaw=90,symrange=(-4,4),fix=fix),joints=joints,opt=dict(segs=segs,tips={"finL1":q(.2,.05,2.3),"finR1":q(.2,.05,-2.3)},smooth=14),
        eyes=lambda b:[eyeball(b,(-1.955,.592,90,0),.038,1,asp=1),eyeball(b,(1.955,.592,-90,0),.038,-1,asp=1)],paint=lambda b,col:(flat(b,lambda P,N:.75),col)[1])
@rig
def penguin():
    def joints(b):
        J={}; J["root"]=("",(0,.45,0)); chain(J,"neck","root",[(0,.86,-.02),(0,.97,.0)]); J["head"]=("neck1",(0,1.06,.04)); J["tail0"]=("root",(0,.16,-.15))
        for s,x in (("L",1),("R",-1)): chain(J,"wing"+s,"root",[(.17*x,.70,0),(.235*x,.54,.03)])
        for s,x in (("l",1),("r",-1)): leg(b,J,"h"+s,"root",[(.10*x,.20,-.01),(.105*x,.13,0),(.11*x,.065,.01),(.11*x,0,.09)],free=(0,1,2))
        return J
    segs={"root":[((0,.25,.0),(0,.82,0))]+[((x,.22,z),(x*.8,.70,z)) for x in (-.115,-.06,.06,.115) for z in (-.05,.0,.05)],"neck0":[((0,.88,-.01),(0,.95,0))],"head":[((0,1.07,.05),(0,1.09,.28))]}
    for s,x in (("L",1),("R",-1)): segs["wing"+s+"0"]=[((.215*x,.62,.02),(.235*x,.54,.03))]
    for s,x in (("l",1),("r",-1)): segs["h"+s+"0"]=[((.10*x,.16,0),(.105*x,.13,0))]
    def fix(m): drop(m,lambda P:((P[:,1]<.0225)&(P[:,1]>.009))|((P[:,2]>.104)&(abs(P[:,0])<.066)&(P[:,1]<.09))); m["v"][:,1]-=.015; smooth(m,lambda P:.7*ramp(P[...,1],.10,.14)*(1-ramp(P[...,1],.26,.34))*ramp(P[...,2],-.05,0),20)
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); flat(b,lambda P,N:.8*(1-ramp(P[...,1],.24,.34))*ramp(P[...,1],.10,.14)*ramp(P[...,2],-.05,0)); return np.clip(c,0,255).astype(np.uint8)
    return dict(cfg=dict(glb=".tmp/musee/mesh/penguin.glb",photo=False,axis="y",real=1.15,symrange=(-4,4),fix=fix),joints=joints,opt=dict(segs=segs,tips={"tail0":(0,.05,-.28),"wingL1":(.275,.31,.03),"wingR1":(-.275,.31,.03)},smooth=6),
        eyes=lambda b:[eyeball(b,(-.105,1.118,90,0),.011,1,asp=.9),eyeball(b,(.105,1.118,-90,0),.011,-1,asp=.9)],paint=paint)
@rig
def turtle():
    def joints(b):
        J={}; J["root"]=("",(0,.27,0)); J["neck0"]=("root",(0,.27,.36)); J["head"]=("neck0",(0,.27,.47)); J["tail0"]=("root",(0,.29,-.53))
        for s,x in (("L",1),("R",-1)): chain(J,"fin"+s,"root",[(.23*x,.20,.36),(.40*x,.17,.42),(.60*x,.09,.33)]); J["pad"+s]=("root",(.25*x,.19,-.40))
        return J
    segs={"root":[((0,.3,-.45),(0,.3,.3)),((.25,.28,-.25),(.25,.28,.2)),((-.25,.28,-.25),(-.25,.28,.2))],"tail0":[((0,.29,-.56),(0,.35,-.62))]}
    def fix(m): smooth(m,lambda P:.8*ramp(P[...,1],.36,.42)*(1-ramp(P[...,2],.36,.40)),40); smooth(m,lambda P:ramp(P[...,1],.31,.335)*ramp(P[...,2],.36,.40),40)
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); w=ok&(c[...,2]>c[...,0]*.93); shell=ok&(P[...,1]>.20)&(abs(P[...,0])<.42)&(P[...,2]<.40)&(P[...,2]>-.62); tint(c,w&shell,(1.22,.98,.62)); tint(c,w&~shell,(1.05,1.0,.80),.85); L=c.mean(-1); top=ramp(P[...,1],.325,.345)*ramp(P[...,2],.33,.37); cap=235-150*top; c=np.where((ok&(L>cap))[...,None],c*((cap+(L-cap)*.2)/np.maximum(L,1))[...,None]*np.array([1.0,1.0,.86]),c); return np.clip(c,0,255).astype(np.uint8)
    return dict(cfg=dict(glb=".tmp/musee/mesh/turtle.glb",photo=False,axis="y",real=.5,k=.86,symrange=(-4,4),fix=fix),joints=joints,opt=dict(segs=segs,tips={"finL2":(.77,.01,.2),"finR2":(-.77,.01,.2),"padL":(.31,.1,-.66),"padR":(-.31,.1,-.66)},smooth=8),
        eyes=lambda b:[eyeball(b,(-.635,.305,90,0),.021,1,asp=.85),eyeball(b,(.635,.305,-90,0),.021,-1,asp=.85)],paint=paint)
@rig
def eagle():
    def joints(b):
        J={}; J["root"]=("",(0,.22,0)); J["neck0"]=("root",(0,.25,.21)); J["head"]=("neck0",(0,.27,.33)); J["tail0"]=("root",(0,.21,-.15))
        for s,x in (("L",1),("R",-1)): chain(J,"wing"+s,"root",[(.09*x,.30,.15),(.34*x,.44,.20),(.60*x,.59,.18),(.80*x,.71,.15)])
        return J
    segs={"root":[((0,.2,-.12),(0,.22,.2))],"tail0":[((0,.19,-.2),(0,.05,-.48)),((0,.19,-.2),(.22,.1,-.36)),((0,.19,-.2),(-.22,.1,-.36))]}
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1); t=ok&(P[...,2]<-.17)&(abs(P[...,0])<.34)&(P[...,1]<.24)&(c[...,0]-c[...,2]<125)&~((P[...,1]<.10)&(P[...,2]>-.29)); w=ramp(-P[...,2],.17,.24)*t; n=np.clip(175+(l-110)*.45,120,238)[...,None]*np.array([1.0,.985,.95]); c=c*(1-w[...,None])+n*w[...,None]
        d=ok&(l<70)&(P[...,2]>-.2); c[d]=c[d]*1.55+np.array([10,7,4]); return np.clip(c,0,255).astype(np.uint8)
    return dict(cfg=dict(glb=".tmp/musee/mesh/eagle.glb",axis="y",real=.9,k=1.08,symrange=(-4,4)),joints=joints,opt=dict(segs=segs,tips={"tail0":(0,.03,-.5),"wingL3":(.95,.83,.12),"wingR3":(-.95,.83,.12)},smooth=8,repose=[("wingL0",(0,0,-13)),("wingR0",(0,0,13)),("wingL1",(0,0,-6)),("wingR1",(0,0,6))]),
        eyes=lambda b:[eyeball(b,(-.437,.268,90,0),.0125,1,asp=.8),eyeball(b,(.437,.268,-90,0),.0125,-1,asp=.8)],paint=paint)
@rig
def trex():
    def joints(b):
        J={}; J["root"]=("",(0,2.35,.1)); J["hips"]=("root",(0,2.55,-.1)); J["chest"]=("root",(0,2.45,1.0)); chain(J,"neck","chest",[(0,2.65,1.95),(0,2.98,2.45)]); J["head"]=("neck1",(0,3.33,2.92)); J["jaw"]=("head",(0,3.08,3.02))
        t=[b.cut("z",z,(0,2.8,z)) for z in (-.8,-1.7,-2.6,-3.5,-4.4,-5.3)]; chain(J,"tail","hips",t)
        leg(b,J,"hl","root",[(.45,2.55,.25),(.74,1.75,.95),(.68,.88,.50),(.70,.25,.72),(.75,0,1.10)],free=(0,1,2,3)); leg(b,J,"hr","root",[(-.45,2.55,.0),(-.72,1.62,.33),(-.65,.92,-.45),(-.68,.25,-.30),(-.75,0,.05)],free=(0,1,2,3))
        for s,x in (("L",1),("R",-1)): chain(J,"fin"+s,"chest",[(.50*x,2.32,1.85),(.55*x,2.0,1.93)])
        return J
    segs={"hips":[((0,2.6,-.6),(0,2.7,.3))],"chest":[((0,2.4,.5),(0,2.6,1.8)),((0,2.1,.6),(0,2.2,1.6))],"head":[((0,3.55,3.0),(0,3.4,4.1)),((.2,3.3,3.2),(.15,3.25,4.0)),((-.2,3.3,3.2),(-.15,3.25,4.0))],"jaw":[((.0,2.9,3.1),(0,2.86,4.1)),((.2,2.93,3.2),(.1,2.9,4.05)),((-.2,2.93,3.2),(-.1,2.9,4.05))],"hl0":[((.62,2.35,.45),(.74,1.75,.95))],"hr0":[((-.62,2.35,.15),(-.72,1.62,.33))]}
    def fix(m): z=m["v"][:,2]; t=np.minimum(z+.5,0); m["v"][:,2]=z+t*.5
    return dict(cfg=dict(glb=".tmp/musee/mesh/trex.glb",axis="y",real=4.0,k=1.18,symrange=(-6,6),fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail5":(-.6,3.0,-6.2),"finL1":(.52,1.62,2.0),"finR1":(-.52,1.62,2.0)},smooth=8),
        eyes=lambda b:[eyeball(b,(-3.42,3.56,90,0),.05,1,asp=.9),eyeball(b,(3.42,3.56,-90,0),.05,-1,asp=.9)])
@rig
def brachio():
    X={"fl":1.7,"fr":-.6,"hl":2.0,"hr":-1.35}
    def fix(m):
        v=m["v"]; w=(ramp(v[:,2],6.5,7.5)*ramp(v[:,1],11.2,12.0))[:,None]; c=np.array([-2.0,12.1,7.1]); v[:]=c+(v-c)*(1-.40*w); t=np.minimum(v[:,2]+2.2,0); v[:,2]+=t*.5
    def joints(b):
        J={}; J["root"]=("",(.15,5.0,1.3)); J["hips"]=("root",(.15,5.2,-.4)); J["chest"]=("root",(.15,5.4,2.8))
        chain(J,"neck","chest",[(.05,6.3,4.6),(-.25,7.8,5.5),(-.75,9.3,6.0),(-1.3,10.7,6.3),(-1.7,11.7,6.7)]); J["head"]=("neck4",(-1.95,12.15,7.05))
        chain(J,"tail","hips",[b.cut("z",z,(.4+(-z-2)*.15,4.6+(z+2)*.2,z)) for z in (-2.4,-4.0,-5.6,-7.2,-8.8,-10.4)])
        for n,x in X.items():
            u=1.25 if x>0 else -.95
            if n[0]=="f": leg(b,J,n,"chest",[(u,5.0,3.3),(x*.98,2.6,3.5),(x,.75,3.5),(x,0,3.75)],free=(0,))
            else: leg(b,J,n,"hips",[(u,5.0,-.9),(x*.95,2.7,-.35),(x,.8,-1.4),(x,0,-1.15)],free=(0,))
        return J
    segs={"hips":[((.1,5.2,-1.8),(.1,5.6,.4)),((.1,4.0,-1.2),(.1,3.6,.4))],"chest":[((.1,5.8,1.4),(.1,6.2,4.0)),((.1,4.0,1.2),(.1,4.6,3.8))],"head":[((-2.05,12.3,7.2),(-2.5,12.3,7.7))]}
    for n,x in X.items(): u=1.25 if x>0 else -.95; z=3.3 if n[0]=="f" else -.8; segs[n+"0"]=[((u*1.1,4.4,z),(x*.97,2.7,z+(.2 if n[0]=="f" else .4)))]
    return dict(cfg=dict(glb=".tmp/musee/mesh/brachio.glb",axis="y",real=13.0,yaw=-98.7,sym=False,fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail5":(2.0,2.5,-11.8)},smooth=10,repose=[("tail0",(9,0,0)),("neck0",(6,0,-14)),("neck3",(8,0,-5)),("head",(14,0,12))]),
        eyes=lambda b:[eyeball(b,(-7.51,12.47,60,0),.075,1,asp=.8),eyeball(b,(7.51,12.47,-120,0),.075,-1,asp=.8)])
@rig
def gorilla():
    X={"fl":.27,"fr":-.27,"hl":.38,"hr":-.38}
    face=lambda P:ramp(P[...,2],.36,.44)*(1-ramp(abs(P[...,0]),.115,.15))*ramp(P[...,1],1.03,1.06)*(1-ramp(P[...,1],1.31,1.35))
    def joints(b):
        J={}; J["root"]=("",(0,.85,-.35)); J["hips"]=("root",(0,.85,-.62)); J["chest"]=("root",(0,.95,-.15)); J["neck0"]=("chest",(0,1.18,.10)); J["head"]=("neck0",(0,1.25,.26))
        for n,x in X.items():
            s=1 if x>0 else -1
            if n[0]=="f": leg(b,J,n,"chest",[(.29*s,1.08,.10),(.30*s,.62,.10),(x,.12,.10),(x,0,.12)],free=(0,1))
            else: leg(b,J,n,"hips",[(.22*s,.78,-.76),(.30*s,.48,-.68),(x,.10,-.88),(x,0,-.82)],free=(0,1))
        return J
    segs={"hips":[((0,.85,-.8),(0,.9,-.5))],"chest":[((0,.9,-.45),(0,1.05,.1))],"head":[((0,1.4,.25),(0,1.2,.5))]}
    for n,x in X.items(): s=1 if x>0 else -1; segs[n+"0"]=[((.30*s,1.05,.10),(.30*s,.62,.10))] if n[0]=="f" else [((.25*s,.7,-.76),(.30*s,.48,-.68))]
    def fix(m):
        m["v"][:,2]-=.25; fill(m,500); smooth(m,lambda P:(1-face(P))*ramp(P[...,1],.08,.14),70); v=m["v"]; w=ramp(v[:,2],.30,.42)*ramp(v[:,1],1.0,1.05); x,y=v[:,0],v[:,1]
        v[:,2]+=w*(.075*np.exp(-(x/.075)**2-((y-1.135)/.075)**2)+.03*np.exp(-(x/.10)**4-((y-1.285)/.03)**2)-.05*np.clip(abs(x)/.14,0,1.3)**2-.05*ramp(y,1.33,1.5))
        [core(m,(X[n],.05,z),(.07,.05,l),(.29,.7,.10)) for n,z,l in (("fl",.10,.075),("fr",.10,.075),("hl",-.85,.12),("hr",-.85,.12))]
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1); f=face(P); x,y,z=P[...,0],P[...,1],P[...,2]
        g=np.random.RandomState(4).rand(*l.shape)[...,None]*.25+.87; base=np.array([40,38,39.]); silver=np.array([136,134,132.]); mid=np.array([74,72,71.]); red=np.array([88,54,38.])
        s=(ramp(y+.25*z,.62,.80)*ramp(-z,.10,.38))[...,None]; t=(ramp(-z,.45,.65)*(1-ramp(y,.75,.95))*ramp(y,.2,.4))[...,None]; r=(ramp(y,1.42,1.50)*ramp(z,.05,.15))[...,None]
        q=base*(1-t)+mid*t; q=q*(1-s)+silver*s; q=q*(1-r*.8)+red*r*.8; q=q*g; chest=(ramp(z,.10,.22)*(1-ramp(abs(x),.12,.18))*ramp(y,.75,.85)*(1-ramp(y,1.02,1.06)))[...,None]; q=q*(1-chest)+np.array([33,31,32.])*chest
        k=f[...,None]; c=c*np.minimum(1,95/np.maximum(l,1))[...,None]; low=(1-ramp(y,.06,.11))[...,None]; q=q*(1-low)+np.array([34,31,31.])*low; o=c*k*.8+q*(1-k); col=np.where(ok[...,None],o,q.mean((0,1))*0+40); flat(b,lambda P,N:.9*(1-face(P))); return np.clip(col,0,255).astype(np.uint8)
    def extra(b,names,W,ex):
        P=b.m["v"]; chest=ramp(P[:,2],.10,.22)*(1-ramp(abs(P[:,0]),.12,.18))*ramp(P[:,1],.75,.85)*(1-ramp(P[:,1],1.02,1.06)); ex[:,1]=(1-face(P))*(1-.85*chest)*ramp(P[:,1],.09,.22)*(1-.45*ramp(P[:,1],1.05,1.2)*ramp(P[:,2],.1,.3))
    return dict(fur=True,extra=extra,cfg=dict(glb=".tmp/musee/mesh/gorilla.glb",axis="y",real=1.6,k=.88,yaw=-90,sym=False,fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,smooth=8),paint=paint)
def lion_old():
    def face(P):
        d=np.sqrt(((P[...,0]-.10)/.135)**2+((P[...,1]-1.03)/.19)**2+(np.minimum(P[...,2]-.72,0)/.09)**2); return 1-ramp(d,.86,1.08)
    mane=lambda P:(1-face(P))*np.clip(ramp(P[...,2]+.25*(P[...,1]-.9)+.11*ramp(P[...,1],.86,.95),.13,.22),0,1)*ramp(P[...,1]-.45*(.42-P[...,2]),.44,.54)
    def joints(b):
        J={}; J["root"]=("",(0,.72,-.15)); J["hips"]=("root",(0,.78,-.45)); J["chest"]=("root",(0,.75,.15)); J["neck0"]=("chest",(0,.90,.36)); J["head"]=("neck0",(.04,1.0,.55)); J["jaw"]=("head",(.09,.93,.66))
        chain(J,"tail","hips",[(0,.86,-.61),b.cut("y",.68,(0,.68,-.66)),b.cut("y",.50,(0,.5,-.67)),b.cut("y",.34,(.03,.34,-.70)),(.09,.24,-.79)])
        for n,x in (("fl",.11),("fr",-.15),("hl",.13),("hr",-.14)):
            if n[0]=="f": leg(b,J,n,"chest",[(x*.9,.72,.32),(x,.46,.29),(x,.17,.33),(x,.05,.36),(x,0,.42)],free=(0,1))
            else: leg(b,J,n,"hips",[(x*.85,.74,-.46),(x,.50,-.34),(x,.26,-.55),(x,.06,-.48),(x,0,-.40)],free=(0,1))
        return J
    segs={"hips":[((0,.78,-.6),(0,.8,-.3))],"chest":[((0,.8,-.1),(0,.85,.3)),((0,.6,-.05),(0,.62,.25))],"neck0":[((0,.95,.36),(.02,1.0,.5)),((0,.7,.45),(0,.8,.5))],"head":[((.05,1.1,.6),(.15,1.0,.85))],"jaw":[((.09,.89,.70),(.15,.87,.84))]}
    for n,x in (("fl",.11),("fr",-.15)): segs[n+"0"]=[((x*.95,.62,.32),(x,.46,.29))]
    for n,x in (("hl",.13),("hr",-.14)): segs[n+"0"]=[((x*.95,.66,-.45),(x,.50,-.34))]
    def fix(m): smooth(m,lambda P:mane(P)*.9,14)
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1); M=mane(P)*ok; near=1-ramp(np.sqrt((P[...,0]-.08)**2+(P[...,1]-1.05)**2+(P[...,2]-.70)**2),.17,.50); g=np.random.RandomState(4).rand(*l.shape)*.16+.92
        q=(np.array([70,50,36.])*(1-near[...,None])+np.array([176,130,78.])*near[...,None])*(np.clip(.62+.38*l/115,.55,1.35)*g)[...,None]; c=c*(1-M[...,None])+q*M[...,None]
        t=ok&(M<.5); w=np.array([1.10,1.0,.80]); c=np.where(t[...,None],(c*.35+c.mean(-1,keepdims=True)*np.array([1.26,1.0,.66])*.65)*1.3,c); L=c.mean(-1); cap=150+45*face(P); c=np.where((t&(L>cap))[...,None],c*((cap+(L-cap)*.25)/np.maximum(L,1))[...,None]*np.array([1.03,1.0,.93]),c); tuft=ok&(P[...,2]<-.77)&(P[...,1]<.36); c[tuft]=(44,31,24); flat(b,lambda P,N:.55+.3*mane(P)-.5*face(P)); return np.clip(c,0,255).astype(np.uint8)
    def extra(b,names,W,ex):
        P=b.m["v"]; legs=(1-ramp(P[:,1],.40,.55)); ex[:,1]=.05+.95*mane(P); f=face(P); ex[:,1]*=1-f*.999; ex[(f>.3),1]=0; ex[:,1]=np.maximum(ex[:,1],.45*(P[:,2]<-.78)*(P[:,1]<.33)); ex[P[:,1]<.05,1]=0
    return dict(fur=True,extra=extra,cfg=dict(glb=".tmp/musee/mesh/lion_o.glb",axis="y",real=1.35,k=1.2,sym=False,fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail4":(.11,.23,-.87)},smooth=6,repose=[("neck0",(-6,0,0)),("head",(-14,0,0))]),
        eyes=lambda b:[eyeball(b,(.207,1.100,0,0),.0155,1,asp=.6),eyeball(b,(.078,1.100,0,0),.0155,-1,asp=.6)],paint=paint)
def crocodile_old():
    q=lambda x,y,z=0:(-z*.347,y*.347,(x+1.015)*.347)
    def fix(m):
        drop(m,lambda P:P[:,1]<.022); S=m["col"].shape[0]; uv=np.clip(np.stack([m["uv"][:,0],1-m["uv"][:,1]],1)*S,0,S-1).astype(int); c=m["col"][uv[:,1],uv[:,0]].astype(float); pale=(c.mean(1)>120)&(np.ptp(c,axis=1)<38)&(m["v"][:,1]<.27)&(abs(m["v"][:,0])>.24)&(m["v"][:,2]<1.25); print("membranes",pale.sum()); drop(m,lambda P:pale); inner(m,(0,.27),-.9,1.78,.80); core(m,(0,.235,.66),(.34,.16,.40),(.33,.25,.45),.004)
    def joints(b):
        J={}; J["root"]=("",q(0,1.0)); J["hips"]=("root",q(-1.2,1.0)); J["chest"]=("root",q(.9,1.05)); J["neck0"]=("chest",q(2.1,1.1)); J["head"]=("neck0",q(2.9,1.2)); J["jaw"]=("head",q(3.0,.95))
        chain(J,"tail","hips",[b.cut("z",z,(0,.22,z)) for z in (-.55,-.95,-1.32,-1.68,-2.0)])
        for s,x in (("l",1),("r",-1)):
            chain(J,"f"+s,"chest",[(.33*x,.36,.76),(.52*x,.33,.80),(.60*x,.09,1.05),(.64*x,0,1.18)]); chain(J,"h"+s,"hips",[(.28*x,.34,-.22),(.44*x,.33,-.50),(.58*x,.09,-.26),(.64*x,0,-.12)])
        return J
    segs={"hips":[(q(-2.2,1.0),q(-.6,1.0)),((.30,.22,-.12),(.32,.22,.22)),((-.30,.22,-.12),(-.32,.22,.22))],"chest":[(q(-.2,1.0),q(1.9,1.05)),((.32,.22,.30),(.28,.22,.60)),((-.32,.22,.30),(-.28,.22,.60)),((.26,.3,1.0),(.26,.3,1.0)),((-.26,.3,1.0),(-.26,.3,1.0))],"head":[(q(3.0,1.5),q(5.8,1.25))],"jaw":[(q(3.1,.75),q(5.8,.55))]}
    for s,x in (("l",1),("r",-1)): segs["f"+s+"0"]=[((.42*x,.34,.78),(.52*x,.33,.80))]; segs["h"+s+"0"]=[((.34*x,.33,-.32),(.44*x,.33,-.50))]
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1); pale=ok&(l>150)&(np.ptp(c,-1)<45)&(P[...,2]<1.35)&(P[...,1]<.30); c[pale]=(84,78,54); l=c.mean(-1,keepdims=True); c=c*.42+l*np.array([1.10,1.02,.76])*.58; sole=ok&(P[...,1]<.075)&(abs(P[...,0])>.30)&(l[...,0]>95); c[sole]=(80,75,56); ear=ok&(abs(P[...,2]-1.44)<.075)&(abs(P[...,1]-.62)<.055)&(c[...,0]-c[...,2]>38)&(l[...,0]>62); c=np.where(ear[...,None],l*np.array([.92,.88,.74])*.8,c); L=c.mean(-1); c=np.where((L>132)[...,None],c*((132+(L-132)*.35)/np.maximum(L,1))[...,None]*np.array([1.0,.98,.96]),c); return np.clip(c,0,255).astype(np.uint8)
    def extra(b,names,W,ex):
        # the neck has two layers of skin: the same weights at the same place, so that they never cross
        z=b.m["v"][:,2]; sm=lambda x:x*x*(3-2*x); c,n,h,j=[names.index(k) for k in ("chest","neck0","head","jaw")]; t=W[:,c]+W[:,n]+W[:,h]+W[:,j]; u=sm(ramp(z,.92,1.24)); v=sm(ramp(z,1.14,1.50)); r=W[:,j]/np.maximum(W[:,j]+W[:,h],1e-6)*ramp(z,1.38,1.52); w=ramp(z,.80,.95)*(t>.5)
        for k,x in ((c,t*(1-u)),(n,t*u*(1-v)),(h,t*u*v*(1-r)),(j,t*u*v*r)): W[:,k]=W[:,k]*(1-w)+x*w
        from scipy.spatial import cKDTree
        P=b.m["v"]; q=np.where(P[:,2]>.55)[0]; T=cKDTree(P[q]); near=ramp(P[q,2],.55,.7)*(1-ramp(P[q,2],1.62,1.80)); V=W[q].copy()
        for _ in range(2):
            d,i=T.query(P[q],k=160,distance_upper_bound=.085); g=np.where(np.isfinite(d),np.exp(-(d/.045)**2),0); i=np.minimum(i,len(q)-1); V=(V[i]*g[...,None]).sum(1)/g.sum(1)[:,None]
        W[q]=W[q]*(1-near[:,None])+V*near[:,None]; W/=W.sum(1,keepdims=True)
    return dict(extra=extra,cfg=dict(glb=".tmp/musee/mesh/crocb.glb",photo=False,axis="z",real=4.9,yaw=-90,symrange=(-3,3),fix=fix),joints=joints,opt=dict(segs=segs,mute=["root"],tips={"tail4":(-.4,.12,-2.4)},smooth=8),
        eyes=lambda b:[eyeball(b,(-1.565,.598,90,0),.036,1,push=.55,asp=.8),eyeball(b,(1.565,.598,-90,0),.036,-1,push=.55,asp=.8)],paint=paint)

@rig
def crocodile():
    def fix(m):
        S=m["col"].shape[0]; uv=np.clip(np.stack([m["uv"][:,0],1-m["uv"][:,1]],1)*S,0,S-1).astype(int); c=m["col"][uv[:,1],uv[:,0]].astype(float); plate=(m["v"][:,1]<.115)&(c[:,1]>c[:,0]*1.18)&(c[:,2]>c[:,0]*1.1); print("plate",plate.sum()); drop(m,lambda P:plate); drop(m,lambda P:(P[:,1]<.09)&(P[:,0]>1.12))
    def joints(b):
        J={}; J["root"]=("",(-.05,.5,.2)); J["hips"]=("root",(-.1,.5,-.15)); J["chest"]=("root",(.05,.5,.9)); J["neck0"]=("chest",(.18,.72,1.25)); J["head"]=("neck0",(.34,1.0,1.55))
        chain(J,"tail","hips",[b.cut("z",z,(-.3,.3,z)) for z in (-.60,-1.0,-1.4,-1.75,-2.08)])
        L={"fr":[(-.35,.58,1.20),(-.62,.45,1.24),(-.50,.12,1.55),(-.50,0,1.75)],"fl":[(.55,.58,1.12),(.88,.42,1.14),(.90,.12,1.33),(1.0,0,1.50)],"hr":[(-.40,.55,-.18),(-.62,.60,.22),(-.85,.15,.14),(-1.0,0,.45)],"hl":[(.25,.55,-.35),(.62,.55,.12),(.80,.12,.0),(.85,0,.30)]}
        for n,q in L.items(): chain(J,n,"chest" if n[0]=="f" else "hips",q)
        return J
    segs={"hips":[((-.2,.5,-.45),(-.05,.5,.1)),((-.4,.3,-.1),(-.4,.3,.3)),((.35,.3,-.1),(.4,.3,.3))],"chest":[((-.05,.5,.3),(.12,.55,1.1)),((-.45,.3,.4),(-.35,.3,.9)),((.5,.3,.4),(.5,.3,.9)),((0,.2,.3),(.1,.2,1.2))],"neck0":[((.18,.72,1.25),(.3,.9,1.5)),((.2,.5,1.4),(.35,.75,1.7))],"head":[((.35,1.12,1.55),(1.0,1.2,2.3)),((.4,1.0,1.8),(.9,1.1,2.2))]}
    segs["fr0"]=[((-.45,.55,1.22),(-.62,.45,1.24))]; segs["fl0"]=[((.65,.55,1.13),(.88,.42,1.14))]; segs["hr0"]=[((-.5,.58,.0),(-.62,.60,.22))]; segs["hl0"]=[((.4,.55,-.15),(.62,.55,.12))]
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1,keepdims=True); teal=ok&(P[...,1]<.14)&(c[...,1]>c[...,0]*1.12); c[teal]=(74,70,52); c=c*.72+l*np.array([1.10,1.02,.76])*.28; L=c.mean(-1); c=np.where((L>150)[...,None],c*((150+(L-150)*.4)/np.maximum(L,1))[...,None],c); return np.clip(c,0,255).astype(np.uint8)
    return dict(mirror=False,cfg=dict(glb=".tmp/musee/mesh/croc_f.glb",axis="z",real=4.9,yaw=0,sym=False,fix=fix),joints=joints,opt=dict(segs=segs,mute=["root"],tips={"tail4":(.42,.2,-2.38)},smooth=8,repose=[("neck0",(-9,6,0)),("head",(-11,8,0))]),
        eyes=lambda b:[eyeball(b,(1.775,1.243,-55,0),.036,-1,push=.55,asp=.7),eyeball(b,(-1.765,1.218,125,0),.036,1,push=.55,asp=.7)],paint=paint)
@rig
def tiger():
    def joints(b):
        J={}; J["root"]=("",(-.02,.78,-.1)); J["hips"]=("root",(-.02,.83,-.48)); J["chest"]=("root",(-.02,.80,.18)); J["neck0"]=("chest",(-.01,.98,.42)); J["head"]=("neck0",(.02,1.12,.60)); J["jaw"]=("head",(.08,.97,.72)); J["earL"]=("head",(.18,1.25,.66)); J["earR"]=("head",(-.14,1.25,.60))
        chain(J,"tail","hips",[(0,.94,-.72),b.cut("y",.74,(0,.74,-.82)),b.cut("y",.58,(.03,.58,-.83)),b.cut("y",.44,(.08,.44,-.85)),(.18,.32,-.88)])
        for n,x in (("fl",.13),("fr",-.16),("hl",.12),("hr",-.17)):
            if n[0]=="f": leg(b,J,n,"chest",[(x*.95,.78,.33),(x,.50,.33),(x,.17,.38),(x,.05,.42),(x,0,.48)],free=(0,1))
            else: leg(b,J,n,"hips",[(x*.85,.78,-.54),(x,.52,-.48),(x,.27,-.76),(x,.06,-.68),(x,0,-.58)],free=(0,1))
        return J
    segs={"hips":[((-.02,.85,-.64),(-.02,.86,-.32))],"chest":[((-.02,.84,-.08),(-.02,.92,.33)),((-.02,.60,-.05),(-.02,.62,.30))],"neck0":[((-.01,1.0,.40),(.01,1.10,.54)),((0,.80,.48),(.01,.90,.56))],"head":[((.03,1.20,.64),(.12,1.08,.86))],"jaw":[((.09,.93,.74),(.11,.92,.82))],"earL":[((.19,1.27,.67),(.20,1.31,.68))],"earR":[((-.16,1.27,.61),(-.18,1.31,.61))]}
    for n,x in (("fl",.13),("fr",-.16)): segs[n+"0"]=[((x*.98,.70,.33),(x,.50,.33))]
    for n,x in (("hl",.12),("hr",-.17)): segs[n+"0"]=[((x*.95,.70,-.54),(x,.52,-.48))]
    ruff=lambda P:ramp(P[...,2],.44,.52)*(1-ramp(P[...,2],.68,.77))*ramp(P[...,1],.80,.88)*(1-ramp(P[...,1],1.18,1.25))
    belly=lambda P:(1-ramp(P[...,1],.50,.56))*ramp(P[...,1],.36,.40)*ramp(P[...,2],-.42,-.36)*(1-ramp(P[...,2],.18,.24))
    inner=lambda P:(1-ramp(P[...,1],.40,.46))*ramp(P[...,1],.13,.18)*(1-ramp(abs(P[...,0]+.02),.10,.14))
    soft=lambda P:np.maximum(np.maximum(.9*ruff(P),.95*belly(P)),.9*inner(P))
    def fix(m): fill(m,80); smooth(m,soft,90)
    def paint(b,col):
        c=col.astype(float); L=c.mean(-1); c=np.where((L>205)[...,None],c*((205+(L-205)*.3)/np.maximum(L,1))[...,None],c); flat(b,lambda P,N:.8*soft(P)); return np.clip(c,0,255).astype(np.uint8)
    def extra(b,names,W,ex):
        P=b.m["v"]; face=ramp(P[:,2],.64,.76)*ramp(P[:,1],.86,.94); ear=W[:,[i for i,n in enumerate(names) if n[:3]=="ear"]].sum(1); ex[:,1]=(.12+.70*np.maximum(np.maximum(ruff(P),belly(P)),.6*inner(P)))*(1-face)*(1-.8*ear)*ramp(P[:,1],.06,.16); ex[P[:,1]<.05,1]=0
    return dict(fur=True,extra=extra,near=.035,cfg=dict(glb=".tmp/musee/mesh/tiger_b.glb",axis="y",real=1.35,yaw=0,sym=False,fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail4":(.24,.36,-.88)},smooth=6),
        eyes=lambda b:[eyeball(b,(.168,1.148,0,0),.0155,1,asp=.7),eyeball(b,(.003,1.145,0,0),.0155,-1,asp=.7)],paint=paint)
@rig
def lion():
    def face(P):
        d=np.sqrt(((P[...,0]-.155)/.130)**2+((P[...,1]-1.015)/.205)**2+(np.minimum(P[...,2]-.73,0)/.09)**2); return 1-ramp(d,.86,1.08)
    mane=lambda P:(1-face(P))*np.clip(ramp(P[...,2]+.25*(P[...,1]-.9)+.11*ramp(P[...,1],.86,.95),.13,.22),0,1)*ramp(P[...,1]-.45*(.42-P[...,2]),.44,.54)
    def joints(b):
        J={}; J["root"]=("",(0,.72,-.15)); J["hips"]=("root",(0,.78,-.45)); J["chest"]=("root",(0,.75,.15)); J["neck0"]=("chest",(0,.90,.36)); J["head"]=("neck0",(.04,1.0,.55)); J["jaw"]=("head",(.09,.93,.66))
        chain(J,"tail","hips",[(0,.86,-.61),b.cut("y",.68,(0,.68,-.66)),b.cut("y",.50,(0,.5,-.67)),b.cut("y",.34,(.03,.34,-.70)),(.09,.24,-.79)])
        for n,x in (("fl",.11),("fr",-.15),("hl",.13),("hr",-.14)):
            if n[0]=="f": leg(b,J,n,"chest",[(x*.9,.72,.32),(x,.46,.29),(x,.17,.33),(x,.05,.36),(x,0,.42)],free=(0,1))
            else: leg(b,J,n,"hips",[(x*.85,.74,-.46),(x,.50,-.34),(x,.26,-.55),(x,.06,-.48),(x,0,-.40)],free=(0,1))
        return J
    segs={"hips":[((0,.78,-.6),(0,.8,-.3))],"chest":[((0,.8,-.1),(0,.85,.3)),((0,.6,-.05),(0,.62,.25))],"neck0":[((0,.95,.36),(.02,1.0,.5)),((0,.7,.45),(0,.8,.5))],"head":[((.05,1.1,.6),(.15,1.0,.85))],"jaw":[((.09,.89,.70),(.15,.87,.84))]}
    for n,x in (("fl",.11),("fr",-.15)): segs[n+"0"]=[((x*.95,.62,.32),(x,.46,.29))]
    for n,x in (("hl",.13),("hr",-.14)): segs[n+"0"]=[((x*.95,.66,-.45),(x,.50,-.34))]
    ear=lambda P:np.maximum(1-ramp(np.sqrt(((P[...,0]+.15)/.07)**2+((P[...,1]-1.17)/.08)**2+((P[...,2]-.50)/.09)**2),.8,1.1),1-ramp(np.sqrt(((P[...,0]-.235)/.05)**2+((P[...,1]-1.21)/.07)**2+((P[...,2]-.64)/.09)**2),.8,1.1))
    def fix(m): smooth(m,lambda P:mane(P)*(1-ear(P))*.35,3)
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1,keepdims=True); M=(mane(P)*ok)[...,None]; sat=np.ptp(c,-1)/np.maximum(c.max(-1),1); grey=(1-ramp(sat,.22,.48))[...,None]
        near=(1-ramp(np.sqrt((P[...,0]-.10)**2+(P[...,1]-1.05)**2+(P[...,2]-.70)**2),.17,.52))[...,None]; hue=np.array([1.32,.97,.62])*near+np.array([1.24,.93,.70])*(1-near); q=np.clip(l*(.60+.36*near),0,165)*hue; mc=c*(1-grey)*(.80+.20*near)+q*grey
        body=(c*.40+l*np.array([1.25,1.0,.68])*.60)*1.18; fc=face(P)[...,None]; body=body*(1-fc)+(c*.8+l*np.array([1.15,1.0,.78])*.2)*fc; c=np.where(ok[...,None],body*(1-M)+mc*M,c); tuft=ok&(P[...,2]<-.77)&(P[...,1]<.31); c[tuft]=(44,31,24)
        L=c.mean(-1); c=np.where((L>185)[...,None],c*((185+(L-185)*.3)/np.maximum(L,1))[...,None],c); return np.clip(c,0,255).astype(np.uint8)
    def extra(b,names,W,ex):
        P=b.m["v"]; f=face(P); ex[:,1]=(.05+.50*mane(P)*(1-.8*ear(P)))*(1-f); ex[f>.3,1]=0; ex[:,1]=np.maximum(ex[:,1],.45*(P[:,2]<-.78)*(P[:,1]<.31)); ex[P[:,1]<.05,1]=0
    return dict(fur=True,extra=extra,cfg=dict(glb=".tmp/musee/mesh/lion_f.glb",axis="y",real=1.35,k=1.2,sym=False,fix=fix),joints=joints,opt=dict(mute=["root"],segs=segs,tips={"tail4":(.11,.23,-.87)},smooth=6,repose=[("neck0",(-6,0,0)),("head",(-14,0,0))]),
        eyes=lambda b:[eyeball(b,(.224,1.100,0,0),.0155,1,asp=.6),eyeball(b,(.088,1.100,0,0),.0155,-1,asp=.6)],paint=paint)
def crocodile_old():
    q=lambda x,y,z=0:(-z*.347,y*.347,(x+1.015)*.347)
    def fix(m):
        drop(m,lambda P:P[:,1]<.022); S=m["col"].shape[0]; uv=np.clip(np.stack([m["uv"][:,0],1-m["uv"][:,1]],1)*S,0,S-1).astype(int); c=m["col"][uv[:,1],uv[:,0]].astype(float); pale=(c.mean(1)>120)&(np.ptp(c,axis=1)<38)&(m["v"][:,1]<.27)&(abs(m["v"][:,0])>.24)&(m["v"][:,2]<1.25); print("membranes",pale.sum()); drop(m,lambda P:pale); inner(m,(0,.27),-.9,1.78,.80); core(m,(0,.235,.66),(.34,.16,.40),(.33,.25,.45),.004)
    def joints(b):
        J={}; J["root"]=("",q(0,1.0)); J["hips"]=("root",q(-1.2,1.0)); J["chest"]=("root",q(.9,1.05)); J["neck0"]=("chest",q(2.1,1.1)); J["head"]=("neck0",q(2.9,1.2)); J["jaw"]=("head",q(3.0,.95))
        chain(J,"tail","hips",[b.cut("z",z,(0,.22,z)) for z in (-.55,-.95,-1.32,-1.68,-2.0)])
        for s,x in (("l",1),("r",-1)):
            chain(J,"f"+s,"chest",[(.33*x,.36,.76),(.52*x,.33,.80),(.60*x,.09,1.05),(.64*x,0,1.18)]); chain(J,"h"+s,"hips",[(.28*x,.34,-.22),(.44*x,.33,-.50),(.58*x,.09,-.26),(.64*x,0,-.12)])
        return J
    segs={"hips":[(q(-2.2,1.0),q(-.6,1.0)),((.30,.22,-.12),(.32,.22,.22)),((-.30,.22,-.12),(-.32,.22,.22))],"chest":[(q(-.2,1.0),q(1.9,1.05)),((.32,.22,.30),(.28,.22,.60)),((-.32,.22,.30),(-.28,.22,.60)),((.26,.3,1.0),(.26,.3,1.0)),((-.26,.3,1.0),(-.26,.3,1.0))],"head":[(q(3.0,1.5),q(5.8,1.25))],"jaw":[(q(3.1,.75),q(5.8,.55))]}
    for s,x in (("l",1),("r",-1)): segs["f"+s+"0"]=[((.42*x,.34,.78),(.52*x,.33,.80))]; segs["h"+s+"0"]=[((.34*x,.33,-.32),(.44*x,.33,-.50))]
    def paint(b,col):
        P,N,ok=R.texmap(b.m,col.shape[0]); c=col.astype(float); l=c.mean(-1); pale=ok&(l>150)&(np.ptp(c,-1)<45)&(P[...,2]<1.35)&(P[...,1]<.30); c[pale]=(84,78,54); l=c.mean(-1,keepdims=True); c=c*.42+l*np.array([1.10,1.02,.76])*.58; sole=ok&(P[...,1]<.075)&(abs(P[...,0])>.30)&(l[...,0]>95); c[sole]=(80,75,56); ear=ok&(abs(P[...,2]-1.44)<.075)&(abs(P[...,1]-.62)<.055)&(c[...,0]-c[...,2]>38)&(l[...,0]>62); c=np.where(ear[...,None],l*np.array([.92,.88,.74])*.8,c); L=c.mean(-1); c=np.where((L>132)[...,None],c*((132+(L-132)*.35)/np.maximum(L,1))[...,None]*np.array([1.0,.98,.96]),c); return np.clip(c,0,255).astype(np.uint8)
    def extra(b,names,W,ex):
        # the neck has two layers of skin: the same weights at the same place, so that they never cross
        z=b.m["v"][:,2]; sm=lambda x:x*x*(3-2*x); c,n,h,j=[names.index(k) for k in ("chest","neck0","head","jaw")]; t=W[:,c]+W[:,n]+W[:,h]+W[:,j]; u=sm(ramp(z,.92,1.24)); v=sm(ramp(z,1.14,1.50)); r=W[:,j]/np.maximum(W[:,j]+W[:,h],1e-6)*ramp(z,1.38,1.52); w=ramp(z,.80,.95)*(t>.5)
        for k,x in ((c,t*(1-u)),(n,t*u*(1-v)),(h,t*u*v*(1-r)),(j,t*u*v*r)): W[:,k]=W[:,k]*(1-w)+x*w
        from scipy.spatial import cKDTree
        P=b.m["v"]; q=np.where(P[:,2]>.55)[0]; T=cKDTree(P[q]); near=ramp(P[q,2],.55,.7)*(1-ramp(P[q,2],1.62,1.80)); V=W[q].copy()
        for _ in range(2):
            d,i=T.query(P[q],k=160,distance_upper_bound=.085); g=np.where(np.isfinite(d),np.exp(-(d/.045)**2),0); i=np.minimum(i,len(q)-1); V=(V[i]*g[...,None]).sum(1)/g.sum(1)[:,None]
        W[q]=W[q]*(1-near[:,None])+V*near[:,None]; W/=W.sum(1,keepdims=True)
    return dict(extra=extra,cfg=dict(glb=".tmp/musee/mesh/crocb.glb",photo=False,axis="z",real=4.9,yaw=-90,symrange=(-3,3),fix=fix),joints=joints,opt=dict(segs=segs,mute=["root"],tips={"tail4":(-.4,.12,-2.4)},smooth=8),
        eyes=lambda b:[eyeball(b,(-1.565,.598,90,0),.036,1,push=.55,asp=.8),eyeball(b,(1.565,.598,-90,0),.036,-1,push=.55,asp=.8)],paint=paint)

