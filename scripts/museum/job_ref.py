from comfy import *
S="Full body wildlife reference photograph, isolated on a plain uniform {bg} studio background, nothing else in the picture, no ground, no shadow. {d}. Soft, even, diffuse overcast light, no cast shadows, no highlights, sharp focus everywhere, extremely detailed natural {skin}, anatomically accurate, whole animal inside the frame with margin."
A={
"elephant":("light blue","An adult African bush elephant standing still on straight legs, three-quarter front view seen from its left, all four legs visible and separated, trunk hanging straight down in front, large ears half spread away from the head, two medium curved ivory tusks, mouth closed, thin tail","wrinkled grey-brown skin"),
"giraffe":("light blue","An adult reticulated giraffe standing still, three-quarter front view, all four long legs straight and separated, neck upright, head looking forward, ears out, mouth closed","short coat with crisp polygonal chestnut patches and cream lines"),
"lion":("light blue","An adult male African lion standing still, three-quarter front view, all four legs visible and separated, head up looking forward, full golden brown mane, mouth closed, tail hanging down with a dark tuft","short tawny fur and dense mane"),
"polar_bear":("dark blue","An adult polar bear standing on all fours, three-quarter front view, all four legs visible and separated, long neck, head forward, mouth closed, small round ears","creamy white fur"),
"whale":("white","A blue whale seen in three-quarter side view, body perfectly straight and horizontal, long pectoral flippers slightly spread, small dorsal fin far back, wide horizontal tail flukes, mouth closed, long throat grooves","mottled blue-grey skin"),
"humpback":("white","A humpback whale swimming, three-quarter front view from slightly above, body straight and horizontal, very long white pectoral flippers spread out to both sides, knobbly head, small dorsal fin far back, wide tail flukes, mouth closed, long throat grooves","dark blue-black skin with white patches and bumps"),
"shark":("white","A great white shark swimming, three-quarter front view, body straight and horizontal, pectoral fins spread, tall triangular dorsal fin, crescent tail, mouth slightly closed","dark grey back and white belly with a sharp border"),
"crocodile":("light blue","A Nile crocodile standing on its four short legs, three-quarter front view from slightly above, body and tail perfectly straight, mouth closed","olive armoured scales with rows of raised scutes on the back and tail"),
"horse":("light blue","A bay horse standing square, three-quarter front view, all four legs straight, visible and separated, black mane and long black tail, ears forward, mouth closed, no saddle, no bridle","glossy bay coat"),
"penguin":("light green","An adult emperor penguin standing upright, three-quarter front view, flippers slightly away from the body, head looking forward, yellow-orange neck patches, white belly, black feet with claws","dense short plumage"),
"gorilla":("light blue","An adult silverback mountain gorilla standing on all fours, knuckle walking pose, three-quarter front view, arms straight, all four limbs visible and separated, head looking forward, mouth closed","thick black fur with a silver-grey saddle, bare black face"),
"eagle":("light blue","A bald eagle gliding in the air, three-quarter front view, both wings fully spread horizontally and symmetrical with separated primary feathers, tail fanned, legs tucked, yellow beak closed","dark brown plumage, white head and white tail"),
"turtle":("white","A green sea turtle swimming, three-quarter front view from slightly above, both long front flippers spread out symmetrically, hind flippers behind, head forward, mouth closed","olive-brown scaled skin, patterned shell with clear scutes"),
"trex":("light blue","A scientifically accurate adult Tyrannosaurus rex, horizontal body with the tail held straight out behind, standing on two strong separated legs, three-quarter front view, two tiny arms with two fingers, mouth closed with lips, realistic museum quality palaeoart","scaly brown and dark olive skin"),
"brachio":("light blue","A scientifically accurate adult Brachiosaurus, four column legs, front legs longer than the back legs, shoulders high, very long neck raised at 45 degrees, small head, short straight tail held off the ground, three-quarter front view, all four legs visible and separated, realistic museum quality palaeoart","elephant-like grey-green skin with subtle scales"),
"child":("light green","A six year old child standing straight, relaxed, arms slightly away from the body, three-quarter front view, short brown hair, friendly calm neutral face, plain mustard yellow t-shirt, blue jeans, white sneakers, full body from head to toes","skin and cotton fabric"),
"car":("white","A modern compact family hatchback car, five doors, generic design with no logo, no badge and blank licence plate, three-quarter front view, dark windows, wheels straight","deep red matte paint"),
}
for k,a,b in (("lion","mouth closed","mouth clearly half open showing tongue and teeth"),("crocodile","mouth closed","long jaws clearly half open showing the teeth and pale inside of the mouth"),("trex","mouth closed with lips","jaws clearly half open showing teeth and tongue"),("horse","mouth closed","mouth slightly open showing teeth"),("polar_bear","mouth closed","mouth half open showing teeth and tongue"),("gorilla","mouth closed","mouth slightly open")):
    x=A[k]; A[k+"_o"]=(x[0],x[1].replace(a,b),x[2])
def main(*only):
    json.dump(get("/object_info"),open(".tmp/musee/object_info.json","w"))
    for k,(bg,d,skin) in A.items():
        if only and k not in only: continue
        for s in ((11,12) if k.endswith("_o") else (11,12,13)): zimage(S.format(bg=bg,d=d,skin=skin) if k not in("car","child") else S.format(bg=bg,d=d,skin=skin).replace("wildlife ","").replace("animal","subject"),f".tmp/musee/ref/{k}_{s}.png",seed=s)
P="Ultra wide panoramic landscape photograph, {d}. Horizon exactly in the middle of the picture and perfectly level, seen from standing eye height, empty flat open foreground, no animal, no human, no building, natural soft colours, slight atmospheric haze, wildlife film location, no text."
PANO={
"savanna":"African savannah in the late afternoon, golden dry grass, scattered umbrella acacia trees in the distance, faint blue hills, warm low sun outside the frame, big soft clouds",
"kopje":"African plain at golden hour, short golden grass, distant granite boulders and a few acacia trees, long warm light, pale orange sky",
"ice":"Arctic sea ice, flat snow field, distant blue icebergs and pressure ridges, low pale sun, soft pink and blue sky",
"antarctic":"Antarctic coast, flat snow, distant white cliffs of an ice shelf and a strip of dark blue sea, clear cold light, blue sky with thin clouds",
"river":"African river bank, brown calm water on the far side, reeds, fig trees and papyrus in the distance, warm light, hazy sky",
"meadow":"green spring meadow in Normandy, distant hedges, oaks and gentle hills, wildflowers, soft morning light, blue sky with small clouds",
"jungle":"African mountain rainforest clearing, dense green vegetation wall, tall trees with moss and lianas, light mist, soft light falling through leaves",
"mountain":"high mountain valley seen from high in the air at the height of the peaks, forested slopes and a lake far below, snowy summits, morning light, blue sky with clouds",
"cretaceous":"prehistoric floodplain, tree ferns, araucaria conifers and cycads in the distance, volcano far away, warm hazy light, big sky",
}
UND={
"ocean":"Underwater photograph of the open deep blue ocean, only water, bright turquoise glow of the surface far above, light rays, dark blue depth below, smooth gradient, nothing else, no fish, no human, no text",
"hall":P.format(d="inside the great hall of a natural history museum, tall stone arches and columns on both sides, high glass roof, soft daylight, warm sandstone walls, polished pale stone floor, completely empty hall").replace("landscape photograph","interior photograph"),
"reef":"Underwater photograph, clear turquoise tropical sea, sandy bottom and coral reef far in the distance fading into blue haze, light rays from the surface, no fish, no human, no text",
}
G="Seamless tileable texture photograph, seen exactly from above, flat even light, no shadow, no object, uniform detail everywhere: {d}"
GR={"g_hall":"pale polished limestone floor slabs, subtle joints, museum floor","g_savanna":"dry reddish African earth with sparse flattened golden grass, small stones","g_snow":"wind packed snow surface with very fine ripples and crystals, white","g_mud":"brown river bank mud, slightly cracked, small pebbles, a few dead leaves","g_meadow":"short green meadow grass with a few clovers and tiny flowers","g_jungle":"forest floor, dark humid earth, dead leaves, moss, twigs","g_sand":"pale fine sea sand with soft ripples and tiny shell fragments","g_cret":"brown dry floodplain earth, fern fragments, small pebbles, flattened moss"}
def world():
    import os
    for k,d in {**{a:P.format(d=b) for a,b in PANO.items()},**UND}.items():
        for s in (21,22):
            o=f".tmp/musee/ref/p_{k}_{s}.png"
            if not os.path.exists(o): zimage(d,o,2048,1024,seed=s)
    for k,d in GR.items():
        o=f".tmp/musee/ref/{k}.png"
        if not os.path.exists(o): zimage(G.format(d=d),o,1024,1024,seed=31)
_animals=main
def main(*only):
    _animals(*only)
    if not only:
        try:
            import job_3d; job_3d.make("elephant",".tmp/musee/ref/elephant_11.png",up=1024,faces=40000)
        except Exception as e: print("3D",repr(e)[:800])
        world()
