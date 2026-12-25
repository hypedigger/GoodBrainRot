"""Starts a private ComfyUI, runs queued jobs, stops it. usage: python comfy.py jobs_module"""
import json,time,subprocess,urllib.request,urllib.parse,urllib.error,sys,os,uuid,importlib
sys.stdout.reconfigure(encoding="utf-8",errors="replace")
PORT=8193; API=f"http://127.0.0.1:{PORT}"
H=os.path.expanduser("~"); B=H+r"\Documents\ComfyUI"
def post(p,d):
    r=urllib.request.Request(API+p,data=json.dumps(d).encode(),headers={"Content-Type":"application/json"})
    try: return json.loads(urllib.request.urlopen(r,timeout=60).read() or b"{}")
    except urllib.error.HTTPError as e: print("HTTP",e.code,e.read()[:3000].decode("utf-8","replace")); raise
def get(p): return json.loads(urllib.request.urlopen(API+p,timeout=60).read())
def view(f): return urllib.request.urlopen(API+"/view?"+urllib.parse.urlencode({"filename":f["filename"],"subfolder":f.get("subfolder",""),"type":f.get("type","output")}),timeout=300).read()
def upload(path):
    n=f"mu_{uuid.uuid4().hex[:8]}.png"; b=uuid.uuid4().hex
    body=(f'--{b}\r\nContent-Disposition: form-data; name="image"; filename="{n}"\r\nContent-Type: image/png\r\n\r\n').encode()+open(path,"rb").read()+f"\r\n--{b}--\r\n".encode()
    return json.loads(urllib.request.urlopen(urllib.request.Request(API+"/upload/image",data=body,headers={"Content-Type":f"multipart/form-data; boundary={b}"}),timeout=60).read())["name"]
def run(wf,timeout=1500):
    t=time.time(); pid=post("/prompt",{"prompt":wf})["prompt_id"]
    while time.time()-t<timeout:
        time.sleep(1.5); h=get(f"/history/{pid}")
        if pid in h:
            e=h[pid]; s=e.get("status",{})
            if s.get("status_str")=="error": print("ERR",str([m for m in s["messages"] if m[0]=="execution_error"][:1])[:2500],flush=True); return None
            print(f"  {time.time()-t:.0f}s",flush=True); return e["outputs"]
    print("TIMEOUT"); return None
def server():
    log=open(".tmp/musee/comfy.log","w",encoding="utf-8")
    p=subprocess.Popen([B+r"\.venv\Scripts\python.exe",H+r"\AppData\Local\Comfy-Desktop\ComfyUI-Installs\ComfyUI\ComfyUI\main.py","--listen","127.0.0.1","--port",str(PORT),"--base-directory",B,"--disable-all-custom-nodes"],stdout=log,stderr=log,creationflags=0x08000000)
    for _ in range(150):
        try: get("/system_stats"); return p
        except Exception: time.sleep(1)
        if p.poll() is not None: raise SystemExit("comfy died")
    raise SystemExit("comfy never ready")
def zimage(prompt,out,w=1024,h=1024,seed=1,steps=9,init=None,denoise=1.0):
    wf={"1":{"class_type":"UNETLoader","inputs":{"unet_name":"z_image_turbo_bf16.safetensors","weight_dtype":"default"}},"2":{"class_type":"CLIPLoader","inputs":{"clip_name":"qwen_3_4b.safetensors","type":"stable_diffusion","device":"default"}},"3":{"class_type":"VAELoader","inputs":{"vae_name":"zImageTurbo_vae.safetensors"}},
     "4":{"class_type":"CLIPTextEncode","inputs":{"clip":["2",0],"text":prompt}},"5":{"class_type":"CLIPTextEncode","inputs":{"clip":["2",0],"text":"text, watermark, blurry"}},"6":{"class_type":"EmptySD3LatentImage","inputs":{"width":w,"height":h,"batch_size":1}},
     "7":{"class_type":"KSampler","inputs":{"model":["1",0],"positive":["4",0],"negative":["5",0],"latent_image":["6",0],"seed":seed,"steps":steps,"cfg":1.0,"sampler_name":"euler","scheduler":"simple","denoise":denoise}},"8":{"class_type":"VAEDecode","inputs":{"samples":["7",0],"vae":["3",0]}},"9":{"class_type":"SaveImage","inputs":{"images":["8",0],"filename_prefix":"Brainrot/_a_trier/gbr_musee"}}}
    if init: n=upload(init); wf["10"]={"class_type":"LoadImage","inputs":{"image":n}}; wf["11"]={"class_type":"VAEEncode","inputs":{"pixels":["10",0],"vae":["3",0]}}; wf["7"]["inputs"]["latent_image"]=["11",0]
    print(out,end="",flush=True); o=run(wf)
    if o: open(out,"wb").write(view(o["9"]["images"][0]))
if __name__=="__main__":
    p=server(); print("pid",p.pid,flush=True); t=time.time()
    try:
        sys.path.insert(0,".tmp/musee"); importlib.import_module(sys.argv[1]).main(*sys.argv[2:])
    finally:
        subprocess.run(["taskkill","/PID",str(p.pid),"/T","/F"],capture_output=True); print(f"stopped after {time.time()-t:.0f}s")
