# -*- coding: utf-8 -*-
"""
La piste secrète — sa banque de sons (sfx_tr_*.ogg) : l'encre, la pelote, la clochette, le treuil, le nénuphar, la pelle, les
livres, le mot qui s'anime et le coffre qui se secoue. Bruits de matière CC0 (Kenney, Impact Sounds et Interface Sounds),
bruits déjà dans l'appli (sfx_rl_*, sfx_mb_roll_wood) et synthèse. La porte (Freesound 216881) et le tiroir (1008) sont
de vrais enregistrements du jeu FSD50K : passer leur dossier avec --fsd.

    python scripts/make_trail_sounds.py --out DOSSIER   -> écrit les .ogg dans DOSSIER (à écouter d'abord)

--kenney : le dossier où sont dépliés les deux paquets Kenney (défaut : .tmp/kenney_audio, ignoré par git).
"""
import argparse, glob, os, re, subprocess
from pathlib import Path

import numpy as np

ap=argparse.ArgumentParser(); ap.add_argument('--out',type=Path,required=True); ap.add_argument('--kenney',type=Path,default=Path('.tmp/kenney_audio')); ap.add_argument('--fsd',type=Path); A=ap.parse_args()
S=44100; O=A.out; O.mkdir(parents=True,exist_ok=True); K=A.kenney; RAW='app/src/main/res/raw/'; rng=np.random.default_rng(5)
def rd(p,rate=1.0):
    if not os.path.exists(p): p=[q for q in glob.glob(str(K)+'/**/'+p,recursive=True)][0]
    b=subprocess.run(['ffmpeg','-v','error','-i',p,'-ac','1','-ar',str(int(S/rate)),'-f','f32le','-'],capture_output=True).stdout
    return np.frombuffer(b,np.float32).copy()
def t(d): return np.arange(int(S*d))/S
def lp(x,f): # deux poles, par transformee
    X=np.fft.rfft(x); q=np.fft.rfftfreq(len(x),1/S); return np.fft.irfft(X/(1+(q/f)**4)**.5,len(x))
def hp(x,f):
    X=np.fft.rfft(x); q=np.fft.rfftfreq(len(x),1/S); return np.fft.irfft(X*((q/f)**2/(1+(q/f)**4)**.5),len(x))
def mix(d,*p):
    o=np.zeros(int(S*d))
    for at,x,g in p:
        i=int(at*S); n=min(len(x),len(o)-i); 
        if n>0: o[i:i+n]+=x[:n]*g
    return o
def fade(x,a=.004,b=.06):
    x=x.copy(); n=int(a*S); m=int(b*S); x[:n]*=np.linspace(0,1,n); x[-m:]*=np.linspace(1,0,m)**2; return x
def room(x,k=.18,d=.5):
    n=int(S*d); ir=rng.standard_normal(n)*np.exp(-np.arange(n)/S*9); ir=lp(ir,3200); ir/=np.sqrt((ir**2).sum()); L=len(x)+n; w=np.fft.irfft(np.fft.rfft(x,L)*np.fft.rfft(ir,L),L); y=np.concatenate([x,np.zeros(n)]); return y+k*w
def strike(f,d,parts,dec): 
    u=t(d); return sum(a*np.sin(2*np.pi*f*r*u+i)*np.exp(-u*dec*(.6+.55*r)) for i,(r,a) in enumerate(parts))
def ogg(k,x): subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(S),'-ac','1','-i','-','-c:a','libvorbis','-q:a','5',str(O/f'sfx_{k}.ogg')],input=np.asarray(x).astype(np.float32).tobytes(),check=True)
out={}
# des gouttes de verre très douces qui montent
bar=[(1,1),(2.76,.22),(5.4,.06)]
out['tr_ink']=room(fade(mix(1.9,*[(.09*i+.02*rng.random(),fade(strike(f,1.1,bar,4.5),.012),.16) for i,f in enumerate([523,659,784,988,1175,1319,1568])],(0,fade(hp(lp(rng.standard_normal(int(S*1.2)),5200),2600)*np.sin(np.pi*np.minimum(t(1.2)/1.2,1))**2),.012))),.35,.7)
for _ in range(2): rng.standard_normal(int(S*.5)) # les tirages de la porte et du tiroir retirés : le reste ne change pas
# bois sourd, étouffé
r=lp(rd(RAW+'sfx_mb_roll_wood.ogg',.8),900); n=int(1.5*S); r=np.resize(r,n); e=np.sin(np.pi*np.minimum(t(1.5)[:n]/1.5,1))**.7; b=1+.35*np.sin(2*np.pi*np.cumsum(5.5-2.6*t(1.5)[:n])/S)
out['tr_yarn']=fade(r*e*b,.05,.3)
bell=[(.5,.35),(1,1),(1.19,.5),(1.56,.28),(2,.45),(2.66,.18),(3.01,.10)]
out['tr_bell']=room(fade(mix(2.4,(0,strike(880,2.3,bell,1.9),.3),(.38,strike(880,2.0,bell,2.1),.24)),.001,.5),.25,.8)
# cliquetis de bois et corde
c=[rd(f'impactWood_light_00{i}.ogg',1.25) for i in range(5)]; rope=lp(hp(rng.standard_normal(int(S*1.7)),300),1500)*(.5+.5*np.sin(2*np.pi*4*t(1.7)))
out['tr_winch']=room(fade(lp(mix(1.9,(0,fade(rope,.1,.3),.035),*[(.06+.125*i+.012*rng.random(),c[i%5],.30+.1*rng.random()) for i in range(13)]),4200)),.10)
out['tr_pad']=room(fade(mix(.8,(0,rd('drop_002.ogg',.62),.7),(.10,rd('drop_004.ogg',.8),.35))),.15)
sn=[lp(rd(RAW+f'sfx_rl_snow_{i}.ogg',.72),2600) for i in (1,2,3)]
out['tr_dig']=fade(mix(1.1,(0,sn[0],1),(.36,sn[1],.8),(.62,sn[2],.55)),.004,.2)
out['tr_books']=room(fade(lp(mix(1.0,(0,rd(RAW+'sfx_rl_paper_1.ogg',.8),.8),(.22,rd('impactWood_light_003.ogg',.62),.35),(.40,rd('impactWood_light_001.ogg',.58),.28)),5200)),.08)
rng.standard_normal(int(S*.5))
out['tr_word']=room(fade(mix(1.8,*[(.13*i,fade(strike(f,1.2,bar,3.6),.006),.22) for i,f in enumerate([392,523,659,784])],(.52,fade(strike(1046,1.2,bar,3.2),.006),.2))),.3,.7)
for k,x in out.items():
    x=np.asarray(x); x=x-x.mean(); w=int(.05*S); rms=np.sqrt(np.convolve(x**2,np.ones(w)/w,'same').max()); ogg(k,x*min(.16/rms,.85/abs(x).max()))
# le coffre : des coups de bois serrés, un corps grave, puis le couvercle qui retombe ; compressé pour s'entendre sur un petit haut-parleur
def loud(x):
    r=subprocess.run(['ffmpeg','-hide_banner','-f','f32le','-ar',str(S),'-ac','1','-i','-','-af','ebur128=peak=true','-f','null','-'],input=x.astype(np.float32).tobytes(),capture_output=True).stderr.decode('utf-8','replace'); s=r[r.rindex('Summary:'):]; return float(re.search(r'I:\s+(-?[\d.]+|-inf) LUFS',s)[1]),float(re.search(r'Peak:\s+(-?[\d.]+) dBFS',s)[1])
def squash(x,thr,ratio): # compression douce : l'attaque reste, le corps remonte
    e=np.abs(x); a=np.exp(-1/(S*.004)); b=np.exp(-1/(S*.09)); y=np.empty(len(x)); v=0.
    for i,q in enumerate(e): v=(a if q>v else b)*v+(1-(a if q>v else b))*q; y[i]=v
    return x*np.minimum(1,(y/thr+1e-9)**(1/ratio-1))
rng=np.random.default_rng(5); [rng.standard_normal(int(S*.5)) for _ in range(2)]
hits=[(.02+.115*i,.95+.05*(i%2),1-.05*i,i) for i in range(11)]
heavy=lambda i:f'impactWood_heavy_00{i%5}.ogg'
box=lambda f,d=.22: sum(np.sin(2*np.pi*f*k*t(d))*np.exp(-t(d)*(22+9*k))*q for k,q in ((1,1),(1.62,.5),(2.4,.25)))
x=room(fade(mix(1.8,*[(a,lp(rd(f'impactWood_medium_00{i%5}.ogg',r),4800),.55*g) for a,r,g,i in hits],*[(a+.004,lp(rd(heavy(i+2),.74*r),2000),.75*g*(1 if i%2==0 else .55)) for a,r,g,i in hits],*[(a,box(118+9*(i%3)),.16*g*(1 if i%2==0 else .5)) for a,r,g,i in hits],(1.42,lp(rd(heavy(1),.68),2400),1.0),(1.42,box(98,.3),.22))),.14)
x=hp(x,70); x=x+1.6*lp(hp(x,420),2600)-.35*lp(x,160); x=x/abs(x).max(); x=squash(x,.22,2.6); g=10**((-16-loud(np.tile(x,3))[0])/20); y=x*g
for _ in range(9):
    z=subprocess.run(['ffmpeg','-v','error','-f','f32le','-ar',str(S),'-ac','1','-i','-','-af','aresample=176400,alimiter=limit=0.8:level=false:attack=1.5:release=50,aresample=44100','-f','f32le','-'],input=y.astype(np.float32).tobytes(),capture_output=True).stdout; z=np.frombuffer(z,np.float32); L=loud(np.tile(z,3))[0]; 
    if abs(L+16)<.08: break
    y=y*10**((-16-L)/20)
ogg('tr_chest',z)
# la porte et le tiroir : l'ouverture seule ; le rapport ramène le grincement au niveau du loquet
for k,n,a,b,g in (("tr_door",216881,.38,3.0,.55),("tr_drawer",1008,.0,1.45,.85)) if A.fsd else ():
    x=hp(rd(str(A.fsd/f'{n}.wav')).astype(float),60)[int(a*S):int(b*S)]; w=int(.02*S); e=np.sqrt(np.convolve(x*x,np.hanning(2*w)/w,'same'))+1e-6; e=np.maximum(e,e.max()*.012); y=x*(e/e.max())**(g-1)
    y*=10**(-21/20)/np.sqrt((y*y).mean()); y=np.where(abs(y)>.45,np.sign(y)*(.45+.25*np.tanh((abs(y)-.45)/.25)),y); ogg(k,fade(y,.008,.18))
