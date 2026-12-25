"""second batch: retakes + 3D"""
import job_ref as R, job_3d as D, os, cv2, numpy as np
from comfy import *
def shot(k,seed,bg,d,skin,w=1024,h=1024):
    o=f".tmp/musee/ref/{k}_{seed}.png"
    if not os.path.exists(o): zimage(R.S.format(bg=bg,d=d,skin=skin),o,w,h,seed=seed)
def retakes():
    for s in (51,52): shot("croc",s,"light blue","A complete adult Nile crocodile standing high on its four short legs, side three-quarter view, very long body, the very long tapering tail as long as the body is entirely visible and perfectly straight, long narrow snout, mouth closed","olive-grey armoured scales with rows of raised scutes on the back and tail")
    for s in (51,52): shot("blue",s,"white","A blue whale, Balaenoptera musculus, side three-quarter view, extremely long slender streamlined torpedo body, perfectly smooth broad flat U-shaped head without any bumps, short pointed grey pectoral flippers, tiny dorsal fin far back, thin tail stock and wide flukes, mouth closed, long parallel throat grooves","pale mottled blue-grey smooth skin")
    for s in (51,52): shot("carb",s,"white","A small generic compact hatchback car like an unbranded 3D concept, five doors, closed smooth front panel without any emblem, no logo, no badge, blank white plate, three-quarter front view, dark windows, wheels straight","matte teal paint")
    for s in (51,52): shot("eagleb",s,"light blue","A bald eagle gliding seen from the front and slightly above, both very long wings spread perfectly flat and horizontal to the left and to the right, symmetrical, separated fingered primary feathers, white fanned tail visible behind, legs tucked, yellow beak closed","dark brown plumage, white head and white tail")
SK="Extreme macro photograph, seen exactly from the front, perfectly flat even light, uniform pattern filling the whole frame edge to edge, everything in sharp focus, neutral grey tones: {d}"
SKIN={"elephant":"elephant skin, dense network of fine deep wrinkles and cracks forming small irregular polygons","scales":"lizard skin, small rounded irregular pebbly scales of slightly different sizes, thin dark gaps","croc":"crocodile flank skin, rounded square armoured scales in soft rows with folds between them","hair":"very short dense animal coat of a horse, fine straight hairs all lying vertically downwards, hair by hair detail","feather":"small dense overlapping bird body feathers all pointing downwards, fine barbs visible","whale":"whale skin, smooth rubbery with fine scratches, tiny pits and faint thin lines"}
def skins():
    for k,d in SKIN.items():
        for s in (61,62):
            o=f".tmp/musee/ref/s_{k}_{s}.png"
            if not os.path.exists(o): zimage(SK.format(d=d),o,1024,1024,seed=s)
def views():
    for s in (71,72):
        o=f".tmp/musee/ref/p_aerial_{s}.png"
        if not os.path.exists(o): zimage("Ultra wide panoramic aerial photograph taken from high in the sky at the altitude of a flying bird, horizon exactly in the middle and level, far below a wide forested valley with a turquoise river and a lake, distant snowy mountain range along the horizon, clear morning light, light haze, blue sky with a few thin clouds, nothing in the foreground, no animal, no human, no aircraft, no text",o,2048,1024,seed=s)
def meshes(lst):
    for l in lst:
        try: D.make(l[0],f".tmp/musee/ref/{l[1]}.png",seed=l[2] if len(l)>2 else 42,up=1024,faces=l[3] if len(l)>3 else 40000)
        except Exception as e: print("3D",l,repr(e)[:500],flush=True)
def main(part="a"):
    json.dump(get("/object_info"),open(".tmp/musee/object_info.json","w"))
    if part=="a": skins(); views(); retakes(); meshes([("elephant","elephant_11"),("lion","lion_11"),("giraffe","giraffe_12"),("polar_bear","polar_bear_12"),("horse","horse_12"),("humpback","whale_11")])
    if part=="b": meshes([("child","child_12",42,16000),("car","carb_51",42,16000),("trex","trex_13"),("brachio","brachio_13"),("gorilla","gorilla_13"),("penguin","penguin_12"),("shark","shark_11"),("crocodile","crocodile_12"),("turtle","turtle_13"),("eagle","eagleb_52"),("eagle2","eagle_13"),("horse_o","horse_o_11")])
    if part=="c":
        for s_ in (81,82): shot("lionb",s_,"light blue","An adult male African lion walking, seen in three-quarter front view, head, neck and body all pointing in exactly the same direction, looking straight ahead past the camera, all four legs visible and separated, full golden brown mane with darker brown lower part, mouth clearly half open showing tongue and teeth, tail hanging down with a dark tuft","short tawny fur and dense mane")
        for s_ in (81,82): shot("crocb",s_,"light blue","A full grown Nile crocodile photographed from a drone directly overhead, whole animal, snout at the bottom left corner of the picture, very long straight tail ending in a thin tip at the top right corner, body perfectly straight like a ruler, four short legs on the sides","olive armoured scales with rows of raised scutes on the back and tail")
        meshes([("lion_o","lion_o_12"),("lionb","lionb_81"),("trex_o","trex_o_11"),("lionb2","lionb_82"),("crocb","crocb_81"),("lion13","lion_13")])
    if part=="d": 
        shot("gorillab",81,"light blue","An adult male silverback mountain gorilla standing on all fours on its knuckles, seen in three-quarter front view, body and head pointing in the same direction, big heavy brow, flat wide nose, short dense black fur with a silver back, all four limbs visible and separated","short dense black fur, silver back")
        meshes([("gorilla2","gorilla_12"),("gorilla3","gorilla_o_12"),("gorillab","gorillab_81")])
