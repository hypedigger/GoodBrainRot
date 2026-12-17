"""Vroum Vrouuuuuuum — public animé de la tribune d'arrivée.

Sépare les 36 spectateurs peints dans `vv_fin_stand.webp` de la tribune elle-même, pour que le moteur
puisse les faire sauter un par un. Rien n'est téléchargé : tout est tiré du sprite existant. Produit :

  app/src/main/res/drawable-nodpi/vv_fin_stand_empty.webp   la tribune VIDE (planches et ombre repeintes sous
                                                             les spectateurs), mêmes dimensions que l'originale
  app/src/main/res/drawable-nodpi/vv_fin_crowd.webp          atlas 256 × 256 :
      - (0,0)…(255,159) : les spectateurs seuls, au même endroit que dans la tribune ;
      - y = 164…179     : par rangée, la ligne de texels qu'on étire sous un spectateur qui se lève ;
      - en dessous      : un pavé blanc (fanions, confettis) et une étoile douce (flashs d'appareils photo).
  et affiche la table Kotlin des cellules (une par spectateur) à coller dans VroumCrowd.kt.

Tribune vide + spectateurs au repos = tribune d'origine (le script compte les pixels qui diffèrent : seule la
ligne de contact avec la planche, reprise de la ligne du dessus).

Usage : python scripts/make_vroum_crowd.py [--debug dossier_de_controle]
"""
import os
import sys
from collections import Counter, deque

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
W, H = 255, 159

# Rangées de spectateurs (y du haut des têtes / y du dessus de la planche devant eux), de la plus lointaine à la plus
# proche. Les rangées 0 et 1 partagent le gradin du haut : la rangée 1 est devant la 0.
ROWS = [(19, 47), (35, 60), (66, 93), (100, 130)]
# Coupes verticales entre spectateurs (10 abscisses par rangée : hors de cette plage, ballons et montants de la tribune).
CUTS = [
    [20, 44, 68, 92, 116, 140, 163, 187, 211, 236],
    [18, 42, 67, 92, 116, 140, 165, 189, 213, 238],
    [14, 39, 64, 90, 115, 140, 166, 192, 217, 242],
    [12, 37, 62, 89, 114, 140, 167, 194, 220, 244],
]
# Fanions, ballons et montants peints dans la tribune : ils restent en place (x0, y0, x1, y1).
STATIC = {2: [(0, 56, 17, 70), (61, 60, 72, 68), (137, 60, 146, 68), (240, 56, 255, 72)],
          3: [(0, 90, 17, 108), (58, 94, 72, 106), (136, 97, 148, 106), (189, 96, 202, 107), (241, 90, 255, 104)]}
# Dessous de la planche du dessus : l'ombre qui y est accrochée reste en place, sinon elle monterait dans la planche.
EDGE = {2: 69, 3: 105}
# Colonnes où un spectateur est aussi sombre que cette ombre (ours brun foncé, oreilles brunes) : on n'y retire rien.
KEEP_DARK = {2: [], 3: [(64, 71), (79, 87), (222, 244)]}
MAX_LIFT = 8                # hauteur maximale d'un saut dans le jeu, en texels
STRIP_Y = 164               # première ligne des bandes « corps étiré » dans l'atlas (4 lignes par rangée)
N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))


def lum(p):
    return 0.299 * p[0] + 0.587 * p[1] + 0.114 * p[2]


def is_plank(p):
    """Bois clair des planches (orangé), que le remplissage suit depuis la bande de planche."""
    r, g, b = p[0], p[1], p[2]
    return 175 <= r <= 240 and 105 <= g <= 175 and 40 <= b <= 110 and 45 <= r - g <= 100 and 40 <= g - b <= 95


def is_dark(p):
    return lum(p) < 82 and p[0] < 150


def is_shade(p):
    """Ombre brune de l'intérieur des gradins (et contours) : sombre et chaude, pas un pelage gris ou bleu."""
    return lum(p) < 95 and p[0] > p[2] + 22


def flood(seeds, ok):
    """Remplissage 4-connexe depuis `seeds` à travers les pixels pour lesquels ok(x, y) est vrai."""
    seen = set()
    dq = deque()
    for s in seeds:
        if ok(*s) and s not in seen:
            seen.add(s)
            dq.append(s)
    while dq:
        x, y = dq.popleft()
        for dx, dy in N4:
            n = (x + dx, y + dy)
            if 0 <= n[0] < W and 0 <= n[1] < H and n not in seen and ok(*n):
                seen.add(n)
                dq.append(n)
    return seen


def dilate(m, allowed):
    out = set(m)
    for x, y in m:
        for dx, dy in N4:
            n = (x + dx, y + dy)
            if n not in m and n in allowed:
                out.add(n)
    return out


def erode(m):
    return {(x, y) for x, y in m if all((x + dx, y + dy) in m for dx, dy in N4)}


def big_components(m, min_size):
    left = set(m)
    keep = set()
    while left:
        s = left.pop()
        comp = {s}
        dq = deque([s])
        while dq:
            x, y = dq.popleft()
            for dx, dy in N4:
                n = (x + dx, y + dy)
                if n in left:
                    left.discard(n)
                    comp.add(n)
                    dq.append(n)
        if len(comp) >= min_size:
            keep |= comp
    return keep


def main():
    debug = sys.argv[sys.argv.index("--debug") + 1] if "--debug" in sys.argv else None
    src = Image.open(os.path.join(RES, "vv_fin_stand.webp")).convert("RGBA")
    assert src.size == (W, H), src.size
    px = src.load()
    solid = {(x, y) for x in range(W) for y in range(H) if px[x, y][3] >= 128}
    dark = {p for p in solid if is_dark(px[p])}

    masks = [None] * 4
    planks = {}
    # ---- gradins du milieu et du bas : tout ce qui n'est pas la planche (remplissage par couleur depuis la bande de
    #      planche au-dessus des têtes) bouge avec le spectateur de sa colonne, SAUF les fanions et ballons plantés dans
    #      la tribune et l'ombre accrochée sous la planche du dessus (sinon elle monterait dans la planche avec lui)
    for r in (2, 3):
        ya, yb = ROWS[r]
        xa, xb = CUTS[r][0], CUTS[r][-1]
        plank = flood([(x, y) for x in range(W) for y in range(ya - 6, ya - 3)], lambda x, y: ya - 8 <= y < yb and (x, y) in solid and is_plank(px[x, y]))
        region = {(x, y) for x in range(xa, xb) for y in range(ya - 4, yb)} & solid
        fg = region - plank
        for (bx0, by0, bx1, by1) in STATIC[r]:
            fg = {(x, y) for (x, y) in fg if not (bx0 <= x < bx1 and by0 <= y < by1)}
        for x in range(xa, xb):
            ys = sorted(y for y in range(ya - 4, yb) if (x, y) in fg)
            # liseré sombre tout en haut de la zone : c'est le dessous de la planche, pas un spectateur
            while ys and ys[0] <= ya - 3 and is_shade(px[x, ys[0]]):
                fg.discard((x, ys.pop(0)))
            if not ys or any(bx0 <= x < bx1 for (bx0, bx1) in KEEP_DARK[r]):
                continue
            # la colonne commence par une longue coulée sombre partie de sous la planche : c'est l'ombre du gradin, pas
            # un contour de tête (1 à 2 px). On ne la retire que sur la hauteur qu'un saut peut faire remonter.
            run = 0
            while run < len(ys) and ys[run] == ys[0] + run and is_shade(px[x, ys[run]]):
                run += 1
            if run >= 3 and ys[0] >= EDGE[r] - 2:
                for y in ys[:run]:
                    if y < EDGE[r] + MAX_LIFT:
                        fg.discard((x, y))
        masks[r] = big_components(fg, 40)
        planks[r] = plank
    # ---- gradin du haut : la rangée 1 (devant) est ce qu'on atteint depuis le bas du gradin sans traverser un contour ;
    #      colonne par colonne, ce qui dépasse au-dessus d'elle est la rangée 0 (derrière), le reste est à elle
    ya1, yb1 = ROWS[1]
    xa, xb = CUTS[1][0], CUTS[1][-1]
    region1 = {(x, y) for x in range(xa, xb) for y in range(ya1, yb1)} & solid
    light = region1 - dark
    front = flood([(x, y) for x in range(xa, xb) for y in (yb1 - 1, yb1 - 4, yb1 - 8)], lambda x, y: (x, y) in light)
    front = erode(dilate(dilate(front, region1), region1))
    front = big_components(front | {p for p in region1 if p[1] >= yb1 - 10}, 60)
    ya0, yb0 = ROWS[0]
    back = set()
    sky = {}
    for x in range(xa, xb):
        tops = [y for y in range(ya1, yb1) if (x, y) in front]
        sky[x] = min(tops) if tops else yb1
        if CUTS[0][0] <= x < CUTS[0][-1]:
            back |= {(x, y) for y in range(ya0, min(sky[x], yb0)) if (x, y) in solid}
    back = big_components(back, 60)
    masks[0] = back
    masks[1] = {(x, y) for (x, y) in region1 if (x, y) not in back and y >= min(sky[x], ya1 + 3)}
    # bord adouci des têtes du fond sur le ciel : il part avec elles
    halo = {}
    for (x, y) in back:
        for dx, dy in N4:
            n = (x + dx, y + dy)
            if 0 <= n[0] < W and 0 <= n[1] < H and n not in solid and px[n][3] > 0 and n[1] < sky.get(n[0], yb0):
                halo[n] = px[n]

    # ---- atlas : spectateurs seuls (les trous d'un pixel du sprite d'origine sont rebouchés)
    atlas = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    ap = atlas.load()
    for m in masks:
        for p in m:
            ap[p] = px[p][:3] + (255,)
    for p, c in halo.items():
        ap[p] = c
    patched = set()
    for r, m in enumerate(masks):
        for x in range(CUTS[r][0], CUTS[r][-1]):
            for y in range(ROWS[r][0], ROWS[r][1]):
                if (x, y) not in solid and sum(1 for dx, dy in N4 if (x + dx, y + dy) in m) >= 3:
                    nb = [px[x + dx, y + dy] for dx, dy in N4 if (x + dx, y + dy) in m]
                    ap[x, y] = tuple(sum(c[i] for c in nb) // len(nb) for i in range(3)) + (255,)
                    patched.add((x, y))
    print("trous rebouchés :", len(patched))

    # ---- cellules : une par spectateur, avec la ligne à partir de laquelle son corps s'étire quand il se lève (il
    #      « sort » de derrière la planche) : juste au-dessus de la planche, ou pour la rangée du fond la ligne la plus
    #      large juste au-dessus des têtes de devant. La bande étirée est rangée à part dans l'atlas. Devant, la copie
    #      du spectateur s'arrête à cette ligne ; au fond elle est entière (son bas suit les têtes de devant).
    cells = []
    for r, m in enumerate(masks):
        for k in range(9):
            sub = {(x, y) for (x, y) in m if CUTS[r][k] <= x < CUTS[r][k + 1]}
            xs = [p[0] for p in sub]; ys = [p[1] for p in sub]
            x0, y0, x1, y1 = min(xs), min(ys), max(xs) + 1, max(ys) + 1
            if r == 0:
                width = {y: sum(1 for x in range(x0, x1) if (x, y) in sub) for y in range(y0, y1)}
                ye = max(y for y in range(y0 + 6, y1) if width[y] >= 0.9 * max(width.values()))
                # sous une tête du fond : son contour sur les bords, sa couleur dominante entre les deux (pas de
                # moustaches ni de bouche étirées en rayures)
                row = [px[x, ye][:3] if (x, ye) in sub else None for x in range(x0, x1)]
                inner = [c for c in row if c and not is_dark(c)]
                fur = Counter((c[0] // 24, c[1] // 24, c[2] // 24) for c in inner).most_common(1)[0][0]
                same = [c for c in inner if (c[0] // 24, c[1] // 24, c[2] // 24) == fur]
                fur = tuple(sum(c[i] for c in same) // len(same) for i in range(3))
                filled = [x for x, c in enumerate(row) if c]
                strip = [None if c is None else (c if (i - filled[0] < 2 or filled[-1] - i < 2) else fur) for i, c in enumerate(row)]
            else:
                # devant : la copie s'arrête une ligne au-dessus de la planche (ligne de contact, plus sombre) et la
                # bande reprend la ligne juste au-dessus
                ye = y1 - 1
                strip = [px[x, ye - 1][:3] if (x, ye - 1) in sub else None for x in range(x0, x1)]
            for i, c in enumerate(strip):
                if c:
                    for dy in range(4):
                        ap[x0 + i, STRIP_Y + 4 * r + dy] = c + (255,)
            cells.append((r, x0, y0, x1, y1, ye))

    for x in range(8, 40):                                   # pavé blanc 32 × 32 (le moteur n'en échantillonne que le cœur)
        for y in range(192, 224):
            ap[x, y] = (255, 255, 255, 255)
    cx, cy, rad = 96.0, 208.0, 30.0                          # étoile douce à 4 branches (flashs d'appareils photo)
    for x in range(64, 128):
        for y in range(180, 240):
            dx, dy = (x + 0.5 - cx) / rad, (y + 0.5 - cy) / rad
            d = (dx * dx + dy * dy) ** 0.5
            core = max(0.0, 1.0 - d / 0.42) ** 2
            ray = max(0.0, 1.0 - abs(dx)) ** 3 * max(0.0, 1.0 - abs(dy) * 9.0) + max(0.0, 1.0 - abs(dy)) ** 3 * max(0.0, 1.0 - abs(dx) * 9.0)
            a = min(1.0, core + ray * 0.9)
            if a > 0.01:
                ap[x, y] = (255, 255, 255, int(a * 255))
    out = os.path.join(RES, "vv_fin_crowd.webp")
    atlas.save(out, lossless=True, quality=100, method=6, exact=True)
    print("écrit", out, os.path.getsize(out), "octets")

    # ---- tribune VIDE : sous chaque spectateur on repeint la planche (dans le prolongement de sa ligne) ou l'ombre du
    #      gradin ; la rangée du fond se détache sur le ciel
    shade_px = sorted(px[x, y][:3] for r in (2, 3) for x in range(CUTS[r][0], CUTS[r][-1]) for y in range(EDGE[r], EDGE[r] + 4)
                      if (x, y) in solid and (x, y) not in masks[r] and (x, y) not in planks[r] and is_shade(px[x, y]))
    shade = shade_px[len(shade_px) // 2]
    empty = src.copy()
    ep = empty.load()
    for p in list(masks[0]) + list(halo):
        ep[p] = (0, 0, 0, 0)
    for p in list(masks[1]) + [q for q in patched if q[1] >= ROWS[1][0] + 3]:
        ep[p] = shade + (255,)
    for r in (2, 3):
        m = masks[r]
        static = {(x, y) for (bx0, by0, bx1, by1) in STATIC[r] for x in range(bx0, bx1) for y in range(by0, by1)}
        for (x, y) in m:
            def near(step):
                for d in range(1, 40):
                    q = (x + step * d, y)
                    if not (0 <= q[0] < W):
                        return None
                    if q in m or q in static or q not in solid or (y < EDGE[r] - 1 and q not in planks[r]):
                        continue
                    return d, px[q][:3]
                return None
            l, rr = near(-1), near(1)
            if y >= EDGE[r] + 2:
                col = shade
            elif l and rr:
                t = l[0] / float(l[0] + rr[0])
                col = tuple(int(round(l[1][i] * (1 - t) + rr[1][i] * t)) for i in range(3))
            else:
                col = (l or rr or (0, shade))[1]
            ep[x, y] = col + (255,)
    out_e = os.path.join(RES, "vv_fin_stand_empty.webp")
    empty.save(out_e, lossless=True, quality=100, method=6, exact=True)
    print("écrit", out_e, os.path.getsize(out_e), "octets")

    print("// rangée, x0, y0, x1, y1, ligne étirée (texels de vv_fin_crowd) — généré par scripts/make_vroum_crowd.py")
    for r in range(4):
        print("    " + ",  ".join("%d, %d, %d, %d, %d, %d" % c for c in cells if c[0] == r) + ",")

    # ---- contrôle : tribune vide + spectateurs (au repos, puis levés comme dans le jeu)
    layer = atlas.crop((0, 0, W, H))

    def render(lift_of):
        sim = empty.copy()
        for r in range(4):
            for k, (_, x0, y0, x1, y1, ye) in enumerate(c for c in cells if c[0] == r):
                lift = lift_of(k, r)
                strip = atlas.crop((x0, STRIP_Y + 4 * r, x1, STRIP_Y + 4 * r + 1)).resize((x1 - x0, y1 - ye + lift), Image.NEAREST)
                sim.alpha_composite(strip, (x0, ye - lift))
                sim.alpha_composite(layer.crop((x0, y0 - 1, x1, y1 if r == 0 else ye)), (x0, y0 - 1 - lift))
        return sim

    rest = render(lambda k, r: 0)
    diff = sum(1 for x in range(W) for y in range(H) if px[x, y][3] >= 128 and rest.getpixel((x, y))[:3] != px[x, y][:3])
    print("au repos, pixels opaques différents de la tribune d'origine :", diff)
    if debug:
        os.makedirs(debug, exist_ok=True)
        s = 6

        def big(im):
            out = Image.new("RGBA", (W * s, H * s), (90, 130, 190, 255))
            out.alpha_composite(im.resize((W * s, H * s), Image.NEAREST))
            return out.convert("RGB")

        cellsimg = Image.new("RGBA", (W * s, H * s), (255, 0, 255, 255))
        cellsimg.alpha_composite(layer.resize((W * s, H * s), Image.NEAREST))
        dr = ImageDraw.Draw(cellsimg)
        for (r, x0, y0, x1, y1, ye) in cells:
            dr.rectangle([x0 * s, y0 * s, x1 * s - 1, y1 * s - 1], outline=[(0, 255, 255), (255, 255, 0), (0, 255, 0), (255, 255, 255)][r])
            dr.line([x0 * s, ye * s + s // 2, x1 * s - 1, ye * s + s // 2], fill=(255, 0, 0))
        cellsimg.convert("RGB").save(os.path.join(debug, "crowd_cells.png"))
        big(empty).save(os.path.join(debug, "crowd_empty.png"))
        big(render(lambda k, r: 1 + (k * 7 + r * 3) % 7)).save(os.path.join(debug, "crowd_sim.png"))
        atlas.save(os.path.join(debug, "crowd_atlas.png"))


if __name__ == "__main__":
    main()
