"""Pieces of the letter game's bakery, modelled here from scratch and rendered by Blender's Cycles on the processor.

python scripts/make_words_art.py <work folder> [piece ...]      (needs: pip install bpy==4.0.0 pillow numpy)
python scripts/make_words_art.py <work folder> pack             (writes the two pictures into res/drawable-nodpi)

One light for every piece: a warm sun from the upper left, a cool sky. The letters are not here: the game stamps them itself, in
any alphabet. One unit of the scene is the radius of a biscuit; each piece of the sheet is a square of 2.5 units.
"""
import math, os, random, sys
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); WORK = sys.argv[1]; H3 = math.sqrt(3)
CELL, FRAME, GRID = 512, 2.5, 4
SHEET = ["plain0", "plain1", "plain2", "plain3", "honey", "mint", "pop", "rainbow", "ember", "halo", "ice_tall", "ice_low", "crumbs", "chips", "link", "snow"]


def pack():
    out = Image.new("RGBA", (CELL * GRID, CELL * GRID))
    for i, n in enumerate(SHEET): out.paste(Image.open(f"{WORK}/{n}.png").convert("RGBA").resize((CELL, CELL), Image.LANCZOS), (i % GRID * CELL, i // GRID * CELL))
    d = f"{ROOT}/app/src/main/res/drawable-nodpi"
    # the colour goes on under the transparent edge: no dark line when the picture is made smaller
    a = np.asarray(out).astype(np.float32); al = a[..., 3:] / 255; rgb = a[..., :3] * al; w = al.copy()
    from scipy.ndimage import gaussian_filter
    far = np.dstack([gaussian_filter(rgb[..., k], 6) for k in range(3)]) / np.maximum(gaussian_filter(w[..., 0], 6)[..., None], 1e-3)
    a[..., :3] = np.where(al > .5, a[..., :3], np.clip(far, 0, 255)); Image.fromarray(a.astype("uint8"), "RGBA").save(f"{d}/words_pieces.webp", quality=92, method=6, exact=True)
    Image.open(f"{WORK}/tray.png").convert("RGBA").save(f"{d}/words_tray.webp", quality=88, method=6)
    for n in ("words_pieces", "words_tray"): print(n, os.path.getsize(f"{d}/{n}.webp") // 1024, "KB")


if sys.argv[2:] == ["pack"]: pack(); sys.exit()
import bpy

rnd = random.Random(5)


def lin(h): return tuple(((int(h[i:i + 2], 16) / 255 + .055) / 1.055) ** 2.4 for i in (1, 3, 5))


class Mat:
    def __init__(s, name):
        s.m = bpy.data.materials.new(name); s.m.use_nodes = True; s.t = s.m.node_tree; s.t.nodes.clear()
        out = s.t.nodes.new("ShaderNodeOutputMaterial"); s.b = s.t.nodes.new("ShaderNodeBsdfPrincipled"); s.t.links.new(s.b.outputs[0], out.inputs[0])
    def put(s, v, i):
        if hasattr(v, "node"): s.t.links.new(v, i)
        else: i.default_value = (*v, 1) if isinstance(v, tuple) and len(v) == 3 and i.type == "RGBA" else v
    def set(s, **k):
        for n, v in k.items(): s.put(v, s.b.inputs[n.replace("_", " ")])
        return s
    def attr(s, n): a = s.t.nodes.new("ShaderNodeAttribute"); a.attribute_name = n; return a.outputs["Fac"]
    def noise(s, scale, detail=4, rough=.6):
        n = s.t.nodes.new("ShaderNodeTexNoise"); s.t.links.new(s.t.nodes.new("ShaderNodeNewGeometry").outputs["Position"], n.inputs["Vector"])
        n.inputs["Scale"].default_value = scale; n.inputs["Detail"].default_value = detail; n.inputs["Roughness"].default_value = rough; return n.outputs["Fac"]
    def ramp(s, v, stops):
        r = s.t.nodes.new("ShaderNodeValToRGB"); s.t.links.new(v, r.inputs[0]); e = r.color_ramp.elements
        while len(e) < len(stops): e.new(.5)
        for q, (p, c) in zip(e, stops): q.position = p; q.color = (*c, 1) if isinstance(c, tuple) else (c, c, c, 1)
        return r.outputs["Color"]
    def mix(s, f, a, b):
        m = s.t.nodes.new("ShaderNodeMix"); m.data_type = "RGBA"
        for i, v in ((0, f), (6, a), (7, b)): s.put(v, m.inputs[i])
        return m.outputs[2]
    def math(s, op, a, b, clamp=True):
        m = s.t.nodes.new("ShaderNodeMath"); m.operation = op; m.use_clamp = clamp; s.put(a, m.inputs[0]); s.put(b, m.inputs[1]); return m.outputs[0]
    def bump(s, h, k, d=.02):
        b = s.t.nodes.new("ShaderNodeBump"); b.inputs["Strength"].default_value = k; b.inputs["Distance"].default_value = d
        s.t.links.new(h, b.inputs["Height"]); s.t.links.new(b.outputs[0], s.b.inputs["Normal"]); return s


def simple(name, c, rough=.7, em=0., g=18, k=.4, d=.03, c2=None, sss=0.):
    n = Mat(name); n.set(Base_Color=n.mix(n.noise(g * .3, 6, .65), lin(c), lin(c2 or c)), Roughness=rough)
    if em: n.set(Emission_Color=lin(c), Emission_Strength=em)
    if sss: n.b.inputs["Subsurface Weight"].default_value = sss; n.b.inputs["Subsurface Radius"].default_value = (.2, .3, .4)
    return n.bump(n.noise(g, 6, .7), k, d).m


# ------------------------------------------------------------------ a biscuit
def outline(t):
    h = math.cos(math.pi / 6) / math.cos(t % (math.pi / 3) - math.pi / 6); return .945 * (1 / (h ** -9 + .955 ** -9)) ** (1 / 9) * (1 + .022 * math.cos(30 * t))


def biscuit(kind, seed, mat, scene, NA=360, NR=110):
    th = np.arange(NA) / NA * 2 * math.pi; R = np.array([outline(t) for t in th]); T, Q = np.meshgrid(th, np.linspace(0, 1, NR) ** .92)
    Rq = .955 * (1 - Q ** 2.2) + R * Q ** 2.2; X = np.cos(T) * Q * Rq; Y = np.sin(T) * Q * Rq
    wob = np.sin(T * 3 + seed) * .022 + np.sin(T * 5 + seed * 2) * .020 + np.sin(T * 8 + seed) * .012
    ice = np.clip((.80 + wob - Q) / .05, 0, 1) if kind in ("honey", "mint", "rainbow", "pop") else np.zeros_like(Q)
    ink = np.zeros_like(Q)
    if kind == "rainbow":                                  # a star pressed into the icing
        a = (np.pi / 2 - T) % (2 * np.pi / 5); a = np.minimum(a, 2 * np.pi / 5 - a); ro, ri = .54, .25; q = np.pi / 5
        edge = ro * ri * np.sin(q) / (ro * np.sin(a) + ri * np.sin(q - a)); ink = np.clip((edge - Q * Rq) / .03 + .5, 0, 1)
    Z = .20 * (1 - np.clip((Q - .80) / .20, 0, 1) ** 2.6) + .055 * (ice * ice * (3 - 2 * ice)) - .05 * ink - .03 * np.exp(-((Q - .90) / .018) ** 2) * (1 - ice)
    V = np.stack([X, Y, Z], -1).reshape(-1, 3); idx = lambda i, j: i * NA + j % NA; n = len(V)
    F = [(idx(i, j), idx(i + 1, j), idx(i + 1, j + 1), idx(i, j + 1)) for i in range(NR - 1) for j in range(NA)]
    V = np.concatenate([V, np.stack([X[-1] * .99, Y[-1] * .99, np.full(NA, -.14)], -1)]); F += [(idx(NR - 1, j), n + j, n + (j + 1) % NA, idx(NR - 1, j + 1)) for j in range(NA)]
    me = bpy.data.meshes.new(kind); me.from_pydata(V.tolist(), [], F); me.polygons.foreach_set("use_smooth", [True] * len(F))
    for k, a in (("ink", ink), ("edge", Q), ("ice", ice)):
        at = me.attributes.new(k, "FLOAT", "POINT"); at.data.foreach_set("value", np.concatenate([a.reshape(-1), np.full(NA, 0 if k == "ink" else a[-1].mean())]).astype(np.float32))
    me.materials.append(mat); o = bpy.data.objects.new(kind, me); scene.collection.objects.link(o); return o


def dough(kind):
    n = Mat(kind); ink, edge, ice = n.attr("ink"), n.attr("edge"), n.attr("ice"); g = n.noise(9, 6, .7); fine = n.noise(60, 3, .8)
    if kind == "ember":                                    # burnt to a crisp, still glowing in its cracks
        wn = n.t.nodes.new("ShaderNodeTexNoise"); wn.inputs["Scale"].default_value = 2.6; wn.inputs["Detail"].default_value = 6; geo = n.t.nodes.new("ShaderNodeNewGeometry").outputs["Position"]; n.t.links.new(geo, wn.inputs["Vector"])
        ad = n.t.nodes.new("ShaderNodeVectorMath"); ad.operation = "MULTIPLY_ADD"; ad.inputs[1].default_value = (.85,) * 3; n.t.links.new(wn.outputs["Color"], ad.inputs[0]); n.t.links.new(geo, ad.inputs[2])
        vo = n.t.nodes.new("ShaderNodeTexVoronoi"); vo.feature = "DISTANCE_TO_EDGE"; vo.inputs["Scale"].default_value = 1.75; n.t.links.new(ad.outputs[0], vo.inputs["Vector"]); d = vo.outputs["Distance"]
        crack = n.math("MULTIPLY", n.ramp(d, [(0, 1.), (.018, .75), (.05, .16), (.12, 0.)]), n.ramp(n.noise(1.5, 3, .5), [(.40, .25), (.62, 1.)]))
        f = n.math("MAXIMUM", crack, n.ramp(edge, [(.86, 0.), (1, .42)])); base = n.mix(n.ramp(g, [(.3, 0.), (.7, 1.)]), lin("#15100f"), lin("#4a3a34")); base = n.mix(n.ramp(fine, [(.62, 0.), (.78, .6)]), base, lin("#8d827c"))
        n.set(Base_Color=base, Roughness=.95, Emission_Color=n.ramp(f, [(0, (0., 0., 0.)), (.18, lin("#8a1402")), (.5, lin("#f0480a")), (1, lin("#ffb035"))]), Emission_Strength=n.math("MULTIPLY", f, 2.3, False))
        return n.bump(n.mix(.35, n.mix(.5, g, fine), n.ramp(d, [(0, 0.), (.10, 1.)])), .95, .07).m
    c = n.mix(n.ramp(g, [(.3, 0.), (.75, 1.)]), lin("#e9b66c"), lin("#d99a4c")); c = n.mix(n.ramp(edge, [(.72, 0.), (1, .85)]), c, lin("#a45e26")); c = n.mix(n.ramp(fine, [(.62, 0.), (.72, .35)]), c, lin("#b8762f"))
    icing = {"honey": "#f0a010", "mint": "#9fd4a4", "rainbow": "#fbf3e6", "pop": "#f3a6b4"}.get(kind)
    if icing: c = n.mix(ice, c, lin(icing))
    c = n.mix(n.ramp(ink, [(.35, 0.), (.6, 1.)]), c, lin("#e8a21c"))
    n.set(Base_Color=c, Roughness=n.mix(ice, (.82,) * 3, (.30,) * 3 if kind == "honey" else (.52,) * 3)); n.b.inputs["Subsurface Weight"].default_value = .12; n.b.inputs["Subsurface Radius"].default_value = (.12, .06, .03)
    return n.bump(n.mix(ice, n.mix(.45, g, fine), (.5,) * 3), .75, .035).m


def box(x, y, z, w, h, d, mat, bev=.08, seg=6):
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y, z)); o = bpy.context.object; o.scale = (w, h, d); bpy.ops.object.transform_apply(scale=True, location=False)
    b = o.modifiers.new("b", "BEVEL"); b.width = bev; b.segments = seg; o.data.materials.append(mat); bpy.ops.object.shade_smooth(); return o


def ball(x, y, z, r, mat, sq=1.):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=28, ring_count=16, radius=r, location=(x, y, z)); o = bpy.context.object; o.scale = (1, 1, sq); o.data.materials.append(mat); bpy.ops.object.shade_smooth(); return o


def lump(x, y, r, mat, rough=.30):                       # a broken bit: a ball with facets and grain
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=5, radius=r, location=(x, y, .1)); o = bpy.context.object; o.scale = (1, rnd.uniform(.66, .95), rnd.uniform(.5, .8)); o.rotation_euler = (0, 0, rnd.uniform(0, 6))
    t = bpy.data.textures.new("t", "VORONOI"); t.noise_scale = r * 1.1; m = o.modifiers.new("d", "DISPLACE"); m.texture = t; m.strength = r * rough * 2.2; m.texture_coords = "GLOBAL"
    t2 = bpy.data.textures.new("u", "CLOUDS"); t2.noise_scale = r * .3; m2 = o.modifiers.new("e", "DISPLACE"); m2.texture = t2; m2.strength = r * rough; m2.texture_coords = "GLOBAL"; o.data.materials.append(mat); return o


# ------------------------------------------------------------------ one render per piece
def light(sc, bot):
    w = bpy.data.worlds.new("w"); sc.world = w; w.use_nodes = True; b = w.node_tree.nodes["Background"]; b.inputs[0].default_value = (.55, .60, .80, 1); b.inputs[1].default_value = .62
    s = bpy.data.lights.new("s", "SUN"); s.energy = 3.5; s.color = (1, .80, .56); s.angle = .14; o = bpy.data.objects.new("s", s); o.rotation_euler = (math.radians(-44), math.radians(-36), 0); sc.collection.objects.link(o)
    a = bpy.data.lights.new("a", "AREA"); a.shape = "RECTANGLE"; a.size = 5; a.size_y = 2.2; a.energy = 420; a.color = (1, .95, .88); o = bpy.data.objects.new("a", a); o.location = (-3.2, bot + 4.5, 7); o.rotation_euler = (math.radians(-28), math.radians(-24), 0); sc.collection.objects.link(o)


def shoot(sc, name, cy, width, w, h, spp):
    cam = bpy.data.cameras.new("c"); cam.type = "ORTHO"; cam.ortho_scale = max(width, width * h / w); o = bpy.data.objects.new("c", cam); o.location = (0, cy, 20); sc.collection.objects.link(o); sc.camera = o
    r = sc.render; r.resolution_x, r.resolution_y, r.resolution_percentage = w, h, 100; r.engine = "CYCLES"; sc.cycles.device = "CPU"; sc.cycles.samples = spp; sc.cycles.use_denoising = True; sc.cycles.max_bounces = 5
    r.film_transparent = True; r.threads_mode = "FIXED"; r.threads = 8; v = sc.view_settings; v.view_transform = "AgX"; v.look = "AgX - Medium High Contrast"; v.exposure = .35
    r.image_settings.file_format = "PNG"; r.image_settings.color_mode = "RGBA"; r.filepath = os.path.abspath(f"{WORK}/{name}.png"); bpy.ops.render.render(write_still=True)


TOP = H3 * 3.5 - .43 + 1.05; BOT = -H3 * 3 - .43 - .95; WIDE = 10.0


def tray(sc):
    mid = (TOP + BOT) / 2 - .32; tall = TOP - BOT + .8; steel = simple("steel", "#5b4438", .62, g=40, k=.25, c2="#463229"); paper = simple("paper", "#e8d6b8", .95, g=7, k=.6, d=.10, c2="#dcc49e")
    box(0, mid, -.36, WIDE + .10, tall, .24, steel, .34); box(0, mid, -.25, WIDE - .35, tall - .38, .12, paper, .05)
    for s in (-1, 1): box(s * (WIDE / 2 + .01), mid, -.02, .20, tall, .55, steel, .095)
    for y in (BOT - .76, TOP + .12): box(0, y, -.02, WIDE + .2, .20, .55, steel, .095)
    crumb = simple("crumb", "#c98d47", .9)
    for _ in range(60): ball(rnd.uniform(-4.7, 4.7), rnd.uniform(BOT, TOP), -.17, rnd.uniform(.015, .05), crumb, .7)


def ice(tall):
    n = Mat("ice"); f = n.ramp(n.noise(2.2, 9, .75), [(.50, 0.), (.74, 1.)])
    n.set(Base_Color=n.mix(f, lin("#8fd3f2"), lin("#eefaff")), Roughness=n.ramp(f, [(0, .10), (1, .38)])); b = n.b.inputs; b["Transmission Weight"].default_value = .72; b["IOR"].default_value = 1.31; b["Coat Weight"].default_value = .35
    b["Emission Color"].default_value = (*lin("#6fc4ee"), 1); b["Emission Strength"].default_value = .10; n.bump(n.noise(1.5, 2, .5), .9, .42); frost = simple("frost", "#ffffff", .5, em=.35); h = 1.54 if tall else .68
    for _ in range(6 if tall else 4): ball(rnd.uniform(-.5, .5), rnd.uniform(-h / 2 + .14, h / 2 - .14), rnd.uniform(0, .2), rnd.uniform(.02, .055), frost)
    box(0, 0, .02, 1.36, h, .62, n.m, .24, 10); box(0, 0, -.5, 30, 30, .1, simple("paper", "#e8d6b8", .95), .02)


def piece(name):
    bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene; rnd.seed(name)
    if name == "tray": tray(sc); light(sc, BOT); return shoot(sc, name, (TOP + BOT) / 2 - .32, 10.75, 1440, round(1440 * (TOP - BOT + 1.6) / 10.75), 128)
    light(sc, -6.5); k = name.rstrip("0123")
    if k in ("plain", "honey", "mint", "pop", "rainbow", "ember"):
        o = biscuit(k, ord(name[-1]), dough(k), sc)
        if k == "plain": o.rotation_euler = (0, 0, int(name[-1]) * math.pi / 3)
        if k == "pop":
            pc = simple("corn", "#fff3d2", .75, c2="#f6d489", sss=.3)
            for q in range(11):
                a = q / 11 * 2 * math.pi + .2
                for _ in range(3): ball(.79 * math.cos(a) + rnd.uniform(-.05, .05), .76 * math.sin(a) + rnd.uniform(-.05, .05), .25 + rnd.uniform(0, .04), rnd.uniform(.055, .10), pc)
        if k == "rainbow":
            cs = [simple("s" + h, h, .5) for h in ("#e2453c", "#f2b41d", "#3c9d5a", "#2f7fc4", "#a457b5")]
            for _ in range(46):
                a, d = rnd.uniform(0, 6.28), rnd.uniform(.58, .75); bpy.ops.mesh.primitive_cylinder_add(vertices=12, radius=.022, depth=.13, location=(d * math.cos(a), d * math.sin(a), .275), rotation=(math.pi / 2, 0, rnd.uniform(0, 3.14)))
                bpy.context.object.data.materials.append(rnd.choice(cs)); bpy.ops.object.shade_smooth()
    elif name == "halo": o = biscuit("plain", 1, simple("caramel", "#ffa51f", .5, em=1.5, k=.05), sc); o.scale = (1.17, 1.17, .6)
    elif name == "link": box(0, 0, 0, 1.6, .60, .42, simple("caramel", "#ffb02e", .4, em=1.5, k=.05), .20)
    elif k.startswith("ice"): ice(name == "ice_tall")
    else:                                                  # four bits in the four corners
        c = {"crumbs": ("#e2ad62", "#bd7c36", .9), "chips": ("#4a2413", "#2e140a", .62), "snow": ("#e4f5ff", "#9fd3ee", .35)}[name]; m = simple(name, c[0], c[2], g=26, k=.8, d=.05, c2=c[1])
        for i in range(4): lump((i % 2 - .5) * 1.25, (.5 - i // 2) * 1.25, (.40, .36, .33, .37)[i], m, .34 if name == "crumbs" else .16)
    shoot(sc, name, 0, FRAME, CELL * 2, CELL * 2, 96)
    if k.startswith("ice"):                                # the paper shows through the ice, but only the block is kept
        im = np.asarray(Image.open(f"{WORK}/{name}.png").convert("RGBA")).astype(np.float32); S = im.shape[0]; u = FRAME / S; y, x = np.mgrid[0:S, 0:S]; r = .22
        qx = np.abs((x - S / 2 + .5) * u) - (.68 - r); qy = np.abs((y - S / 2 + .5) * u) - ((1.54 if name == "ice_tall" else .68) / 2 - r); d = np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r
        im[..., 3] = 255 * np.clip(.5 - d / u / 1.6, 0, 1); Image.fromarray(im.astype("uint8"), "RGBA").save(f"{WORK}/{name}.png")


for p in sys.argv[2:] or SHEET + ["tray"]: piece(p); print("piece", p, flush=True)
