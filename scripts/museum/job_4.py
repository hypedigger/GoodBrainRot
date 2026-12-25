"""acacias for the savannah: cut out trees"""
import comfy
def main():
    for s in (91,92,93): comfy.zimage("A single whole umbrella thorn acacia tree of the Serengeti, flat wide airy crown of fine small green leaves with gaps showing the background, thin forked dark trunk, seen from the side at eye level, the whole tree from the base of the trunk to the top fits in the picture with empty margins, warm late afternoon sunlight from the left, isolated on a perfectly uniform plain white background, no ground, no grass, no shadow, no other tree, natural history photograph, sharp, 85mm",f".tmp/musee/ref/acacia_{s}.png",seed=s)
