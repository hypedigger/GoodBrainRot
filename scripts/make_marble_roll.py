# Roulement d'une bille : chocs minuscules et serrés de la bille sur le grain (excitation), qui font sonner la matière (modes amortis).
import numpy as np, sys, os
from scipy.signal import lfilter, butter, sosfilt
SR=44100; rng=np.random.default_rng(5); HERE=os.path.dirname(os.path.abspath(__file__))
def mode(x,f,t60,g):
    r=10**(-3/(t60*SR)); w=2*np.pi*f/SR; return g*lfilter([np.sin(w)*(1-r)*4],[1,-2*r*np.cos(w),r*r],x)
def excite(n,rate,rough):
    x=np.zeros(n); k=rng.random(n)<rate/SR; x[k]=rng.gamma(1.2,0.5,k.sum())*rng.choice([-1,1],k.sum()); hiss=rng.standard_normal(n); s=butter(2,[250,2600],'bandpass',fs=SR,output='sos'); return x+rough*sosfilt(s,hiss)
KIND={ # densité des chocs, frottement, modes (Hz, s, gain), passe-bas
 'wood':(900,.10,[(210,.09,1.),(395,.07,.8),(640,.05,.55),(1080,.035,.32),(1720,.02,.16)],2600),
 'metal':(700,.05,[(720,.20,.35),(1430,.24,.35),(2380,.20,.24),(3650,.14,.14),(240,.06,.7)],5200),
 'glass':(620,.05,[(980,.10,.40),(1870,.09,.40),(3050,.07,.24),(330,.05,.7)],4800)}
def loop(kind,sec=3.):
    rate,rough,modes,lp=KIND[kind]; n=int(sec*SR); f=int(.5*SR); x=excite(n+f+SR//2,rate,rough); y=sum(mode(x,*m) for m in modes); y=sosfilt(butter(3,lp,'low',fs=SR,output='sos'),y); y=sosfilt(butter(2,90,'high',fs=SR,output='sos'),y)[SR//2:]
    e=np.sqrt(np.convolve(y*y,np.ones(4410)/4410,'same'))+1e-9; y=y/e**.5; a=np.linspace(0,1,f); y[:f]=y[:f]*np.sqrt(a)+y[n:n+f]*np.sqrt(1-a); y=y[:n]; return y/np.sqrt((y*y).mean())*.11
def save(p,y):
    import wave
    w=wave.open(p,'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((np.clip(y,-1,1)*32000).astype('<i2').tobytes()); w.close()
if __name__=='__main__':
    L={k:loop(k) for k in KIND}
    for k,v in L.items(): save(f'{HERE}/mb_roll_{k}.wav',v)
    # écoute : pour chaque matière, la bille accélère puis ralentit, comme dans le jeu (hauteur et force suivent la vitesse)
    out=[]
    for k in ('wood','metal','glass'):
        n=int(4.5*SR); t=np.arange(n)/SR; v=1+7*np.sin(np.pi*np.clip(t/4.5,0,1))**1.3; rate=.7+.09*v; pos=np.cumsum(rate)%len(L[k]); y=np.interp(pos,np.arange(len(L[k])),L[k])*(.05+.045*v)*2.2; fade=np.minimum(1,np.minimum(t/.15,(4.5-t)/.3)); out+= [y*fade,np.zeros(int(.6*SR))]
    save(f'{HERE}/ecoute.wav',np.concatenate(out))
