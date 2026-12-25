"""brighter skies and calmer earth"""
import comfy,os
P="Ultra wide panoramic landscape photograph, {d}. Clear luminous blue sky, deep blue at the top and pale warm cream near the horizon, a scattered row of soft white cumulus clouds low above the horizon all along the picture, lit by a warm late afternoon sun outside the frame. Horizon exactly in the middle of the picture and perfectly level, seen from standing eye height, empty open foreground, no animal, no human, no building, no hut, no roof, no road, crisp clean air, natural colours, wildlife film location, no text."
D={"savanna":"African savannah, short pale straw coloured dry grass mixed with patches of soft green, scattered umbrella acacia trees at mid distance, low blue hills far away","kopje":"Serengeti plain, short pale straw grass with green tints, a group of rounded grey granite boulders and a few umbrella acacia trees in the distance","river":"wide calm African river reflecting the blue sky, seen from its bare pale sandy bank, green reeds and dense green riverside trees on the other side, wild and untouched","cretaceous":"prehistoric river plain of the Cretaceous, green ferns and low moss on brown earth, tree ferns, cycads and tall araucaria trees along the edge of a forest in the distance, a far away volcano cone without smoke"}
G="Photograph taken from exactly above, perfectly flat even diffuse light without any shadow, uniform ground texture filling the whole frame edge to edge, sharp, low contrast, muted natural colours: "
E={"g_earth":"fine dry light brown savannah earth, smooth compacted dust with tiny gravel and a few very short scattered straws, calm and plain","g_sand2":"smooth pale beige river sand slightly damp, very fine grain, a few tiny pebbles, calm and plain","g_moss":"brown fine earth with patches of low green moss and tiny fern leaves, calm and plain"}
def main():
    for s in (101,102,103):
        for k,d in D.items():
            o=f".tmp/musee/ref/p_{k}_{s}.png"
            if not os.path.exists(o): comfy.zimage(P.format(d=d),o,2048,1024,seed=s)
    for s in (101,102):
        for k,d in E.items():
            o=f".tmp/musee/ref/{k}_{s}.png"
            if not os.path.exists(o): comfy.zimage(G+d,o,1024,1024,seed=s)
