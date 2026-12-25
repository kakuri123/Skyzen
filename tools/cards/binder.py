"""Draws the binder itself: card frames, shines, leather covers, pocket pages. python3 binder.py"""
import os, math, random
import cairocffi as cairo
import numpy as np
from PIL import Image, ImageFilter
from kit import rgb, mix, light, dark, Art

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/skyzen/textures/gui/binder')
os.makedirs(OUT, exist_ok=True)


class Pic(Art):
    def __init__(self, w, h, z):
        self.w, self.h, self.z = w, h, z
        self.s = cairo.ImageSurface(cairo.FORMAT_ARGB32, round(w * z), round(h * z)); self.c = cairo.Context(self.s); self.c.scale(z, z); self.r = random.Random(7)

    def image(self):
        a = np.frombuffer(self.s.get_data(), np.uint8).reshape(self.s.get_height(), self.s.get_width(), 4).astype(float)
        al = a[:, :, 3:4]; c = np.where(al > 0, a[:, :, 2::-1] * 255 / np.maximum(al, 1), 0)
        return Image.fromarray(np.concatenate([np.clip(c, 0, 255), al], 2).round().astype(np.uint8), 'RGBA')


def save(im, name, colours=0):
    if colours: im = im.quantize(colours, method=Image.FASTOCTREE, dither=Image.NONE)
    im.save(os.path.join(OUT, name + '.png')); open(os.path.join(OUT, name + '.png.mcmeta'), 'w').write('{"texture": {"blur": true, "clamp": true}}\n')


CW, CH = 92, 107
TIERS = {'bronze': '#cd7f32', 'silver': '#b9c4d6', 'gold': '#ffc93d', 'diamond': '#5fe6ff', 'promo': '#ff7ac8', 'secret': '#5affb0', 'plain': '#e8ecf4', 'locked': '#3a3650'}

def frame(name, col):
    p = Pic(CW, CH, 4); lock = name == 'locked'
    p.rect(0, 0, CW, CH, '#07060c', 5)
    metal = p.lin(0, 0, CW, CH, light(col, .55), col, dark(col, .35), light(col, .4), col, dark(col, .45), light(col, .2)) if not lock else p.lin(0, 0, CW, CH, light(col, .12), col, dark(col, .3))
    if name == 'promo': metal = p.lin(0, 0, CW, CH, '#ff9ad4', '#ffd98a', '#9dffcf', '#8ad4ff', '#c79aff', '#ff9ad4')
    if name == 'diamond': metal = p.lin(0, 0, CW, CH, '#f0feff', '#5fe6ff', '#2a8ad8', '#d8fbff', '#5fe6ff', '#7a8cff', '#c8f8ff')
    if name == 'secret': metal = p.lin(0, 0, CW, CH, '#7dffc8', '#1a0f30', '#5affb0', '#120a24', '#8a5cff', '#160c2c', '#5affb0')
    p.rect(.6, .6, CW - 1.2, CH - 1.2, metal, 4.5)
    p.rect(1.2, 1.2, CW - 2.4, CH - 2.4, None, 4, ('#ffffff', .12 if lock else .45), .4)
    p.rect(3, 3, CW - 6, CH - 6, dark(col, .72), 2.4)
    p.rect(3.4, 3.4, CW - 6.8, 64.2, '#07060c', 1.6)
    # the panel under the picture
    p.rect(3.6, 68.6, CW - 7.2, CH - 72.2, p.lin(0, 68, 0, CH, mix('#1a1626', col, .3 if not lock else .1), mix('#0d0b14', col, .1)), 1.8)
    p.rect(3.6, 68.6, CW - 7.2, 11.4, p.lin(0, 68, 0, 80, mix('#1a1626', col, .62 if not lock else .16), mix('#120f1c', col, .34 if not lock else .08)), 1.6)
    p.seg(6, 80.2, CW - 6, 80.2, .45, (light(col, .3), .25 if lock else .75))
    if not lock:   # little corner studs
        for x, y in ((2.3, 2.3), (CW - 2.3, 2.3), (2.3, CH - 2.3), (CW - 2.3, CH - 2.3)): p.disc(x, y, 1.3, dark(col, .5)); p.disc(x - .2, y - .2, .8, light(col, .7))
    # the hole for the picture: 84 x 63 at (4, 4)
    p.c.set_operator(cairo.OPERATOR_CLEAR); p.rect(4, 4, 84, 63, '#000000', 1.2); p.c.set_operator(cairo.OPERATOR_OVER)
    save(p.image(), 'frame_' + name)

for k, v in TIERS.items(): frame(k, v)

# soft shadow under a card
p = Pic(CW + 24, CH + 24, 1); p.rect(12, 14, CW, CH, '#000000', 5); save(p.image().filter(ImageFilter.GaussianBlur(5)), 'shadow')

# the shines: a slanted white band, and a rainbow that repeats every 128 px (the picture is two repeats wide)
yy, xx = np.mgrid[0:128, 0:128].astype(float)
d = (xx + yy * .45) - 92; a = np.clip(1 - np.abs(d) / 26, 0, 1) ** 1.6 * 150 + np.clip(1 - np.abs(d - 34) / 6, 0, 1) * 70
a *= np.clip(np.minimum(xx, 127 - xx) / 6, 0, 1)
save(Image.fromarray(np.dstack([np.full_like(a, 255)] * 3 + [np.clip(a, 0, 255)]).astype(np.uint8), 'RGBA'), 'sheen')
yy, xx = np.mgrid[0:128, 0:256].astype(float)
t = ((xx + yy) / 128) % 1; hsv = np.dstack([t * 255, np.full_like(t, 150), np.full_like(t, 255)]).astype(np.uint8)
c = np.asarray(Image.fromarray(hsv, 'HSV').convert('RGB')); al = 60 + 58 * np.sin((xx + yy) / 128 * 2 * np.pi * 2) + 26 * np.sin((xx + yy) / 128 * 2 * np.pi * 7)
save(Image.fromarray(np.dstack([c, np.clip(al, 0, 160)]).astype(np.uint8), 'RGBA'), 'holo')


# ---- leather
def leather(w, h, z, col, seed):
    r = np.random.default_rng(seed); W, H = round(w * z), round(h * z)
    n = sum(np.asarray(Image.fromarray((r.random((max(2, H // k), max(2, W // k))) * 255).astype(np.uint8)).resize((W, H), Image.BICUBIC)).astype(float) * f for k, f in ((3, .5), (7, .3), (24, .2))) / 255
    gy, gx = np.gradient(n); relief = np.clip(1 + (gx + gy) * 2.2, .72, 1.25); base = np.array([int(col[i:i + 2], 16) for i in (1, 3, 5)], float)
    yy, xx = np.mgrid[0:H, 0:W]; v = 1.12 - .35 * np.hypot((xx - W * .45) / W, (yy - H * .35) / H)
    return np.clip(base[None, None] * (relief * v * (.9 + .2 * n))[:, :, None], 0, 255).astype(np.uint8)

def put_leather(p, x, y, w, h, col, r, seed):
    im = leather(w, h, p.z, col, seed); H, W = im.shape[:2]; buf = np.zeros((H, W, 4), np.uint8); buf[:, :, 0], buf[:, :, 1], buf[:, :, 2], buf[:, :, 3] = im[:, :, 2], im[:, :, 1], im[:, :, 0], 255
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H, data=bytearray(buf.tobytes()), stride=W * 4); c = p.c; c.save()
    pat = cairo.SurfacePattern(s); m = cairo.Matrix(); m.scale(p.z, p.z); m.translate(-x, -y); pat.set_matrix(m); p.rect(x, y, w, h, pat, r); c.restore()

GOLD = '#e0b04a'
BW, BH = 580, 344          # the open binder
def hide(name, w, h, seed, r=9):   # white is 1.5 times the colour it's tinted with
    p = Pic(w, h, 2); put_leather(p, 0, 0, w, h, '#aaaaaa', r, seed); save(p.image(), name, 64)
def stitches(p, x, y, w, h, r):
    p.c.save(); p.c.set_dash([4, 2.6]); p.rect(x, y, w, h, None, r, ('#000000', .55), 1.5); p.rect(x, y - .4, w, h, None, r, ('#fff4e0', .72), .8); p.c.restore()
def corner(p, x, y, sx, sy):
    with p.at(x, y, 0, sx, sy):
        p.c.new_path(); p.c.move_to(0, 6); p.c.curve_to(0, 2, 2, 0, 6, 0); p.c.line_to(24, 0); p.c.curve_to(20, 12, 12, 20, 0, 24); p.c.close_path(); p._end(p.lin(0, 0, 22, 22, '#fff0b8', GOLD, '#8a5f1c'), '#5a3a10', .7); p.disc(6.6, 6.6, 1.7, '#8a5f1c'); p.disc(6.2, 6.2, 1.1, '#fff6d8')

hide('open_hide', BW, BH, 3); p = Pic(BW, BH, 2)
p.rect(BW / 2 - 14, 0, 28, BH, p.lin(BW / 2 - 14, 0, BW / 2 + 14, 0, ('#000000', .5), ('#ffffff', .1), ('#ffffff', .16), ('#ffffff', .1), ('#000000', .5)))
p.rect(.5, .5, BW - 1, BH - 1, None, 9, ('#08040c', .9), 1.4); stitches(p, 4.4, 4.4, BW - 8.8, BH - 8.8, 6)
for a in ((0, 0, 1, 1), (BW, 0, -1, 1), (0, BH, 1, -1), (BW, BH, -1, -1)): corner(p, *a)
save(p.image(), 'open')

# ---- the front cover (closed)
FW, FH = 284, 344
hide('cover_hide', FW, FH, 5); p = Pic(FW, FH, 2)
p.rect(0, 0, 20, FH, p.lin(0, 0, 20, 0, ('#000000', .55), ('#ffffff', .12), ('#000000', .3))); p.rect(.5, .5, FW - 1, FH - 1, None, 9, ('#08040c', .9), 1.4); stitches(p, 24, 5, FW - 29, FH - 10, 6)
corner(p, FW, 0, -1, 1); corner(p, FW, FH, -1, -1); cx, cy = FW / 2 + 9, FH * .43
for rr, w in ((74, 1.8), (69, .8)): p.ring(cx, cy, rr, w, GOLD)
for i in range(24): t = math.radians(i * 15); p.seg(cx + math.cos(t) * 62, cy + math.sin(t) * 62, cx + math.cos(t) * (66 if i % 2 else 67), cy + math.sin(t) * (66 if i % 2 else 67), 1, GOLD)
g = p.lin(cx - 50, cy - 50, cx + 50, cy + 50, '#fff3c4', GOLD, '#a8741f', '#ffe9a0')
for q, ro in ((46, -16), (46, 14), (50, -1)):   # three fanned cards, embossed
    with p.at(cx, cy + 40, ro): p.rect(-24, -78, 48, 66, ('#120a18', .72), 4, g, 2)
p.gem(cx, cy - 6, 15, GOLD); p.text('SKYZEN', cx, FH * .76, 28, g, line='#1a0f1c', lw=2.4); p.text('TROPHY BINDER', cx, FH * .76 + 23, 10.5, '#e9cf8a', line='#1a0f1c', lw=1.4)
p.rect(FW - 15, FH / 2 - 17, 15, 34, p.lin(0, FH / 2 - 17, 0, FH / 2 + 17, '#fff0b8', GOLD, '#8a5f1c'), 3, '#5a3a10', 1); p.disc(FW - 8, FH / 2, 3.4, '#8a5f1c'); p.disc(FW - 8.6, FH / 2 - .6, 2, '#fff6d8')
save(p.image(), 'cover')

# ---- a page: black, nine pockets of clear plastic. Page 272 x 326, pockets 80 x 93 (a card at 0.87)
PW, PH = 272, 326
def page(name, pockets):
    p = Pic(PW, PH, 2); p.rect(0, 0, PW, PH, p.lin(0, 0, PW, PH, '#262133', '#1b1726', '#15121e'), 4); p.rect(.5, .5, PW - 1, PH - 1, None, 4, ('#4a4262', .8), .8)
    if pockets:
        for r in range(3):
            for c in range(3):
                x, y = 12 + c * 84, 27 + r * 98.4; p.rect(x - 1.6, y - 1.6, 83.2, 96.2, '#0d0b13', 3.4, ('#3a3450', 1), .8); p.poly([(x + 6, y + 92), (x + 34, y), (x + 50, y), (x + 22, y + 92)], ('#ffffff', .022))
        for r in (1, 2): p.seg(8, 27 + r * 98.4 - 3, PW - 8, 27 + r * 98.4 - 3, .6, ('#5a5278', .5))
        p.seg(12, 21.4, PW - 12, 21.4, .7, ('#5a5278', .8))
    else: p.rect(8, 8, PW - 16, PH - 16, ('#0f0c17', .7), 4, ('#3a3450', 1), .8)
    save(p.image(), name)
page('page', True); page('page_plain', False)

# ---- rings, and the little binder the card drops into
p = Pic(34, 18, 4)
for x in (4, 30): p.ell(x, 11, 3.2, 3.2, '#050308'); p.ell(x, 11, 3.2, 3.2, None, 0, ('#5a5278', .9), .6)
p.c.new_path(); p.c.move_to(4, 11.4); p.c.curve_to(6, -2.6, 28, -2.6, 30, 11.4); p.c.set_line_cap(1)
for w, col in ((4.2, '#3a3f50'), (3.2, '#9aa4ba'), (1.7, '#dfe6f2')): p.c.set_line_width(w); p.src(col); p.c.stroke_preserve()
p.c.new_path(); p.path([(8, 4.4), (12, 1.9), (17, 1.1)], .9, '#ffffff'); save(p.image(), 'ring')
p = Pic(44, 34, 4); p.rect(1, 5, 42, 28, p.lin(0, 5, 0, 33, '#d8d8d8', '#aaaaaa', '#7a7a7a'), 3); save(p.image(), 'icon_hide')
p = Pic(44, 34, 4); p.rect(1, 5, 42, 28, None, 3, '#120818', 1.4); p.rect(4, 8, 36, 22, None, 2, ('#fff4e0', .7), .6); p.rect(1, 5, 6, 28, ('#000000', .3), 2); p.gem(24, 19, 6, GOLD); p.rect(39, 15, 5, 8, GOLD, 1, '#5a3a10', .6); save(p.image(), 'icon')

# ---- the pictures on the tabs
INK, LIT = '#150e20', ('#ffffff', .38)
def tab(name, f):
    p = Pic(20, 20, 6)
    for off, col in ((.55, LIT), (0, INK)):   # pressed into the tab: a light edge underneath
        with p.at(10 + off * .5, 10 + off): f(p, col)
    save(p.image(), 'tab_' + name)
def crossed(p, c):
    for s in (-1, 1):
        with p.at(0, 0, 45 * s): p.poly([(-1.2, 4), (-1.2, -7), (0, -9), (1.2, -7), (1.2, 4)], c); p.rect(-3.4, 4, 6.8, 1.6, c, .6); p.rect(-.9, 5.4, 1.8, 3.4, c, .7)
def skull(p, c):
    p.ell(0, -1.6, 7, 6.4, c); p.rect(-3.8, 3, 7.6, 4.6, c, 1.2); p.c.set_operator(cairo.OPERATOR_CLEAR)
    if c == INK:
        for x in (-2.9, 2.9): p.ell(x, -1.4, 1.9, 2.1, '#000000')
        p.poly([(0, 1.2), (1, 3), (-1, 3)], '#000000'); [p.rect(x, 5, .8, 2.8, '#000000') for x in (-1.9, -.4, 1.1)]
    p.c.set_operator(cairo.OPERATOR_OVER)
def amphora(p, c):
    p.blob([(-1.8, -4), (1.8, -4), (5, 0), (3, 5), (1.4, 8), (-1.4, 8), (-3, 5), (-5, 0)], c); p.rect(-2.6, -8, 5.2, 2, c, .7); p.rect(-1.6, -7, 3.2, 4, c)
    for s in (-1, 1): p.path([(s * 1.8, -5.6), (s * 5, -5.8), (s * 4.6, -1.6)], 1.3, c)
def coin(p, c):
    p.ring(0, 0, 6.6, 2, c); p.text('$', 0, 0, 9, c)
def star(p, c): p.poly([(math.sin(i * math.pi / 5) * (7.8 if i % 2 == 0 else 3.4), -math.cos(i * math.pi / 5) * (7.8 if i % 2 == 0 else 3.4) + .5) for i in range(10)], c)
def crown(p, c): p.poly([(-7, 5), (-8, -4), (-3.6, -.4), (0, -7), (3.6, -.4), (8, -4), (7, 5)], c); p.rect(-7, 5.8, 14, 1.9, c, .6)
def poster(p, c): p.ring(0, 0, 6, 1.6, c); p.disc(0, 0, 1.6, c); [p.seg(math.cos(t) * 3.6, math.sin(t) * 3.6, math.cos(t) * 9, math.sin(t) * 9, 1.8, c) for t in (0, math.pi / 2, math.pi, math.pi * 1.5)]
def wyrm(p, c): p.poly([(-8, 7), (-6, -1), (-8, -8), (-2, -4), (3, -4), (9, 1), (8, 4), (1, 4), (-1, 8)], c); (p.c.set_operator(cairo.OPERATOR_CLEAR), p.disc(1.6, -1, 1.1, '#000000'), p.c.set_operator(cairo.OPERATOR_OVER)) if c == INK else None
def fishy(p, c): p.ell(1.6, 0, 6.6, 4.4, c); p.poly([(-3.4, 0), (-9, -5), (-9, 5)], c); (p.c.set_operator(cairo.OPERATOR_CLEAR), p.disc(4.6, -1, 1.1, '#000000'), p.c.set_operator(cairo.OPERATOR_OVER)) if c == INK else None
def cut(p, c): p.poly([(-5, -7), (5, -7), (9, -2), (0, 9), (-9, -2)], c); (p.c.set_operator(cairo.OPERATOR_CLEAR), p.seg(-9, -2, 9, -2, 1, '#000000'), p.seg(-3, -2, 0, 9, .9, '#000000'), p.seg(3, -2, 0, 9, .9, '#000000'), p.c.set_operator(cairo.OPERATOR_OVER)) if c == INK else None
def dumbbell(p, c): p.seg(-6, 0, 6, 0, 2.4, c); [p.rect(x - 1.4, -h, 2.8, h * 2, c, .8) for x, h in ((-8, 3.4), (-5, 6), (5, 6), (8, 3.4))]
def arrow(p, c): p.path([(-8, 6), (-3, 0), (1, 3), (7, -5)], 2.4, c); p.poly([(9, -8), (8.6, -.6), (2.4, -5.8)], c)
def eye(p, c): p.blob([(-9, 0), (-4, -4.6), (0, -5.6), (4, -4.6), (9, 0), (4, 4.6), (0, 5.6), (-4, 4.6)], c); (p.c.set_operator(cairo.OPERATOR_CLEAR), p.disc(0, 0, 3.4, '#000000'), p.c.set_operator(cairo.OPERATOR_OVER), p.ell(0, 0, 1, 2.7, c)) if c == INK else None
for n, f in (('casino', lambda p, c: p.poly([(0, -8.4), (6, 0), (0, 8.4), (-6, 0)], c)), ('myths', amphora), ('the_hunt', crossed), ('raids', skull), ('fortune', coin), ('oddities', lambda p, c: p.text('?', 0, 0, 18, c)), ('promos', star), ('pulls', crown), ('bounties', poster), ('dragons_nest', wyrm), ('deep_end', fishy), ('the_hollows', cut), ('the_grind', dumbbell), ('money_moves', arrow), ('secrets', eye)): tab(n, f)
