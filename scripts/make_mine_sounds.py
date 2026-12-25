"""« Mine de rien » : les sons de la mine, tous fabriqués ici (bruit filtré, modes de résonance, un peu de salle ; aucun
enregistrement). Écoutés et acceptés, ils sont dans res/raw (sfx_mi_*.ogg) ; MineSounds dit quand et à quel niveau on les joue.

Usage : python scripts/make_mine_sounds.py [dossier de sortie]      (numpy, scipy ; ffmpeg doit être dans le PATH)
"""
import os
import subprocess
import sys

import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
R=44100; O=sys.argv[1] if len(sys.argv)>1 else "mine_sounds"; os.makedirs(O,exist_ok=True); rng=np.random.default_rng(7)
def n(t): return np.zeros(int(R*t))
def noise(t): return rng.standard_normal(int(R*t))
def bp(x,a,b,o=2): return sosfilt(butter(o,[a/(R/2),min(b/(R/2),.98)],"band",output="sos"),x)
def lp(x,a,o=2): return sosfilt(butter(o,a/(R/2),"low",output="sos"),x)
def hp(x,a,o=2): return sosfilt(butter(o,a/(R/2),"high",output="sos"),x)
def env(l,a,d): t=np.arange(l)/R; return np.minimum(1,t/max(a,1e-4))*np.exp(-t/d)
def modes(t,fs,ds,am,det=0.0):
    x=np.arange(int(R*t))/R; return sum(a*np.sin(2*np.pi*f*x*(1+det*np.exp(-x/.02))+rng.uniform(0,6.28))*np.exp(-x/d) for f,d,a in zip(fs,ds,am))
def add(y,x,at,k=1.0):
    i=int(at*R); m=min(len(x),len(y)-i)
    if m>0: y[i:i+m]+=x[:m]*k
def room(x,t=.5,wet=.16,tone=3200):
    ir=lp(noise(t),tone)*np.exp(-np.arange(int(R*t))/R/(t/5)); ir[:int(.006*R)]*=0; ir/=np.sqrt((ir**2).sum()); y=np.concatenate([x,np.zeros(len(ir))]); return y+wet*fftconvolve(x,ir)[:len(y)] if len(x)+len(ir)-1>=len(y) else y+wet*np.pad(fftconvolve(x,ir),(0,1))[:len(y)]
def save(name,x,peak=.8,fade=True):
    if fade: k=int(.02*R); x[-k:]*=np.linspace(1,0,k)
    x=np.tanh(x/np.max(np.abs(x))*1.15); x=x/np.max(np.abs(x))*peak
    subprocess.run(["ffmpeg","-y","-loglevel","error","-f","f32le","-ar",str(R),"-ac","1","-i","-","-c:a","libvorbis","-q:a","4",f"{O}/sfx_mi_{name}.ogg"],input=x.astype("<f4").tobytes(),check=True)
    print(name,round(len(x)/R,2),"s")
def stone(size,hard=0.):      # un caillou qui cogne : corps grave, claquement mat
    f=230/size; return modes(.25,[f,f*1.62,f*2.41,f*3.9],[.045*size,.030*size,.018,.010],[1,.7,.45,.3+.3*hard])+bp(noise(.25),900,5200)*env(int(.25*R),.0006,.012+.006*hard)*1.1
def fall(y,t0,count,spread,size):   # une volée d'éclats qui retombent
    for k in range(count): t=t0+spread*rng.beta(1.3,2.2); add(y,stone(size*rng.uniform(.35,.9)),t,.10+.22*rng.random()*(1-(t-t0)/spread*.6))
# --- marteau-piqueur, en boucle parfaite (1 s = 16 coups) : sourd, doux aux oreilles
def hammer(rate,f0,L=1.0):
    y=np.zeros(int(R*L)); 
    for k in range(int(rate*L)):
        h=lp(noise(.09),1500)*env(int(.09*R),.001,.016)*.9+modes(.09,[f0,f0*2.3,f0*5.1],[.020,.012,.006],[1.2,.5,.25],.5)+bp(noise(.09),1800,4200)*env(int(.09*R),.0005,.006)*.35
        i=int(k/rate*R); idx=(i+np.arange(len(h)))%len(y); y[idx]+=h*rng.uniform(.86,1.0)
    return y
for i,(r,f) in enumerate([(16,96),(20,120),(13,78)]): save(f"tool_{i}",np.tile(hammer(r,f),3),.6,False)
def drill(f0,L=3.0):
    t=np.arange(int(R*L))/R; w=2*np.pi*f0*t; y=sum(np.sin(w*k+k)*a for k,a in [(1,.7),(2,.5),(3,.28),(5,.12)])*(1+.18*np.sin(2*np.pi*f0/4*t)); g=np.fft.irfft(np.fft.rfft(rng.standard_normal(len(t)))*np.exp(-((np.fft.rfftfreq(len(t),1/R)-700)/600)**2),len(t)); return lp(np.tile(y,2),900)[len(y):]+g/np.std(g)*.55*(1+.4*np.sin(2*np.pi*f0/3*t))
save("tool_3",drill(72),.55,False); save("tool_4",drill(48)+np.tile(hammer(8,60),3)*.5,.6,False)
# --- roche qui éclate
def burst(low,crack,count,size,L=1.1):
    y=n(L); add(y,lp(noise(.5),low)*env(int(.5*R),.002,.075),0,1.5); add(y,modes(.4,[low*.34,low*.55],[.10,.07],[1.3,.8],.6),0); add(y,bp(noise(.3),700,crack)*env(int(.3*R),.0008,.045),0,.9); add(y,bp(noise(.2),900,crack)*env(int(.2*R),.0005,.02),.045,.6); fall(y,.10,count,.65,size); return room(y,.45,.14)
for k in range(3): save(f"soft_{k+1}",burst(420+40*k,3600,11,.8))
for k in range(2): save(f"hard_{k+1}",burst(300+30*k,5200,16,1.15,1.3))
# --- cristal : la roche cède, puis des lames qui tintent (gamme douce)
def ting(f,d,k=1.): return modes(1.4,[f,f*2.76,f*5.40],[d,d*.45,d*.2],[k,.30*k,.10*k])
for j,b in enumerate([(1046.5,1318.5,1568.),(1174.7,1480.,1760.)]):
    y=n(1.7); add(y,burst(520,3200,6,.5,.9),0,.45); [add(y,ting(f,.42),.03+.055*i+.01*rng.random(),.42) for i,f in enumerate(b)]; [add(y,ting(b[i%3]*2*rng.uniform(.99,1.01),.16),.18+.06*i,.10) for i in range(6)]; save(f"crystal_{j+1}",room(y,.7,.2,6000))
y=n(1.5); add(y,burst(460,3000,7,.6,.9),0,.55); [add(y,modes(.6,[f,f*1.5,f*2.7],[.16,.10,.05],[1,.5,.25]),.05+.07*i,.32) for i,f in enumerate([660,880,784,1046])]; save("nugget",room(y,.5,.15,5000))
# --- un morceau qui tombe dans le wagonnet : bois creux
for k,f in enumerate([190,222,254]):
    y=n(.4); add(y,modes(.35,[f,f*2.1,f*3.3],[.050,.028,.014],[1,.55,.3]),0); add(y,bp(noise(.1),700,2600)*env(int(.1*R),.0006,.010),0,.7); save(f"cart_{k+1}",y,.6)
# --- wagonnet qui file, puis se vide
L=2.2; t=np.arange(int(R*L))/R; v=np.minimum(1,t/.5)*np.minimum(1,(L-t)/.25); rum=lp(noise(L),260)*2.6+bp(noise(L),500,1500)*.35; ph=np.cumsum(v)/R*9; y=rum*v*(1+.25*np.sin(2*np.pi*ph*3)); last=-1
for i in range(len(t)):
    if int(ph[i])!=last: last=int(ph[i]); add(y,modes(.2,[310,742,1290],[.03,.018,.01],[1,.5,.25])+lp(noise(.2),900)*env(int(.2*R),.001,.02),i/R,.9*max(.25,v[i])); add(y,modes(.2,[290,700],[.03,.016],[1,.4]),min(L-.2,i/R+.055),.6*max(.25,v[i]))
save("roll",room(y,.4,.12))
y=n(2.0); add(y,modes(.5,[210,440,660],[.07,.04,.02],[1,.5,.2]),0,.7); [add(y,stone(rng.uniform(.5,1.2)),.12+.75*rng.beta(1.4,1.8),.35+.4*rng.random()) for _ in range(46)]; add(y,lp(noise(1.0),700)*env(int(1.0*R),.12,.22),.12,.5); add(y,modes(.4,[160,330],[.09,.04],[1,.5]),1.35,.6); save("tip",room(y,.5,.16))
# --- coffre : loquet, charnière de bois, pluie de pierres
y=n(2.6); [add(y,modes(.2,[1450,2300,3500],[.02,.014,.01],[1,.6,.3]),a,.4) for a in (0,.06)]; m=int(.42*R); tt=np.arange(m)/R; f=150+110*tt/.42+22*np.sin(tt*34); cr=np.sign(np.sin(2*np.pi*np.cumsum(f)/R))*.5; add(y,bp(cr,300,1700)*np.sin(np.pi*tt/.42)*.45,.12); add(y,modes(.4,[180,390],[.08,.04],[1,.5]),.55,.7)
sc=[784,880,1046.5,1174.7,1318.5,1568,1760,2093]; [add(y,ting(sc[min(7,i//2)]*(1 if i%2 else 1.5),.26),.60+.065*i,.22) for i in range(16)]; save("chest",room(y,.9,.22,6500))
# --- os trouvé, os posé, squelette fini
y=n(1.8); [add(y,modes(.5,[f,f*2.8,f*5.2],[.11,.05,.02],[1,.35,.12]),.11*i,.6) for i,f in enumerate([392,523.3,659.3,784])]; add(y,ting(1568,.5),.46,.22); save("found",room(y,.7,.2,5000))
for k,f in enumerate([330,370,415,466,523]): y=n(.6); add(y,modes(.5,[f,f*2.76,f*5.1],[.075,.03,.012],[1,.45,.2]),0); add(y,lp(noise(.1),1400)*env(int(.1*R),.001,.012),0,.5); save(f"bone_{k+1}",room(y,.4,.12),.65)
y=n(4.2); [add(y,modes(.6,[f,f*2.76,f*5.1],[.12,.05,.02],[1,.4,.15]),.085*i,.42) for i,f in enumerate([261.6,293.7,329.6,392,440,523.3,587.3,659.3,784,880,1046.5])]
for fs,a in (([261.6,392,523.3,659.3],1.05),([349.2,440,523.3,698.5],1.55),([392,523.3,659.3,784,1046.5],2.05)): [add(y,modes(2.0,[f,f*2,f*3],[.75,.35,.15],[1,.4,.15])*np.minimum(1,np.arange(int(2.0*R))/R/.012),a,.26) for f in fs]
[add(y,ting(f,.7),2.15+.09*i,.14) for i,f in enumerate([1568,2093,2637,3136])]; save("whole",room(y,1.1,.24,5500))
# --- le passage s'ouvre
y=n(2.4); add(y,lp(noise(1.8),190)*env(int(1.8*R),.10,.45),0,3.2); add(y,burst(300,4200,26,1.3,1.8),.18,1.); add(y,burst(240,3200,20,1.5,1.6),.42,.8); save("open",room(y,.8,.2))
