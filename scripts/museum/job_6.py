"""better faces: finer 3D (1536) for lion, crocodile, horse ; two possible replacements, tiger and rhinoceros"""
import comfy,os,time,job_ref as R,job_3d as D
def shot(k,seed,bg,d,skin):
    o=f".tmp/musee/ref/{k}_{seed}.png"
    if not os.path.exists(o): comfy.zimage(R.S.format(bg=bg,d=d,skin=skin),o,1024,1024,seed=seed)
def main():
    t=time.time()
    for s in (201,202): shot("tiger",s,"light blue","An adult male Bengal tiger standing still, three-quarter front view, all four legs visible and separated, head up looking straight at the camera, mouth closed, long striped tail hanging down","short orange fur with black stripes, white cheeks and belly")
    for s in (201,202): shot("rhino",s,"light blue","An adult white rhinoceros standing still, three-quarter front view, all four legs visible and separated, head held level, two horns, wide square mouth closed, ears up","thick grey folded skin with fine wrinkles")
    for name,ref,up in (("lion_f","lion_12",1536),("tiger_a","tiger_201",1536),("croc_f","crocodile_11",1536),("horse_f","horse_13",1536),("rhino_a","rhino_201",1536),("tiger_b","tiger_202",1536),("lion_g","lion_11",1536)):
        if time.time()-t>27*60: print("time is up before",name); break
        a=time.time()
        try: D.make(name,f".tmp/musee/ref/{ref}.png",up=up)
        except Exception as e: print("failed",name,e,flush=True)
        print(name,round(time.time()-a),"s",flush=True)
