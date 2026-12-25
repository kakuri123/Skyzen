"""A small drawing kit for the trophy cards: shapes on a 112x84 canvas, drawn big, shrunk to pixels, few colours."""
import math, random
import cairocffi as cairo
import numpy as np
from PIL import Image

W, H, SS = 112, 84, 8


def rgb(c):
    c = c.lstrip('#')
    return tuple(int(c[i:i + 2], 16) / 255 for i in (0, 2, 4))


def mix(a, b, t):
    a, b = rgb(a), rgb(b)
    return '#' + ''.join('%02x' % round(255 * (x + (y - x) * t)) for x, y in zip(a, b))


def light(c, t=.35): return mix(c, '#ffffff', t)
def dark(c, t=.4): return mix(c, '#000008', t)


class Art:
    def __init__(self, seed=1):
        self.s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W * SS, H * SS)
        self.c = cairo.Context(self.s)
        self.c.scale(SS, SS)
        self.r = random.Random(seed)

    # paint: '#rrggbb', ('#rrggbb', alpha), or a gradient made by lin()/rad()
    def src(self, p):
        if isinstance(p, str): self.c.set_source_rgb(*rgb(p))
        elif isinstance(p, tuple): self.c.set_source_rgba(*rgb(p[0]), p[1])
        else: self.c.set_source(p)

    def lin(self, x0, y0, x1, y1, *stops):
        g = cairo.LinearGradient(x0, y0, x1, y1)
        return self._stops(g, stops)

    def rad(self, x, y, r, *stops, fx=None, fy=None):
        g = cairo.RadialGradient(fx if fx is not None else x, fy if fy is not None else y, 0, x, y, r)
        return self._stops(g, stops)

    def _stops(self, g, stops):
        for i, s in enumerate(stops):
            t = i / max(1, len(stops) - 1)
            if isinstance(s, tuple): g.add_color_stop_rgba(t, *rgb(s[0]), s[1])
            else: g.add_color_stop_rgb(t, *rgb(s))
        return g

    def bg(self, *cols):
        self.c.rectangle(0, 0, W, H); self.src(self.lin(0, 0, 0, H, *cols)); self.c.fill()

    def poly(self, pts, p, line=None, lw=1):
        self.c.new_path()
        for q in pts: self.c.line_to(*q)
        self.c.close_path(); self._end(p, line, lw)

    def blob(self, pts, p, line=None, lw=1):
        """A smooth closed shape through the points."""
        n = len(pts); self.c.new_path(); self.c.move_to(*pts[0])
        for i in range(n):
            a, b, c, d = pts[i - 1], pts[i], pts[(i + 1) % n], pts[(i + 2) % n]
            self.c.curve_to(b[0] + (c[0] - a[0]) / 6, b[1] + (c[1] - a[1]) / 6, c[0] - (d[0] - b[0]) / 6, c[1] - (d[1] - b[1]) / 6, *c)
        self._end(p, line, lw)

    def path(self, pts, w, p, cap=True):
        """A smooth open line through the points."""
        n = len(pts); self.c.new_path(); self.c.move_to(*pts[0])
        for i in range(n - 1):
            a, b, c, d = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(n - 1, i + 2)]
            self.c.curve_to(b[0] + (c[0] - a[0]) / 6, b[1] + (c[1] - a[1]) / 6, c[0] - (d[0] - b[0]) / 6, c[1] - (d[1] - b[1]) / 6, *c)
        self.c.set_line_width(w); self.c.set_line_cap(1 if cap else 0); self.c.set_line_join(1); self.src(p); self.c.stroke()

    def taper(self, pts, w0, w1, p):
        """A line that goes from w0 wide to w1 wide."""
        n = 40
        def at(t):
            t *= len(pts) - 1; i = min(len(pts) - 2, int(t)); f = t - i
            a, b, c, d = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(len(pts) - 1, i + 2)]
            return tuple(.5 * (2 * b[k] + (c[k] - a[k]) * f + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * f * f + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * f ** 3) for k in (0, 1))
        L, R = [], []
        for i in range(n + 1):
            t = i / n; x, y = at(t); x2, y2 = at(min(1, t + .01)); x1, y1 = at(max(0, t - .01))
            a = math.atan2(y2 - y1, x2 - x1) + math.pi / 2; w = (w0 + (w1 - w0) * t) / 2
            L.append((x + math.cos(a) * w, y + math.sin(a) * w)); R.append((x - math.cos(a) * w, y - math.sin(a) * w))
        self.poly(L + R[::-1], p)

    def seg(self, x0, y0, x1, y1, w, p):
        self.c.new_path(); self.c.move_to(x0, y0); self.c.line_to(x1, y1); self.c.set_line_width(w); self.c.set_line_cap(1); self.src(p); self.c.stroke()

    def ell(self, x, y, rx, ry, p, rot=0, line=None, lw=1):
        self.c.save(); self.c.translate(x, y); self.c.rotate(math.radians(rot)); self.c.scale(rx, ry); self.c.new_path(); self.c.arc(0, 0, 1, 0, 2 * math.pi); self.c.restore(); self._end(p, line, lw)

    def disc(self, x, y, r, p, line=None, lw=1): self.ell(x, y, r, r, p, 0, line, lw)

    def ball(self, x, y, r, c):
        self.disc(x, y, r, self.rad(x, y, r * 1.15, light(c, .55), c, dark(c, .5), fx=x - r * .4, fy=y - r * .4))

    def ring(self, x, y, r, w, p, a0=0, a1=360, ry=None, rot=0):
        self.c.save(); self.c.translate(x, y); self.c.rotate(math.radians(rot)); self.c.scale(1, (ry or r) / r); self.c.new_path(); self.c.arc(0, 0, r, math.radians(a0), math.radians(a1)); self.c.restore()
        self.c.set_line_width(w); self.c.set_line_cap(1); self.src(p); self.c.stroke()

    def rect(self, x, y, w, h, p, r=0, line=None, lw=1):
        c = self.c; c.new_path()
        if r <= 0: c.rectangle(x, y, w, h)
        else:
            for cx, cy, a in ((x + w - r, y + r, -90), (x + w - r, y + h - r, 0), (x + r, y + h - r, 90), (x + r, y + r, 180)): c.arc(cx, cy, r, math.radians(a), math.radians(a + 90))
            c.close_path()
        self._end(p, line, lw)

    def _end(self, p, line=None, lw=1):
        if p is not None:
            self.src(p); (self.c.fill_preserve if line else self.c.fill)()
        if line: self.src(line); self.c.set_line_width(lw); self.c.set_line_join(1); self.c.stroke()

    def at(self, x, y, rot=0, s=1, sy=None):
        """with art.at(...): draw in a moved, turned, scaled space."""
        art = self
        class M:
            def __enter__(m): art.c.save(); art.c.translate(x, y); art.c.rotate(math.radians(rot)); art.c.scale(s, sy or s)
            def __exit__(m, *a): art.c.restore()
        return M()

    def clip_rect(self, x, y, w, h): self.c.save(); self.c.new_path(); self.c.rectangle(x, y, w, h); self.c.clip()
    def unclip(self): self.c.restore()

    # ---- light and weather
    def glow(self, x, y, r, c, a=.7): self.ell(x, y, r, r, self.rad(x, y, r, (c, a), (c, a * .35), (c, 0)))
    def rays(self, x, y, n, c, a=.18, rot=0, r=150, share=.5):
        for i in range(n):
            t = math.radians(rot + 360 * i / n); d = math.pi / n * share
            self.poly([(x, y), (x + math.cos(t - d) * r, y + math.sin(t - d) * r), (x + math.cos(t + d) * r, y + math.sin(t + d) * r)], (c, a))
    def stars(self, n, ymax=H, c='#ffffff'):
        for _ in range(n): self.disc(self.r.uniform(0, W), self.r.uniform(0, ymax), self.r.choice((.35, .45, .7)), (c, self.r.uniform(.4, 1)))
    def spark(self, x, y, s, c='#ffffff', a=1):
        k = s * .16; self.poly([(x, y - s), (x + k, y - k), (x + s, y), (x + k, y + k), (x, y + s), (x - k, y + k), (x - s, y), (x - k, y - k)], (c, a))
    def sparks(self, n, c='#ffffff', lo=1.2, hi=3, x0=0, x1=W, y0=0, y1=H):
        for _ in range(n): self.spark(self.r.uniform(x0, x1), self.r.uniform(y0, y1), self.r.uniform(lo, hi), c, self.r.uniform(.6, 1))
    def moon(self, x, y, r, c='#f4efd8'):
        self.glow(x, y, r * 2.4, c, .45); self.disc(x, y, r, self.rad(x, y, r, light(c, .4), c, dark(c, .12)))
        for dx, dy, q in ((-.35, -.2, .2), (.25, .3, .26), (.35, -.35, .13), (-.2, .45, .12)): self.disc(x + dx * r, y + dy * r, q * r, (dark(c, .25), .5))
    def cloud(self, x, y, s, c='#ffffff', a=1):
        for dx, dy, q in ((-1.1, .1, .62), (-.4, -.35, .8), (.45, -.2, .72), (1.15, .15, .55), (0, .2, .8)): self.disc(x + dx * s, y + dy * s, q * s, (c, a))
    def hills(self, y, amp, p, rough=1, n=9):
        ph = [self.r.uniform(0, 6.28) for _ in range(3)]
        pts = [(x, y - amp * (.5 * math.sin(x / 17 + ph[0]) + .3 * math.sin(x / 8 + ph[1]) * rough + .2 * math.sin(x / 3.7 + ph[2]) * rough)) for x in range(-2, W + 4, 2)]
        self.poly([(-2, H + 2)] + pts + [(W + 2, H + 2)], p)
    def peaks(self, y, amp, p, n=7):
        pts = [(-4, H + 2)]
        for i in range(n * 2 + 1): pts.append((-4 + (W + 8) * i / (n * 2), y - (amp * self.r.uniform(.6, 1) if i % 2 else amp * self.r.uniform(0, .25))))
        self.poly(pts + [(W + 4, H + 2)], p)
    def water(self, y, a, b, shine='#ffffff'):
        self.c.rectangle(0, y, W, H - y); self.src(self.lin(0, y, 0, H, a, b)); self.c.fill()
        for _ in range(26):
            yy = self.r.uniform(y + 1, H); w = self.r.uniform(2, 9) * (.5 + (yy - y) / (H - y)); x = self.r.uniform(0, W); self.seg(x, yy, x + w, yy, .5, (shine, self.r.uniform(.12, .4)))
    def vignette(self, a=.5): self.c.rectangle(0, 0, W, H); self.src(self.rad(W / 2, H / 2, 74, ('#000010', 0), ('#000010', 0), ('#000010', a))); self.c.fill()
    def snow(self, n):
        for _ in range(n): self.disc(self.r.uniform(0, W), self.r.uniform(0, H), self.r.choice((.4, .6, .9)), ('#ffffff', self.r.uniform(.5, 1)))
    def flame(self, x, y, s, a='#ff7a1c', b='#ffe27a'):
        self.glow(x, y - s * .6, s * 2.6, a, .5)
        self.blob([(x, y - 2 * s), (x + .55 * s, y - 1.0 * s), (x + .62 * s, y - .3 * s), (x, y), (x - .62 * s, y - .3 * s), (x - .4 * s, y - 1.1 * s)], a)
        self.blob([(x, y - 1.2 * s), (x + .32 * s, y - .5 * s), (x, y - .05 * s), (x - .32 * s, y - .5 * s)], b)

    # ---- things
    def coin(self, x, y, r, ry=None, rot=0, c='#f7c843'):
        ry = ry or r; self.ell(x, y + r * .16, r, ry, dark(c, .55), rot); self.ell(x, y, r, ry, c, rot, dark(c, .35), r * .14)
        self.ell(x, y, r * .66, ry * .66, self.lin(x - r, y - r, x + r, y + r, light(c, .55), dark(c, .12)), rot); self.ell(x - r * .3, y - ry * .35, r * .2, ry * .14, ('#ffffff', .9), rot - 20)
    def pile(self, x, y, w, h, n=70, c='#f7c843', r=2.6):
        self.poly([(x - w, y), (x - w * .5, y - h * .55), (x, y - h), (x + w * .5, y - h * .55), (x + w, y)], dark(c, .45))
        P = []
        for _ in range(n):
            t = self.r.random(); P.append((x + self.r.uniform(-1, 1) * w * (1 - t) * .96, y - t * h))
        for q in sorted(P, key=lambda q: q[1]): self.coin(q[0], q[1], r, r * self.r.uniform(.35, .8), self.r.uniform(-25, 25), c)
    def gem(self, x, y, s, c, rot=0):
        with self.at(x, y, rot):
            t = [(-s * .55, -s * .6), (s * .55, -s * .6), (s, -s * .1), (0, s), (-s, -s * .1)]
            self.poly(t, c, dark(c, .55), s * .12)
            self.poly([t[0], t[1], (s * .4, -s * .1), (-s * .4, -s * .1)], light(c, .55)); self.poly([t[4], t[0], (-s * .4, -s * .1)], light(c, .25)); self.poly([t[1], t[2], (s * .4, -s * .1)], dark(c, .12))
            self.poly([t[4], (-s * .4, -s * .1), t[3]], dark(c, .15)); self.poly([(-s * .4, -s * .1), (s * .4, -s * .1), t[3]], c); self.poly([(s * .4, -s * .1), t[2], t[3]], dark(c, .32))
            self.poly([(-s * .4, -s * .5), (-s * .05, -s * .5), (-s * .25, -s * .2)], ('#ffffff', .8))
    def crystal(self, x, y, w, h, c, rot=0):
        with self.at(x, y, rot):
            self.poly([(-w / 2, 0), (-w / 2, -h * .7), (0, -h), (w / 2, -h * .72), (w / 2, 0)], c); self.poly([(-w / 2, 0), (-w / 2, -h * .7), (0, -h), (-w * .1, 0)], light(c, .4)); self.poly([(w * .2, 0), (0, -h), (w / 2, -h * .72), (w / 2, 0)], dark(c, .35))
    def card(self, x, y, w, rot=0, c='#5b2fa8', face=None, sx=1):
        h = w * 1.4
        with self.at(x, y, rot, sx, 1):
            self.rect(-w / 2 + 1, -h / 2 + 1.4, w, h, ('#000010', .45), w * .1); self.rect(-w / 2, -h / 2, w, h, '#f2ead6', w * .1); self.rect(-w * .43, -h * .45, w * .86, h * .9, self.lin(0, -h / 2, 0, h / 2, light(c, .2), dark(c, .45)), w * .06)
            if face: face(w, h)
            else:
                self.poly([(0, -h * .24), (w * .27, 0), (0, h * .24), (-w * .27, 0)], '#e9c46a'); self.poly([(0, -h * .16), (w * .18, 0), (0, h * .16), (-w * .18, 0)], dark(c, .45)); self.disc(0, 0, w * .06, '#e9c46a')
    def chest(self, x, y, s, open=0, c='#8a5528', g='#f0c04a'):
        with self.at(x, y, 0, s):
            if open:
                self.poly([(-10, -8), (-8.5, -8 - 6 * open), (8.5, -8 - 6 * open), (10, -8)], dark(c, .25), dark(c, .6), .6); self.poly([(-8.8, -8.6), (-7.8, -7.6 - 5 * open), (7.8, -7.6 - 5 * open), (8.8, -8.6)], dark(c, .65)); self.glow(0, -8, 15, '#ffd95a', .8)
                for i in range(9): self.coin(-7.4 + i * 1.85, -8 - (i % 3) * .9, 1.9, 1.4)
            else:
                self.c.new_path(); self.c.move_to(-10, -7); self.c.curve_to(-10, -15, 10, -15, 10, -7); self.c.close_path(); self._end(self.lin(0, -14, 0, -7, light(c, .2), c), dark(c, .6), .6)
            self.rect(-10, -8, 20, 9, self.lin(0, -8, 0, 1, light(c, .12), dark(c, .3)), .6, dark(c, .6), .6)
            for q in (-7.6, 5.6): self.rect(q, -8, 2, 9, g)
            self.rect(-10, -8, 20, 1.5, g); self.rect(-1.8, -8.6, 3.6, 4.4, light(g, .2), .5, dark(g, .5), .5); self.disc(0, -6.4, .7, '#2a1a08')
    def sword(self, x, y, L, rot=0, c='#dfe7f2', g='#e0a93a'):
        with self.at(x, y, rot):
            w = L * .075; self.poly([(-w, 0), (-w, -L * .9), (0, -L), (w, -L * .9), (w, 0)], c, dark(c, .6), w * .35); self.poly([(0, 0), (0, -L), (w, -L * .9), (w, 0)], dark(c, .28)); self.rect(-w * 3, -w * .3, w * 6, w * 1.3, g, w * .4, dark(g, .5), w * .3); self.rect(-w * .7, w, w * 1.4, L * .17, '#5a3520', w * .3); self.disc(0, L * .17 + w * 1.4, w * 1.1, g)
    def guy(self, x, y, s, c='#2b2f45', head='#e8b48a', arms=0, legs=0):
        """A little round-headed figure, feet at (x, y)."""
        with self.at(x, y, 0, s):
            self.seg(-1.3, -3.5, -1.6 - legs, 0, 1.7, dark(c, .3)); self.seg(1.3, -3.5, 1.6 + legs, 0, 1.7, dark(c, .3)); self.rect(-2.5, -9, 5, 6.2, c, 1.6)
            if arms > 0: self.seg(-2.2, -8, -4.2, -8 - 4 * arms, 1.5, c); self.seg(2.2, -8, 4.2, -8 - 4 * arms, 1.5, c)
            else: self.seg(-2.3, -8, -3.4, -4.4, 1.5, c); self.seg(2.3, -8, 3.4, -4.4, 1.5, c)
            self.disc(0, -11.2, 2.5, head); self.c.new_path(); self.c.arc(0, -11.6, 2.7, math.pi, 0); self.c.close_path(); self._end('#3a2418'); self.disc(-.9, -10.9, .35, '#1a1010'); self.disc(.9, -10.9, .35, '#1a1010')
    def hood(self, x, y, s, c='#7a1f2b', eyes='#ffd95a'):
        with self.at(x, y, 0, s):
            self.poly([(-6, 0), (-4, -11), (0, -17), (4, -11), (6, 0)], self.lin(-6, 0, 6, 0, light(c, .12), dark(c, .4))); self.ell(0, -11.4, 2.6, 3.2, '#0c0710'); self.disc(-1, -11.6, .55, eyes); self.disc(1, -11.6, .55, eyes)
    def watch(self, x, y, r, c='#e8edf6', hand=40, face='#fffaf0'):
        self.rect(x - r * .18, y - r * 1.42, r * .36, r * .4, dark(c, .25), r * .08); self.disc(x, y, r, c, dark(c, .55), r * .1); self.disc(x, y, r * .78, face)
        for i in range(12): a = math.radians(i * 30); self.seg(x + math.cos(a) * r * .6, y + math.sin(a) * r * .6, x + math.cos(a) * r * .7, y + math.sin(a) * r * .7, r * .07, '#30344a')
        a = math.radians(hand - 90); self.poly([(x, y), (x + math.cos(a - .5) * r * .68, y + math.sin(a - .5) * r * .68), (x + math.cos(a) * r * .72, y + math.sin(a) * r * .72)], ('#ff5548', .35)); self.seg(x, y, x + math.cos(a) * r * .62, y + math.sin(a) * r * .62, r * .1, '#e23b3b'); self.disc(x, y, r * .09, '#30344a')
    def fish(self, x, y, s, c='#58b7e8', rot=0, eye='#101828'):
        with self.at(x, y, rot, s):
            self.poly([(-7, 0), (-12, -5), (-10.5, 0), (-12, 5)], dark(c, .2)); self.blob([(9, 0), (4, -4.6), (-3, -4), (-8, 0), (-3, 4), (4, 4.6)], self.lin(0, -5, 0, 5, light(c, .35), c, dark(c, .25))); self.poly([(0, -4), (-3, -7.4), (-5, -3.2)], dark(c, .15)); self.poly([(1, 1), (-3, 4.5), (-3, .5)], dark(c, .2)); self.disc(5.4, -1, 1.1, '#ffffff'); self.disc(5.7, -1, .6, eye)
    def shovel(self, x, y, s, rot=0, c='#f2c14e', wood='#8a5a30'):
        with self.at(x, y, rot, s):
            self.rect(-1, -26, 2, 20, wood, .8); self.rect(-3.4, -28, 6.8, 2.6, dark(wood, .2), 1.2); self.poly([(-4.4, -8), (4.4, -8), (4.2, 0), (0, 5), (-4.2, 0)], self.lin(-4, 0, 4, 0, light(c, .5), c, dark(c, .3)), dark(c, .6), .7)
    def dragonhead(self, x, y, s, c='#3a2a5c', eye='#ff5de0', flip=False, jaw=0):
        """A horned dragon's head in profile, looking right."""
        with self.at(x, y, 0, -s if flip else s, s):
            d, l = dark(c, .4), light(c, .22)
            self.taper([(-20, 26), (-22, 12), (-14, 1), (-4, -2)], 22, 14, self.lin(-28, 0, 0, 10, d, c))
            for i, (px, py) in enumerate(((-27, 14), (-24, 5), (-18, -3))): self.poly([(px, py + 4), (px - 8, py - 5), (px + 5, py - 2)], d)
            self.taper([(-6, -7), (-14, -15), (-26, -17)], 5, .6, '#d9cfae'); self.taper([(-3, -8), (-8, -18), (-17, -25)], 4, .5, '#efe6c8')
            self.poly([(-6, 5 + jaw * .4), (10, 8 + jaw), (21, 6 + jaw), (15, 11 + jaw), (0, 12 + jaw * .7), (-8, 9)], d)
            if jaw:
                self.poly([(-3, 5), (18, 5), (17, 6 + jaw), (-2, 8 + jaw * .5)], '#5a0f1a')
                for i in range(4): self.poly([(3 + i * 4, 7.6 + jaw), (4.2 + i * 4, 4.2 + jaw), (5.6 + i * 4, 7.6 + jaw)], '#fff6e0')
            self.poly([(-12, 2), (-8, -9), (2, -10), (9, -5), (21, -2.5), (24, 2), (20, 5), (6, 5.5), (-6, 7)], self.lin(0, -10, 0, 7, l, c, d))
            for i in range(4): self.poly([(6 + i * 4, 4.6), (7.4 + i * 4, 8), (8.8 + i * 4, 4.6)], '#fff6e0')
            self.poly([(-1, -5), (6, -3.4), (3, -.8), (0, -1.6)], '#160a1c'); self.ell(2.8, -2.9, 1.9, 1.1, eye, 12); self.ell(3, -2.9, .5, 1.1, '#160a1c'); self.ell(20.5, -.4, .9, .6, '#160a1c')
    def text(self, s, x, y, size, p, bold=True, line=None, lw=1.4, rot=0):
        c = self.c; c.save(); c.select_font_face('DejaVu Sans', 0, 1 if bold else 0); c.set_font_size(size); e = c.text_extents(s); c.translate(x, y); c.rotate(math.radians(rot)); c.move_to(-e[2] / 2 - e[0], -e[3] / 2 - e[1]); c.text_path(s)
        if line: self.src(line); c.set_line_width(lw); c.set_line_join(1); c.stroke_preserve()
        self.src(p); c.fill(); c.restore()

    # ---- finish: shrink to real pixels, keep few colours
    def pixels(self, colours=64):
        a = np.frombuffer(self.s.get_data(), np.uint8).reshape(H * SS, W * SS, 4)[:, :, 2::-1]
        im = Image.fromarray(a.copy()).resize((W, H), Image.BOX)
        x = np.asarray(im).astype(float)
        b = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 - .47
        x = np.clip((x - 128) * 1.06 + 128 + np.tile(b, (H // 4 + 1, W // 4 + 1))[:H, :W, None] * 6, 0, 255)
        x = x.astype(np.uint8); sat = x.max(2).astype(int) - x.min(2)
        # bright little details get extra votes, so a small red gem stays red
        flat = x.reshape(-1, 3); votes = np.concatenate([flat] + [flat[sat.reshape(-1) > t] for t in (90, 130, 170, 200)]); votes = np.concatenate([votes, votes[:-len(votes) % 256 or None][:(-len(votes)) % 256]])
        n = len(votes) // 256; pal = Image.fromarray(votes[:n * 256].reshape(n, 256, 3)).quantize(colours, method=Image.MEDIANCUT, kmeans=3)
        return Image.fromarray(x).quantize(palette=pal, dither=Image.NONE).convert('RGB')
