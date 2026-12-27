# -*- coding: utf-8 -*-
"""
Le trou gourmand — sa banque de sons (sfx_ho_*.ogg) : de vrais enregistrements (jeu FSD50K, CC0 et CC BY), montés, avec
l'écho d'un puits de pierre. Un petit objet tinte puis tombe, un moyen fait glisser la terre, un gros craque et roule.

    python scripts/make_hole_sounds.py --fsd DOSSIER --out DOSSIER   -> écrit les .ogg dans DOSSIER (à écouter d'abord)

--fsd : le dossier des enregistrements, nommés par leur numéro Freesound (voir CREDITS-ASSETS.md).
"""
import argparse, subprocess
from pathlib import Path

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, resample_poly, sosfilt

ap=argparse.ArgumentParser(); ap.add_argument('--fsd',type=Path,required=True); ap.add_argument('--out',type=Path,required=True); A=ap.parse_args(); A.out.mkdir(parents=True,exist_ok=True)
R=44100
def raw(k):
    r,x=wavfile.read(A.fsd/f'{k}.wav'); x=x.astype(float); x=x.mean(1) if x.ndim>1 else x
    if r!=R: x=resample_poly(x,R//np.gcd(R,r),r//np.gcd(R,r))
    return x/abs(x).max()
def cut(k,a,b,rate=1.,fade=.02):
    x=raw(k)[int(a*R):int(b*R)]
    if rate!=1: n=int(len(x)/rate); x=np.interp(np.arange(n)*rate,np.arange(len(x)),x)
    x=x/abs(x).max(); f=int(fade*R); x[:200]*=np.linspace(0,1,200); x[-f:]*=np.linspace(1,0,f); return x
def hit(k,t,len_=.6,rate=1.):
    """La prise qui commence au choc le plus fort autour de t."""
    x=raw(k); a=int(max(0,t-.12)*R); b=int((t+.2)*R); w=abs(x[a:b]); p=a+int(np.argmax(w>.35*w.max())); s=max(0,p-250)/R; return cut(k,s,min(len(x)/R,s+len_*rate),rate,.15*len_)
def lp(x,f,o=2): return sosfilt(butter(o,f,'low',fs=R,output='sos'),x)
def hp(x,f,o=2): return sosfilt(butter(o,f,'high',fs=R,output='sos'),x)
def env(x,pts):
    t=np.linspace(0,1,len(x)); return x*np.interp(t,[p[0] for p in pts],[p[1] for p in pts])
def well(x,wet=.5,t60=.7,dark=1500,seed=3):
    """L'écho d'un puits de pierre : deux retours nets, puis une queue sombre."""
    g=np.random.default_rng(seed); n=int(t60*1.3*R); ir=lp(g.standard_normal(n)*10**(-3*np.arange(n)/(t60*R)),dark); ir/=np.sqrt((ir**2).sum()); ir*=.8
    for d,v in((.034,.5),(.071,.32)): ir[int(d*R)]+=v
    y=fftconvolve(x,ir); out=np.zeros(len(y)); out[:len(x)]+=x; return out+wet*lp(y,dark*1.6)
def mix(*p):
    n=max(int(t*R)+len(x) for t,x,_ in p); y=np.zeros(n)
    for t,x,g in p: i=int(t*R); y[i:i+len(x)]+=g*x
    return y
def air(k,a,b,rate,f): return env(lp(cut(k,a,b,rate),f),[(0,.2),(.5,1),(1,0)])
def body(x):
    """Un petit haut-parleur ne joue pas les graves : on en garde moins, et on ajoute leurs harmoniques, qui les font deviner."""
    low=lp(x,190,4); e=np.sqrt(np.maximum(lp(low**2,18),1e-9)); h=np.tanh(2.2*low/(e+.02*e.max()))*e; h=lp(hp(h,320,4),1500); h*=np.sqrt((low**2).mean()/((h**2).mean()+1e-12)); return x-.62*low+.62*h
def end(x,peak=.8):
    x=body(hp(x,55)); e=abs(x); m=e.max(); last=len(x)-np.argmax(e[::-1]>m*.004); x=x[:last+400].copy(); f=min(len(x)//4,int(.08*R)); x[-f:]*=np.linspace(1,0,f); x=np.tanh(1.15*x/m)/np.tanh(1.15); return x*peak
S={}
# petit : un tintement au bord, puis un petit choc au fond
for i,(tap,th,w) in enumerate([(('406271',.1),('397601',.5),'269307'),(('406277',.05),('397601',1.8),'269316'),(('422756',.25),('397601',5.6),'269291')]):
    S[f'petit_{i+1}']=mix((0,hp(hit(*tap,.12,1.35+.1*i),250),.45),(.05,air(w,0,.28,.9,1500),.16),(.21,well(hit(*th,.3,1.35),.75,.6,1700),.95))
# moyen : la terre glisse, il tombe, choc sourd
for i,(b,g) in enumerate([(('346692',.67),'422758'),(('346694',.75),'422743'),(('346695',.82),'138343')]):
    t={'422758':.2,'422743':.18,'138343':.9}[g]
    S[f'moyen_{i+1}']=mix((0,hp(cut(g,t,t+.3,.95,.12),200),.33),(.1,air('269303',0,.5,.8,1100),.18),(.38,well(hit(*b,.5,1.12),.7,.85,1500),1.),(.38,well(hit('349267',.7,.25,.9),.7,.8,1500),.22))
# grand : craquement, terre, gros choc, gravats
for i,(h,l) in enumerate([(('232358',1.4),(.55,1.15)),(('232358',2.5),(1.3,1.9)),(('232358',7.4),(.75,1.4))]):
    S[f'grand_{i+1}']=mix((0,cut('258042',*l,.85,.2),.6),(.15,air('269298',0,.6,.6,900),.2),(.58,well(hit(*h,.8,.85),.7,1.2,1300),1.),(.57,well(hit('349267',.7,.4,.62),.7,1.0,1600),.5),(.6,well(hit('93959',.6,.6,.95),.4,1.0,900),.45),(.82,hp(cut('422758',.2,.7,.8,.2),300),.13))
# trop grand : il grince et retombe sur son pied
for i,(a,b) in enumerate([(.55,.85),(.9,1.3)]):
    S[f'trop_grand_{i+1}']=mix((0,cut('248258',a,b,.8,.1),.45),(.26,hit('397601',.5+1.3*i,.35,.8),.8))
# le trou grandit : la terre s'ouvre, deux secousses, et une montée claire
g=mix((0,env(cut('403164',.2,2.0,1.25),[(0,.3),(1,1)]),.5),(.1,env(hp(cut('138343',.2,1.6,.9),200),[(0,.2),(.8,1),(1,0)]),.4),(.45,hit('232358',1.4,.6,1.),.6),(.95,well(hit('232358',7.4,.8,.9),.5,.9,1500),1.),(.5,env(hp(cut('44164',.2,1.9,1.),900),[(0,.2),(.6,1),(1,0)]),.14))
S['trou_grandit']=g
# le monument
S['monument']=mix((0,env(cut('402465',3.0,3.8,.7,.1),[(0,.5),(1,1)]),.35),(.35,cut('258042',.2,2.4,.75,.4),.6),(1.55,well(hit('232358',1.4,1.0,.68),.8,1.9,1200),1.),(1.55,well(hit('93959',.6,1.0,.8),.6,1.8,800),.8),(1.56,well(cut('258042',.75,1.6,.7,.3),.7,1.6,1500),.7),(1.95,well(hit('232358',2.5,.8,.75),.6,1.5,1200),.4),(2.0,hp(cut('422743',.15,.9,.7,.3),300),.14))
# tout revient : le puits souffle, tout ressort, retombe et tinte
p=[(0,env(lp(cut('269285',.1,1.2,.8),1600),[(0,.1),(.6,1),(1,0)]),.6)]
g=np.random.default_rng(8); T=['397601','406271','406272','406273','406276','346693']; W={'397601':.5,'346693':1.0}
for i in range(13): k=T[i%6]; p.append((.75+.13*i+.05*g.random(),hit(k,W.get(k,.1),.3,.95+.45*g.random()),(.5 if k in W else .22)*(1-.03*i)))
p.append((.55,hp(cut('44164',.1,3.2,1.,.5),800),.22)); S['tout_revient']=well(mix(*p),.25,.7,2500)
S={k:end(v) for k,v in S.items()}
N={"petit":"small","moyen":"mid","grand":"big","trop_grand":"wobble","trou_grandit":"grow","monument":"fall","tout_revient":"back"}
for k,v in S.items():
    base,_,n=k.rpartition('_'); name=N[k] if k in N else f'{N[base]}_{n}'
    subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(R),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5','-map_metadata','-1','-bitexact',str(A.out/f'sfx_ho_{name}.ogg')],input=np.clip(v,-1,1).astype(np.float32).tobytes(),check=True)
