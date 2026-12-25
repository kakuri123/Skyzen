"""Draws the nucleus scratch card: the geode ticket, its hexagons, the crystal seals and the drill. python3 nucleus.py"""
import math, os
import cairocffi as cairo
import numpy as np
from PIL import Image, ImageFilter
from kit import mix, light, dark
import binder
from binder import Pic

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/skyzen/textures/gui/nucleus')
os.makedirs(OUT, exist_ok=True)
def save(im, name): im.save(os.path.join(OUT, name + '.png')); open(os.path.join(OUT, name + '.png.mcmeta'), 'w').write('{"texture": {"blur": true, "clamp": true}}\n')

W, H, R = 172, 250, 27
GEMS = ['#3fe07a', '#ff9d2e', '#ffe23c', '#3fb4ff', '#b05cff', '#ff3f5e', '#ff5fc0']
def hexagon(r, x=0, y=0): return [(x + math.sin(math.radians(60 * i)) * r, y - math.cos(math.radians(60 * i)) * r) for i in range(6)]

# ---- the ticket: a slab of stone cracked open, crystals growing in from the edges
p = Pic(W, H, 4); p.r.seed(11); c = p.c
edge = []
for i in range(64):   # a chipped outline
    t = i / 64 * 4; s, f = int(t), t % 1
    x, y = ((f * W, 0), (W, f * H), (W - f * W, H), (0, H - f * H))[s]; j = p.r.uniform(1, 3.4) if .03 < f < .97 else 5
    edge.append((min(W - j, max(j, x)), min(H - j, max(j, y))))
p.poly(edge, p.lin(0, 0, W, H, '#57516b', '#3a3550', '#262238'), '#0c0914', 1.6)
c.save(); c.new_path(); [c.line_to(*q) for q in edge]; c.close_path(); c.clip()
for _ in range(240):   # stone speckle
    x, y = p.r.uniform(0, W), p.r.uniform(0, H); p.ell(x, y, p.r.uniform(.4, 1.7), p.r.uniform(.3, 1), (p.r.choice(('#6d6684', '#1e1a2c', '#7f789a')), p.r.uniform(.2, .55)), p.r.uniform(0, 180))
inner = [(x + (W / 2 - x) * .075, y + (H / 2 - y) * .055) for x, y in edge]
p.poly(inner, p.rad(W / 2, H * .45, H * .62, '#3a2a78', '#1f1748', '#0e0a24'), '#0a0716', 2); p.poly(inner, None, ('#a58af0', .55), .7)
c.save(); c.new_path(); [c.line_to(*q) for q in inner]; c.close_path(); c.clip()
p.glow(W / 2, H * .44, 92, '#7a5cff', .5)
def shard(x, y, h, rot, col): p.glow(x, y, h * .8, col, .22); p.crystal(x, y, h * .3, h, col, rot)
for side in (-1, 1):
    x0 = 8 if side < 0 else W - 8
    for i in range(13):
        y = 15 + i * 18 + p.r.uniform(-4, 4); h = p.r.uniform(8, 19); shard(x0 - side * -1 * 0, y, h, (90 if side < 0 else -90) + p.r.uniform(-26, 26), p.r.choice(GEMS))
for i in (0, 1, 7, 8): shard(12 + i * 18.5, H - 9, p.r.uniform(6, 12), p.r.uniform(-20, 20), p.r.choice(GEMS))
for i in (0, 1, 7, 8): shard(12 + i * 18.5, 10, p.r.uniform(4, 9), 180 + p.r.uniform(-20, 20), p.r.choice(GEMS))
p.c.rectangle(0, 0, W, H); p.src(p.rad(W / 2, H * .47, H * .5, ('#120c2c', .82), ('#120c2c', .7), ('#120c2c', 0))); c.fill()
c.restore()
for _ in range(16): p.spark(p.r.uniform(10, W - 10), p.r.uniform(8, H - 8), p.r.uniform(.8, 2), '#ffffff', p.r.uniform(.3, .8))
c.restore(); save(p.image(), 'ticket')

# ---- a hexagon: what's behind the seal
HW, HH = 50, 58
p = Pic(HW, HH, 6); x, y = HW / 2, HH / 2
p.poly(hexagon(R + 1.4, x, y), '#07050f'); p.poly(hexagon(R, x, y), p.lin(0, 0, 0, HH, '#4b3d86', '#2a2056', '#191236')); p.poly(hexagon(R - 2.6, x, y), p.rad(x, y - 8, 30, '#5b4aa6', '#2c2260', '#1a133c')); p.poly(hexagon(R - 2.6, x, y), None, ('#0a0716', .6), .6)
save(p.image(), 'hex')
# the rim, in white, tinted in game; it glows past the hexagon, so its picture is bigger
RW, RH = 74, 82
p = Pic(RW, RH, 5); p.poly(hexagon(R - .4, RW / 2, RH / 2), None, '#ffffff', 1.7); im = p.image(); g = Pic(RW, RH, 5); g.poly(hexagon(R - .4, RW / 2, RH / 2), None, '#ffffff', 4); gl = g.image().filter(ImageFilter.GaussianBlur(13)); a = np.asarray(gl).astype(float); a[:, :, :3] = 255
b = Image.fromarray(a.astype(np.uint8), 'RGBA'); b.alpha_composite(im); save(b, 'rim')

# ---- the seal: a cut crystal seen from above, in greys, tinted in game
p = Pic(HW, HH, 6); o, m, i_ = hexagon(R, x, y), hexagon(R * .66, x, y), hexagon(R * .4, x, y)
sh = [.86, .66, .5, .42, .6, .96]
def grey(v): v = max(0, min(1, v)); return '#%02x%02x%02x' % ((round(v * 255),) * 3)
p.poly(o, grey(.3))
for k in range(6):
    n = (k + 1) % 6; mo = ((o[k][0] + o[n][0]) / 2, (o[k][1] + o[n][1]) / 2); mm = ((m[k][0] + m[n][0]) / 2, (m[k][1] + m[n][1]) / 2)
    p.poly([o[k], mo, m[k]], grey(sh[k] - .08)); p.poly([mo, o[n], m[n]], grey(sh[k] + .05)); p.poly([mo, m[n], m[k]], grey(sh[k] + .12)); p.poly([m[k], m[n], i_[n], i_[k]], grey(sh[k] * .9 + .16))
p.poly(i_, p.lin(x - 10, y - 10, x + 10, y + 10, '#ffffff', grey(.8), grey(.62)))
for k in range(6): p.seg(*o[k], *m[k], .5, ('#ffffff', .5)); p.seg(*m[k], *i_[k], .5, ('#ffffff', .5))
p.poly(o, None, grey(.22), 1)
save(p.image(), 'seal')
p = Pic(HW, HH, 6)   # the white glints on it, not tinted
for k in range(6): p.seg(*m[k], *m[(k + 1) % 6], .5, ('#ffffff', .35)); p.seg(*i_[k], *i_[(k + 1) % 6], .6, ('#ffffff', .6))
p.poly([i_[5], i_[0], i_[1], (x, y - 2)], ('#ffffff', .28)); p.spark(x - 7, y - 8, 5); p.spark(x + 9, y + 12, 2.4); p.spark(x + 12, y - 12, 1.6)
save(p.image(), 'glint')

# ---- the drill, four turns of it side by side, tip at (4, 20) of each 48 x 40 frame
D = Pic(48 * 4, 40, 6)
for f in range(4):
    with D.at(48 * f + 4, 20):
        cone = [(0, 0), (17, -7.4), (17, 7.4)]; D.poly(cone, D.lin(0, -7, 0, 7, '#f2f7ff', '#9fb0c8', '#56647e'), '#141826', .9); D.c.save(); D.c.new_path(); [D.c.line_to(*q) for q in cone]; D.c.close_path(); D.c.clip()
        for k in range(-1, 5): u = k * 5 + f * 1.25; D.taper([(u, -8), (u + 2.4, 0), (u + 1.2, 8)], 1.7, 1.7, ('#26304a', .8)); D.taper([(u + 1.5, -8), (u + 3.9, 0), (u + 2.7, 8)], .7, .7, ('#ffffff', .75))
        D.c.restore(); D.rect(16.4, -8.4, 4, 16.8, D.lin(0, -8, 0, 8, '#ffe9a0', '#e0a93a', '#8a5f1c'), 1.2, '#2c1c08', .8)
        D.rect(20, -6.4, 17, 12.8, D.lin(0, -6, 0, 6, '#6fe0b8', '#2a9c7a', '#14584a'), 2.4, '#0a241e', .9); D.gem(28.6, .4, 4, '#ff5fc0'); D.rect(22, -4.6, 2, 9.2, ('#ffffff', .3), 1); D.rect(36, -4, 6, 8, D.lin(0, -4, 0, 4, '#5a6480', '#2c3450'), 1.6, '#0c1020', .8); D.rect(26, 6, 5, 9, D.lin(26, 0, 31, 0, '#5a6480', '#2c3450'), 1.6, '#0c1020', .8)
save(D.image(), 'drill')

if __name__ == '__main__':
    from PIL import ImageDraw
    g = lambda n: Image.open(os.path.join(OUT, n + '.png')).convert('RGBA'); z = 4; S = Image.new('RGBA', (W * z + 700, H * z), '#7fa4d8'); S.alpha_composite(g('ticket'))
    dx, dy = R * math.sqrt(3) + 2, R * 1.5 + 2; pos = [(-.5, -1), (.5, -1), (1, 0), (.5, 1), (-.5, 1), (-1, 0), (0, 0)]
    for k, (a, b) in enumerate(pos):
        X, Y = round((W / 2 + a * dx - HW / 2) * z), round((H * .43 + b * dy - HH / 2) * z); s = (HW * z, HH * z); S.alpha_composite(g('hex').resize(s, 1), (X, Y))
        if k not in (0, 1): t = np.asarray(g('seal').resize(s, 1)).astype(float); co = [int(GEMS[k][i:i + 2], 16) / 255 for i in (1, 3, 5)]; t[:, :, :3] *= co; S.alpha_composite(Image.fromarray(t.astype(np.uint8), 'RGBA'), (X, Y)); S.alpha_composite(g('glint').resize(s, 1), (X, Y))
        else: S.alpha_composite(g('rim').resize((RW * z, RH * z), 1), (X - 48, Y - 48))
    d = g('drill').resize((192 * z, 40 * z), 1).crop((0, 0, 48 * z, 40 * z)); S.alpha_composite(d, (W * z + 40, 100)); S.alpha_composite(g('drill').resize((192 * 3, 120), 1), (W * z + 40, 400)); S.convert('RGB').save('/tmp/nuc.png')
