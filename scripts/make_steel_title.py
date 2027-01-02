"""Le titre de « Dino aux trousses » : l'acier griffé.

Le dessin de chaque langue vient de Z-Image Turbo, sur un fond gris uni. Ici on détoure les lettres, on les repose sur une
tranche d'acier sombre, et on sort la braise des entailles à part, pour qu'elle batte dans l'appli.
    python scripts/make_steel_title.py --from DOSSIER [--res app/src/main/res]     (DOSSIER/fr.png, en.png, it.png, es.png, ru.png)
"""
import argparse
from pathlib import Path
import cv2
import numpy as np
from PIL import Image
from scipy import ndimage as nd


def cut(path):
    im=np.array(Image.open(path).convert('RGB')).astype(np.float32); H,W=im.shape[:2]
    # le fond, estimé par les bords et une surface lisse
    yy,xx=np.mgrid[0:H,0:W].astype(np.float32); edge=np.zeros((H,W),bool); edge[:90]=edge[-120:]=True; edge[:,:70]=edge[:,-70:]=True
    A=np.stack([np.ones_like(xx),xx/W,yy/H,(xx/W)**2,(yy/H)**2,xx*yy/W/H],-1); bg=np.stack([(A@np.linalg.lstsq(A[edge][::7],im[...,c][edge][::7],rcond=None)[0]) for c in range(3)],-1)
    lum=im.mean(-1); lb=bg.mean(-1); sat=im.max(-1)-im.min(-1); d=lum-lb
    fg=(d>16)|(sat>34)
    fg=nd.binary_closing(fg,iterations=2)
    # les trous : les contrepoinçons restent (fond gris ou ombre), les fissures noires entrent
    lab,n=nd.label(~fg); size=nd.sum(np.ones_like(lab),lab,range(1,n+1)); 
    for k in range(1,n+1):
        q=lab==k
        if size[k-1]<170 or (size[k-1]<2600 and np.median(lum[q])<26): fg[q]=True
    lab,n=nd.label(fg); size=nd.sum(fg,lab,range(1,n+1)); keep=np.isin(lab,[k for k in range(1,n+1) if size[k-1]>260]); 
    a=cv2.GaussianBlur(keep.astype(np.float32),(0,0),.9); a=np.clip((a-.45)*2.6+.1,0,1)*(a>.3)
    r,g,b=im[...,0],im[...,1],im[...,2]; fire=np.clip((r-b-70)/90,0,1)*np.clip((r-150)/60,0,1)*keep
    return im,a,fire

def thick(a,fire,im,depth=15,line=3):
    """Repose les lettres sur une tranche d'acier sombre, nette, puis un liseré et une ombre : image prémultipliée, opacité, lueur."""
    H,W=a.shape; hard=nd.binary_opening(a>.5,iterations=1)|(a>.5); z=np.full((H,W),-1.,np.float32)
    for k in range(depth,0,-1):
        M=np.array([[1,0,0],[0,1,k]],np.float32); m=cv2.warpAffine(a,M,(W,H)); z[m>.5]=k/depth
    body=np.maximum(a,cv2.GaussianBlur((z>0).astype(np.float32),(0,0),.8)); smooth=cv2.GaussianBlur(body,(0,0),2.2); smooth=np.clip((smooth-.42)*3+.1,0,1); body=np.maximum(a,smooth)
    rim=cv2.GaussianBlur(cv2.dilate(body,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(line*2+1,)*2)),(0,0),.9); sh=np.clip(cv2.GaussianBlur(cv2.dilate(rim,np.ones((7,7),np.uint8)),(0,0),11)*.8,0,1); sh=np.roll(sh,5,0)
    t=np.clip(z,0,1); side=np.stack([46-26*t,50-28*t,58-32*t],-1); o=np.zeros((H,W,3),np.float32); al=np.zeros((H,W),np.float32)
    def over(c,k):
        nonlocal o,al; o=c*k[...,None]+o*(1-k[...,None]); al=k+al*(1-k)
    over(np.zeros(3,np.float32),sh); over(np.array([9,10,13],np.float32),rim); over(side,body); over(im,a); return o,al


if __name__ == "__main__":
    p = argparse.ArgumentParser(); p.add_argument("--from", dest="src", required=True); p.add_argument("--res", default="app/src/main/res"); o = p.parse_args(); W = 1200
    for l in ("fr", "en", "it", "es", "ru"):
        im, a, fire = cut(Path(o.src) / f"{l}.png"); c, al = thick(a, fire, im); ys, xs = np.where(al > .02); box = np.s_[ys.min():ys.max() + 1, xs.min():xs.max() + 1]; c = np.where(al[..., None] > 1e-3, c / np.maximum(al, 1e-3)[..., None], 0)
        rgba = np.dstack([np.clip(c, 0, 255), al * 255]).astype(np.uint8)[box]; H = round(rgba.shape[0] * W / rgba.shape[1]); d = Path(o.res) / ("drawable-nodpi" if l == "en" else f"drawable-{l}-nodpi")
        Image.fromarray(rgba).convert("RGBa").resize((W, H), Image.LANCZOS).convert("RGBA").save(d / "logo_dino.webp", quality=90, method=6)
        g = np.clip(fire + .55 * cv2.GaussianBlur(fire, (0, 0), 9) + .9 * cv2.GaussianBlur(fire, (0, 0), 26), 0, 1); hot = np.clip(fire + .3 * cv2.GaussianBlur(fire, (0, 0), 6), 0, 1)[..., None]; col = np.array([255, 112, 26]) * (1 - hot) + np.array([255, 206, 96]) * hot
        Image.fromarray(np.dstack([col, g * 255]).astype(np.uint8)[box]).resize((W // 2, H // 2), Image.LANCZOS).save(d / "logo_dino_glow.webp", quality=85, method=6); print(l, (W, H))
