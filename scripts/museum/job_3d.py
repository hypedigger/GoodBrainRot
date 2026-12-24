from comfy import *
from PIL import Image
import numpy as np
from scipy import ndimage as nd
def cutout(src,dst,tol=26):
    """plain background -> black background + alpha, cropped square"""
    a=np.asarray(Image.open(src).convert("RGB")).astype(np.float32); H,W=a.shape[:2]
    b=np.concatenate([a[:12].reshape(-1,3),a[:,:12].reshape(-1,3),a[:,-12:].reshape(-1,3)]); med=np.median(b,0)
    # smooth background model (gradient)
    yy,xx=np.mgrid[0:H,0:W]/1024.; F=np.stack([np.ones_like(xx),xx,yy,xx*yy,xx*xx,yy*yy],-1)
    m=np.zeros((H,W),bool); m[:14]=1; m[:,:14]=1; m[:,-14:]=1; m&=np.abs(a-med).max(-1)<40
    for _ in range(3):
        c=np.linalg.lstsq(F[m],a[m],rcond=None)[0]; bg=F@c; d=np.abs(a-bg).max(-1); near=d<tol; lab,_n=nd.label(near); e=set(np.unique(np.concatenate([lab[0],lab[:,0],lab[:,-1],lab[-1]])))-{0}; m=np.isin(lab,list(e))
    # holes fully enclosed between legs that have the background colour
    sizes=nd.sum(near,lab,range(1,_n+1)); big=[i+1 for i,s in enumerate(sizes) if s>150 and i+1 not in e and d[lab==i+1].mean()<tol*.35]; m|=np.isin(lab,big)
    fg=~m; lab,k=nd.label(fg); s=nd.sum(fg,lab,range(1,k+1)); fg=np.isin(lab,[i+1 for i,q in enumerate(s) if q>0.02*max(s)]); fg=nd.binary_erosion(fg,iterations=1)
    al=nd.gaussian_filter(fg.astype(np.float32),0.8); al=np.clip((al-.35)/.5,0,1)*255
    ys,xs=np.where(al>40); cx,cy=(xs.min()+xs.max())/2,(ys.min()+ys.max())/2; r=int(max(np.ptp(xs),np.ptp(ys))*.55)
    o=Image.fromarray(np.dstack([a*(al[...,None]/255),al]).astype(np.uint8)); o=o.crop((int(cx-r),int(cy-r),int(cx+r),int(cy+r))).resize((1024,1024),Image.LANCZOS)
    rgb=Image.new("RGB",o.size); rgb.paste(o.convert("RGB")); rgb.save(dst); o.getchannel("A").save(dst.replace(".png","_a.png")); return dst
def wf(img,seed=42,res=1024,faces=40000,tex=2048,up=1024,name="x"):
    n=upload(img); I=lambda c,**k:{"class_type":c,"inputs":k}
    return {"im":I("LoadImage",image=n),"cv":I("CLIPVisionLoader",clip_name="dino_v3_L_naf_fp32.safetensors"),"sv":I("VAELoader",vae_name="trellis_2_shape_vae_bf16.safetensors"),"tv":I("VAELoader",vae_name="trellis_2_texture_vae_bf16.safetensors"),
    "un":I("UNETLoader",unet_name="trellis_2_int8_convrot.safetensors",weight_dtype="default"),
    "co":I("Trellis2Conditioning",clip_vision_model=["cv",0],image=["im",0]),
    "c1":I("CFGOverride",model=["un",0],cfg=1.0,start_percent=0.667,end_percent=1.0),"r1":I("RescaleCFG",model=["c1",0],multiplier=0.7),"m1":I("ModelSamplingSD3",model=["r1",0],shift=5.0),
    "c2":I("CFGOverride",model=["un",0],cfg=1.0,start_percent=0.769,end_percent=1.0),"r2":I("RescaleCFG",model=["c2",0],multiplier=0.5),
    "l0":I("EmptyTrellis2LatentStructure",batch_size=1),
    "k0":I("KSampler",model=["m1",0],seed=seed,steps=16,cfg=7.5,sampler_name="euler",scheduler="normal",positive=["co",0],negative=["co",1],latent_image=["l0",0],denoise=1.0),
    "vs":I("VaeDecodeStructureTrellis2",samples=["k0",0],vae=["sv",0],resolution="32"),
    "s1":I("Trellis2ShapeStage",positive=["co",0],negative=["co",1],voxel=["vs",0]),
    "k1":I("KSampler",model=["r2",0],seed=seed,steps=16,cfg=7.5,sampler_name="euler",scheduler="normal",positive=["s1",0],negative=["s1",1],latent_image=["s1",2],denoise=1.0),
    "up":I("Trellis2UpsampleStage",positive=["s1",0],negative=["s1",1],shape_latent=["k1",0],vae=["sv",0],target_resolution=up),
    "k2":I("KSampler",model=["r2",0],seed=seed,steps=12,cfg=7.5,sampler_name="euler",scheduler="simple",positive=["up",0],negative=["up",1],latent_image=["up",2],denoise=1.0),
    "ds":I("VaeDecodeShapeTrellis",samples=["k2",0],vae=["sv",0]),
    "ts":I("Trellis2TextureStage",positive=["up",0],negative=["up",1],shape_latent=["k2",0]),
    "k3":I("KSampler",model=["un",0],seed=seed,steps=12,cfg=1.0,sampler_name="euler",scheduler="normal",positive=["ts",0],negative=["ts",1],latent_image=["ts",2],denoise=1.0),
    "dt":I("VaeDecodeTextureTrellis",samples=["k3",0],vae=["tv",0],shape_subdivides=["ds",1]),
    "re":I("RemeshMesh",mesh=["ds",0],resolution=768,sign_mode="solid",**{"sign_mode.fill":20.0,"sign_mode.qef":False},band=1.0,project_back=0.0,fix_poles=False,smooth_iters=2,drop_small_components=0.01,precluster_max_verts=20000000),
    "de":I("DecimateMesh",mesh=["re",0],target_face_count=faces,placement_mode="midpoint"),
    "sm":I("MeshSmoothNormals",mesh=["de",0],crease_angle=180.0),
    "uw":I("UnwrapMesh",mesh=["sm",0],segmenter="pec",resolution=tex,padding=2,weld_distance=0.0002),
    "bt":I("BakeTextureFromVoxel",mesh=["uw",0],voxel_colors=["dt",0],texture_size=tex,reference_mesh=["ds",0]),
    "bn":I("BakeNormalMapFromMesh",low_poly=["uw",0],high_poly=["re",0],resolution=tex,cage_distance=0.05,ignore_backfaces=True),
    "at":I("ApplyTextureToMesh",mesh=["uw",0],base_color=["bt",0],metallic=["bt",1],roughness=["bt",2],normal_map=["bn",0]),
    "sg":I("SaveGLB",mesh=["at",0],filename_prefix="Brainrot/_a_trier/musee_"+name)}

import os
def make(name,ref,seed=42,**k):
    """k: res, faces, tex, up"""
    out=f".tmp/musee/mesh/{name}.glb"
    if os.path.exists(out): return
    c=cutout(ref,f".tmp/musee/ref/_{name}.png"); print(name,end="",flush=True); o=run(wf(c,seed=seed,name=name,**k))
    if o is None: return
    for q in o.values():
        for key,l in q.items():
            for f in l:
                if isinstance(f,dict) and str(f.get("filename","")).endswith(".glb"): open(out,"wb").write(view(f)); print("   saved",out,os.path.getsize(out))
def main(listfile):
    json.dump(get("/object_info"),open(".tmp/musee/object_info.json","w"))
    for l in open(listfile):
        p=l.split()
        if not p or p[0].startswith("#"): continue
        k={a.split("=")[0]:int(a.split("=")[1]) for a in p[2:]}
        try: make(p[0],p[1],**k)
        except Exception as e: print("FAIL",p[0],repr(e)[:500],flush=True)
