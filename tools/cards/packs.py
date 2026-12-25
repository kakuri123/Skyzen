"""Draws the card packs, card backs, the finishes on cards, and a few things that are none of your business. python3 packs.py"""
import os, math, random
import numpy as np
from PIL import Image, ImageFilter
from kit import *
from binder import Pic, save, frame, CW, CH, GOLD, OUT, light, dark, mix

# ---- the back of a card
p = Pic(CW, CH, 4); p.rect(0, 0, CW, CH, '#07060c', 5); p.rect(.6, .6, CW - 1.2, CH - 1.2, p.lin(0, 0, CW, CH, '#fff0b8', GOLD, '#8a5f1c', '#ffe9a0', '#a8741f'), 4.5); p.rect(3, 3, CW - 6, CH - 6, p.lin(0, 0, CW, CH, '#5a2f8a', '#2a1450', '#43206e'), 2.6)
p.c.save(); p.rect(3, 3, CW - 6, CH - 6, None, 2.6); p.c.new_path(); p.c.rectangle(4, 4, CW - 8, CH - 8); p.c.clip()
for i in range(-12, 26):
    p.seg(i * 8, 0, i * 8 + 107, 107, .5, ('#c9a0ff', .22)); p.seg(i * 8, 107, i * 8 + 107, 0, .5, ('#c9a0ff', .22))
p.c.restore(); p.rect(6.5, 6.5, CW - 13, CH - 13, None, 2, ('#e0b04a', .8), .7)
cx, cy = CW / 2, CH / 2
p.disc(cx, cy, 25, '#1c0c34', GOLD, 1.6); p.ring(cx, cy, 21.4, .6, GOLD)
for i in range(16): t = math.radians(i * 22.5); p.seg(cx + math.cos(t) * 15, cy + math.sin(t) * 15, cx + math.cos(t) * 19.6, cy + math.sin(t) * 19.6, 1 if i % 2 else 1.6, GOLD)
p.gem(cx, cy, 11, GOLD); [p.gem(x, y, 3.4, GOLD) for x, y in ((13, 14), (CW - 13, 14), (13, CH - 14), (CW - 13, CH - 14))]
save(p.image(), 'back', 128)

# ---- a card you haven't found yet
p = Pic(84, 63, 4); p.rect(0, 0, 84, 63, p.rad(42, 31, 52, '#241440', '#0c0618', '#050209'))
for i in range(5): p.ring(42, 31, 9 + i * 8, .7, ('#5affb0', .3 - i * .05), 20 + i * 47, 290 + i * 47)
for _ in range(70): p.disc(p.r.uniform(0, 84), p.r.uniform(0, 63), p.r.uniform(.2, .55), (p.r.choice(('#5affb0', '#a88aff', '#ffffff')), p.r.uniform(.2, .8)))
p.text('?', 42, 31, 26, '#5affb0', line='#050209', lw=2.4); save(p.image(), 'hidden', 96)

# ---- a foil pack, 100 x 140. The strip you rip off is the top 19
PW, PH, RIP = 100, 140, 19
def pack(name, a, b, c, gem, word, trim):
    p = Pic(PW, PH, 4); zig = [(x, 0 if i % 2 else 2.2) for i, x in enumerate(np.linspace(2, PW - 2, 33))]; zag = [(x, PH - (0 if i % 2 else 2.2)) for i, x in enumerate(np.linspace(PW - 2, 2, 33))]
    body = zig + [(PW - 2, 4), (PW - 1, PH * .3), (PW - 3.4, PH * .5), (PW - 1, PH * .75), (PW - 2, PH - 4)] + zag + [(2, PH - 4), (1, PH * .75), (3.4, PH * .5), (1, PH * .3), (2, 4)]
    p.poly(body, p.lin(0, 0, PW, PH, light(a, .35), a, b, c, light(c, .25)), '#0c0614', 1.2)
    p.c.save(); p.c.new_path(); [p.c.line_to(*q) for q in body]; p.c.close_path(); p.c.clip()
    p.glow(50, 78, 62, light(c, .4), .55); p.rays(50, 78, 20, '#ffffff', .15)
    for x, w, al in ((-6, 10, .22), (30, 5, .16), (62, 16, .2), (92, 4, .3)): p.poly([(x + 30, 0), (x + 30 + w, 0), (x + w - 14, PH), (x - 14, PH)], ('#ffffff', al))   # foil
    for y0 in (2.6, PH - 11):
        p.rect(0, y0, PW, 8.4, ('#000000', .16)); [p.seg(x, y0, x, y0 + 8.4, .7, ('#ffffff', .3)) for x in np.arange(3, PW, 2.4)]
    p.c.restore()
    p.c.save(); p.c.set_dash([2.4, 1.8]); p.seg(3, RIP, PW - 3, RIP, .7, ('#ffffff', .85)); p.c.restore(); p.poly([(2, RIP - 2.2), (6, RIP), (2, RIP + 2.2)], '#ffffff'); p.poly([(PW - 2, RIP - 2.2), (PW - 6, RIP), (PW - 2, RIP + 2.2)], '#ffffff')
    for q, ro, cc in ((-13, -17, '#3fb4ff'), (13, 17, '#ff5a7a'), (0, 0, trim)):   # cards, fanned
        with p.at(50 + q, 82 - abs(q) * .12, ro): p.rect(-16, -21, 32, 42, '#0c0614', 3); p.rect(-15, -20, 30, 40, p.lin(-15, -20, 15, 20, light(cc, .5), cc, dark(cc, .4)), 2.6); p.rect(-12.6, -17.6, 25.2, 35.2, '#1c0c34', 1.6)
    p.glow(50, 82, 20, gem, .7); p.gem(50, 81, 10.5, gem); p.spark(41, 73, 5)
    p.text('SKYZEN', 50, 36, 17, '#ffffff', line='#140820', lw=3); p.text(word, 50, 49, 6.6, trim, line='#140820', lw=1.8); p.rect(24, 116, 52, 10, ('#140820', .82), 5, trim, .8); p.text('3 CARDS', 50, 121, 6.2, '#ffffff')
    save(p.image(), name, 220)
pack('pack', '#8a3ae0', '#4a1f9a', '#e0409a', '#7de8ff', 'CARD PACK', '#ffd34d')
pack('pack_gold', '#ffd34d', '#c8861c', '#fff0a8', '#ff4a7a', 'GOLDEN PACK', '#fff3b8')

# ---- finishes: a sparkle that drifts (wraps round), and stars for the void
def tile(name, n, w, h, draw, seed):
    p = Pic(w, h, 2); r = random.Random(seed)
    for _ in range(n):
        x, y, s = r.uniform(0, w), r.uniform(0, h), r.random()
        for dx in (-w, 0, w):
            for dy in (-h, 0, h): draw(p, x + dx, y + dy, s, r)
    save(p.image(), name); open(os.path.join(OUT, name + '.png.mcmeta'), 'w').write('{"texture": {"blur": true, "clamp": false}}\n')
tile('sparkle', 26, 64, 64, lambda p, x, y, s, r: p.spark(x, y, 1.4 + s * s * 5.5, '#ffffff', .55 + s * .45), 4)
tile('stars', 90, 64, 64, lambda p, x, y, s, r: p.disc(x, y, .25 + s ** 5 * .9, (('#ffffff', '#d8b0ff', '#8affd8')[int(s * 300) % 3], .35 + s * .65)), 9)

# ---- none of your business
p = Pic(30, 27, 6); y = '#ffd12a'; p.blob([(4, 17), (11, 13.6), (19, 13.6), (27, 9), (28.6, 14), (25, 22), (14, 24), (6, 22)], p.lin(4, 9, 28, 24, light(y, .35), y, '#e09a14'), '#7a4a08', .7); p.disc(11, 8.6, 7, p.rad(11, 8.6, 8, light(y, .5), y, '#e8a81c', fx=9, fy=6), '#7a4a08', .7); p.blob([(5, 9), (1.4, 9), (.6, 10.8), (4, 11.6), (6.4, 11.2)], '#ff8a2c', '#7a300c', .5); p.disc(8.6, 7, 1.3, '#1a1014'); p.disc(8.2, 6.6, .5, '#ffffff'); p.blob([(17, 16), (24, 14.4), (23, 19), (19, 20.4)], '#f0b01c', '#7a4a08', .5); save(p.image(), 'duck')
p = Pic(60, 34, 6); p.glow(30, 17, 28, '#3aff9a', .5); p.blob([(2, 17), (14, 6), (30, 1.4), (46, 6), (58, 17), (46, 28), (30, 32.6), (14, 28)], p.rad(30, 17, 30, '#e0ffec', '#6affb8', '#0a5a38'), '#021008', 1); p.disc(30, 17, 12.4, p.rad(30, 17, 12.4, '#0a2a1c', '#04140c', '#000000')); [p.seg(30 + math.cos(t) * 5, 17 + math.sin(t) * 5, 30 + math.cos(t) * 11.4, 17 + math.sin(t) * 11.4, .6, '#3aff9a') for t in [i * .39 for i in range(16)]]; p.ell(30, 17, 2.4, 9.4, '#000000'); p.disc(26, 12, 2, '#ffffff'); save(p.image(), 'eye')

# ---- every card once more in grey, for solid gold and void ones: lifted like a stamped coin, tinted by the game
SRC = os.path.join(OUT, '../cards'); DST = os.path.join(OUT, '../cards/plain'); os.makedirs(DST, exist_ok=True)
for f in sorted(os.listdir(SRC)):
    if not f.endswith('.png'): continue
    im = Image.open(os.path.join(SRC, f)).convert('L').resize((W, H), Image.BOX); v = np.asarray(im).astype(float) / 255; lo, hi = np.percentile(v, (3, 96)); v = np.clip((v - lo) / max(.05, hi - lo), 0, 1)
    s = np.asarray(im.filter(ImageFilter.GaussianBlur(.8))).astype(float) / 255; gy, gx = np.gradient(s); out = np.clip(.2 + .66 * v ** .9 - (gx + gy) * 1.35, .06, 1)
    Image.fromarray((out * 255).astype(np.uint8)).quantize(24).save(os.path.join(DST, f)); open(os.path.join(DST, f + '.mcmeta'), 'w').write('{"texture": {"blur": true, "clamp": true}}\n')
