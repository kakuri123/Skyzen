from kit import *
S = {}
def scene(f): S[f.__name__] = f; return f


# ---------------- Oddities
@scene
def one_shot(a):
    a.bg('#5a6a86', '#8a9ab4', '#4a5670'); a.hills(76, 3, '#3a4254'); a.ell(50, 78, 20, 3, ('#000010', .5)); g = '#a4acbc'
    a.c.new_path(); a.c.move_to(32, 78); a.c.line_to(32, 42); a.c.arc(50, 42, 18, math.pi, 0); a.c.line_to(68, 78); a.c.close_path(); a._end(a.lin(32, 0, 68, 0, light(g, .2), g, dark(g, .25)), '#2c3242', 1.6); a.text('OOF', 50, 45, 12, '#3a4254'); a.rect(40, 56, 20, 1.8, '#6a7286'); a.rect(43, 61, 14, 1.8, '#6a7286')
    a.path([(38, 26), (42, 32), (38, 36)], .8, '#4a5266'); a.text('1', 88, 22, 26, '#ff4a4a', line='#4a0c10', lw=2.6)
    for x, c in ((74, '#e8506e'), (80, '#ffd34d'), (87, '#b06bff')): a.path([(x, 80), (x + 1, 72)], 1.2, '#4a8a4a'); [a.disc(x + 1 + math.cos(t) * 2.4, 69 + math.sin(t) * 2.4, 1.6, c) for t in [k * 1.257 for k in range(5)]]; a.disc(x + 1, 69, 1.4, '#fff3b0')

@scene
def deaths5(a):
    a.bg('#1c1836', '#3a2f6a', '#6a4a8a'); a.moon(90, 16, 9); a.hills(66, 4, '#2a2148'); a.hills(76, 2, '#1a1430'); g = '#8f97ac'
    for i, (x, y, s) in enumerate(((14, 62, .7), (34, 68, .85), (58, 66, .8), (82, 70, .95), (103, 64, .7))):
        with a.at(x, y, a.r.uniform(-7, 7), s): a.c.new_path(); a.c.move_to(-9, 6); a.c.line_to(-9, -12); a.c.arc(0, -12, 9, math.pi, 0); a.c.line_to(9, 6); a.c.close_path(); a._end(a.lin(-9, 0, 9, 0, light(g, .15), dark(g, .3)), '#1a1430', 1.2); a.seg(0, -16, 0, -4, 1.6, '#4a5068'); a.seg(-4, -12, 4, -12, 1.6, '#4a5068')
    a.c.new_path(); a.c.move_to(40, 58); a.c.line_to(40, 32); a.c.arc(54, 32, 14, math.pi, 0); a.c.line_to(68, 58); [a.c.line_to(68 - (i + 1) * 4.7, 53 if i % 2 == 0 else 58) for i in range(6)]; a.c.close_path(); a._end(('#f4f6ff', .93), '#6a70a0', 1.2); a.ell(49, 33, 2, 3, '#2a2148'); a.ell(59, 33, 2, 3, '#2a2148'); a.path([(50, 43), (54, 40), (58, 43)], 1.4, '#2a2148'); a.glow(54, 40, 30, '#c8d0ff', .35); a.disc(63, 39, 1.4, '#8ad0ff')

@scene
def night_owl(a):
    a.bg('#0a1030', '#1c2a5e', '#3a4a8a'); a.stars(50, 60); a.moon(56, 32, 26, '#f6eec8'); a.path([(-4, 72), (40, 68), (116, 74)], 5, '#2a1a14'); a.path([(84, 71), (100, 58)], 2.4, '#2a1a14'); o = '#6e4a30'
    a.blob([(38, 50), (40, 28), (56, 20), (72, 28), (74, 50), (66, 68), (46, 68)], a.lin(38, 0, 74, 0, light(o, .12), o, dark(o, .35)), '#24140c', 1.4); a.poly([(41, 30), (38, 16), (50, 24)], o, '#24140c', 1); a.poly([(71, 30), (74, 16), (62, 24)], o, '#24140c', 1)
    a.ell(56, 54, 11, 13, '#d8b88a'); [a.path([(47 + i * 6 + (r % 2) * 3, 46 + r * 5), (49.4 + i * 6 + (r % 2) * 3, 48.4 + r * 5), (51.8 + i * 6 + (r % 2) * 3, 46 + r * 5)], .9, '#8a5f3a') for r in range(4) for i in range(3 - r % 2)]
    for x in (48.4, 63.6): a.disc(x, 33, 7.4, '#f0d8a8', '#24140c', 1); a.disc(x, 33, 5.4, '#ffc93d'); a.disc(x, 33, 3, '#10101c'); a.disc(x - 1, 32, 1, '#ffffff')
    a.poly([(53.6, 38), (58.4, 38), (56, 43.6)], '#ff9d3d', '#6b3410', .8)
    for x in (50, 62): a.rect(x - 2.4, 66, 4.8, 4, '#ff9d3d', 1.4)

@scene
def marathon(a):
    a.bg('#1a1030', '#4a2a5e', '#e87a5a'); a.hills(56, 4, '#2c1a3a'); a.poly([(0, 84), (46, 56), (62, 56), (112, 84)], '#3a3446'); [a.poly([(54 - i * .6 - .4, 58 + i * i * 1.2), (54 + i * .6 + .8, 58 + i * i * 1.2), (54.6 + i * .9 + .8, 61 + i * i * 1.45), (54 - i * .9 - .4, 61 + i * i * 1.45)], '#ffe27a') for i in range(5)]
    with a.at(56, 38, -3):
        a.rect(-26, -10, 52, 24, a.lin(0, -10, 0, 14, '#f4f6ff', '#aab4d0'), 11, '#2c2a40', 1.6); a.disc(-17, 10, 9, '#c9d0e6', '#2c2a40', 1.4); a.disc(17, 10, 9, '#c9d0e6', '#2c2a40', 1.4); a.rect(-24, -8, 48, 17, a.lin(0, -8, 0, 9, '#ffffff', '#d0d8ee'), 8)
        a.rect(-19, -2.6, 11, 3.6, '#3a3f58', 1); a.rect(-15.3, -6.2, 3.6, 11, '#3a3f58', 1); a.disc(14, -4.6, 2, '#ffd34d'); a.disc(18.4, -.6, 2, '#ff5a6e'); a.disc(9.6, -.6, 2, '#4dc9ff'); a.disc(14, 3.4, 2, '#5dff8a'); a.disc(-6, 7, 3, '#5a607a'); a.disc(6, 7, 3, '#5a607a')
    for i in range(3): a.path([(44 + i * 11, 20), (41 + i * 11, 14), (46 + i * 11, 9), (43 + i * 11, 3)], 1.6, ('#ffffff', .55))
    a.text('4h', 94, 18, 12, '#ffe27a', line='#1a1030', lw=2.2)

@scene
def zen(a):
    a.bg('#241246', '#7a3f8a', '#ffb0a0'); a.disc(56, 38, 22, a.rad(56, 38, 22, '#fff6d8', '#ffe0a8', '#ffc890')); a.hills(58, 7, ('#5a2f6e', .8), n=5); a.water(60, '#8a4a80', '#2a1648', '#ffe0c0')
    for i, (w, h, c) in enumerate(((20, 8, '#6a5a80'), (15, 6.6, '#8a78a0'), (10, 5.4, '#a894bc'), (6, 4.2, '#c8b4d8'))): y = 66 - i * 6.6; a.ell(56, y, w, h * .62, a.lin(0, y - 4, 0, y + 4, light(c, .2), dark(c, .3)))
    a.glow(56, 38, 12, '#a0fff0', .8); a.spark(56, 37, 7, '#d0fff6')
    for x, y, s in ((24, 74, 1), (90, 70, .8)):
        a.ell(x, y + 2, 11 * s, 2.6 * s, '#2f7a5a')
        for t in (-60, -30, 30, 60, 0):
            with a.at(x, y + 1, t, s): a.blob([(0, 0), (3, -5), (0, -11), (-3, -5)], a.lin(0, -11, 0, 0, '#ffd0e8', '#e86ab0'))
    a.path([(0, 6), (22, 12), (40, 6)], 2.6, '#1c0f30'); [a.disc(a.r.uniform(2, 40), a.r.uniform(2, 18), a.r.uniform(1.4, 3), a.r.choice(('#ff9dc8', '#ffc0dc', '#e8709e'))) for _ in range(26)]; [a.disc(a.r.uniform(10, 90), a.r.uniform(20, 70), 1, '#ffc0dc') for _ in range(9)]

@scene
def route_pb(a):
    a.bg('#5ab8e8', '#b8e8e0'); a.disc(92, 14, 8, '#fff3b0'); a.cloud(24, 14, 7); a.hills(50, 8, '#7dbb5a'); a.hills(62, 5, '#5a9c48'); a.poly([(30, 84), (52, 62), (48, 54), (62, 46), (58, 42), (62, 42), (72, 47), (60, 56), (72, 63), (82, 84)], '#d8a45a')
    for x, y, h in ((20, 66, 1), (92, 60, .85), (104, 72, 1.1)): a.rect(x - 1.6 * h, y - 5 * h, 3.2 * h, 7 * h, '#6b4526'); a.disc(x, y - 11 * h, 7.4 * h, '#2f7a3a'); a.disc(x - 2 * h, y - 13 * h, 4.6 * h, '#4aa04e')
    for x, y in ((56, 78), (62, 61), (54, 53)): a.disc(x, y, 1.7, '#ff4f6e', '#ffffff', .8)
    a.seg(62, 45, 62, 16, 1.8, '#5a3a22')
    for r in range(3):
        for c in range(5): a.poly([(63 + c * 5, 16 + r * 4.6 + math.sin(c * 1.1) * 1.4), (68 + c * 5, 16 + r * 4.6 + math.sin(c * 1.1 + 1.1) * 1.4), (68 + c * 5, 20.6 + r * 4.6 + math.sin(c * 1.1 + 1.1) * 1.4), (63 + c * 5, 20.6 + r * 4.6 + math.sin(c * 1.1) * 1.4)], '#14141c' if (r + c) % 2 else '#ffffff')
    a.guy(40, 82, 1.7, '#d8433f', arms=.7, legs=2); [a.seg(12 - i * 2, 64 + i * 4.4, 26 - i * 2, 64 + i * 4.4, 1, ('#ffffff', .85)) for i in range(4)]

@scene
def level_up(a):
    a.bg('#1c2f6a', '#4a7ad8', '#c0ecff'); a.rays(56, 80, 18, '#ffffff', .16); a.cloud(12, 74, 9); a.cloud(100, 70, 10); a.cloud(56, 84, 12)
    for i in range(6): x = 18 + i * 13; y = 74 - i * 9; a.rect(x, y, 15, 84 - y, a.lin(0, y, 0, 84, '#ffe08a', '#e09a3a')); a.rect(x, y, 15, 2.6, '#fff6cc'); a.rect(x, y + 2.6, 15, 1, '#b8701c')
    a.guy(90, 29, 1.4, '#c93f6e', arms=1); a.glow(40, 30, 24, '#8affb0', .6); a.poly([(40, 8), (56, 26), (47, 26), (47, 44), (33, 44), (33, 26), (24, 26)], a.lin(0, 8, 0, 44, '#c0ffd0', '#2fc46a'), '#0c5a34', 1.6); a.sparks(10, '#ffffff', 1.6, 4, 10, 104, 4, 50)

@scene
def butterfingers(a):
    a.bg('#e8a85c', '#c9743a', '#8a4422'); a.rect(0, 26, W, 58, '#a8683c')
    with a.at(56, 54, -5):
        a.rect(-46, -20, 92, 44, a.lin(0, -20, 0, 24, '#e8ecf6', '#a8b0c6'), 4, '#3a3f58', 1.6)
        for r, row in enumerate(('QWERTYUIO', 'ASDFGHJKL', 'ZXCVBNM')):
            for c, ch in enumerate(row):
                x, y = -42 + c * 9.4 + r * 2.4, -16 + r * 9.4; bad = ch in 'GH'; a.rect(x, y + (1 if bad else 0), 8.2, 8, '#ffcf4d' if bad else '#ffffff', 1.4, '#8a92aa', .7); a.text(ch, x + 4.1, y + (4.8 if bad else 3.8), 5, '#3a3f58')
        a.rect(-24, 13, 46, 7, '#ffffff', 1.4, '#8a92aa', .7)
    a.blob([(46, 34), (62, 30), (72, 38), (70, 50), (62, 54), (60, 62), (57, 54), (48, 52), (46, 60), (43, 48)], a.lin(0, 30, 0, 60, '#fff0a0', '#ffc93d'), '#c98a1c', 1); a.poly([(40, 4), (62, 0), (72, 24), (54, 32), (44, 24)], '#f0b890', '#7a4428', 1.2); a.ell(63, 30, 6, 9, '#f0b890', -20, '#7a4428', 1.2)
    a.rect(5, 5, 32, 13, '#ffffff', 3, '#3a3f58', 1.2); a.text('ztonks', 21, 11.6, 7, '#d83a4a')

@scene
def all(a):
    a.bg('#0a1a3a', '#1f5a8a', '#0a1a3a'); cols = ['#ff6b8f', '#ffc93d', '#8aff9d', '#5df0ff', '#b08aff']
    for i in range(20): a.rays(56, 40, 1, cols[i % 5], .35, i * 18, share=.13)
    a.glow(56, 40, 46, '#c8fbff', .9)
    for t in range(-60, 61, 20):
        for s in (-1, 1):
            r = math.radians(90 + s * (28 + abs(t) * 1.05)); x, y = 56 + math.cos(r) * 37, 42 + math.sin(r) * 34
            with a.at(x, y, math.degrees(r) + 90 * s + 90): a.blob([(0, 7), (4.2, 0), (0, -8), (-4.2, 0)], '#ffd34d', '#8a5a1c', 1)
    a.gem(56, 42, 25, '#4dd9ff'); a.sparks(16, '#ffffff', 2, 5.4); a.spark(45, 30, 8, '#ffffff')


# ---------------- Promos
@scene
def promo_xmas(a):
    a.bg('#0a1838', '#24447e', '#7aa8d8'); a.stars(40, 40); a.poly([(0, 70), (112, 66), (112, 84), (0, 84)], '#e8f4ff'); a.ell(56, 76, 60, 9, '#ffffff')
    for y, w in ((58, 25), (42, 20), (27, 14)): a.poly([(30 - w * .9, y + 12), (30, y - 14), (30 + w * .9, y + 12)], a.lin(30 - w, 0, 30 + w, 0, '#3aa85e', '#14603a')); a.path([(30 - w * .7, y + 7), (30, y + 11), (30 + w * .7, y + 5)], 1, '#ffe27a')
    a.rect(27, 69, 6, 7, '#6b4526')
    for x, y, c in ((22, 64, '#ff4f5e'), (38, 60, '#4dc9ff'), (30, 48, '#ffd34d'), (24, 38, '#ff8ad0'), (36, 34, '#ff4f5e'), (14, 66, '#ffd34d'), (45, 67, '#ff8ad0')): a.disc(x, y, 2, c); a.disc(x - .6, y - .6, .6, '#ffffff')
    a.glow(30, 12, 16, '#ffe27a', .9); a.spark(30, 12, 8, '#ffe94d')
    a.rect(60, 46, 38, 30, a.lin(60, 0, 98, 0, '#ff5a64', '#c22434'), 1.4, '#5a0c18', 1.4); a.rect(57, 40, 44, 9, '#e83a48', 1.4, '#5a0c18', 1.4); a.rect(75, 40, 8, 36, '#ffe27a'); a.blob([(79, 40), (66, 36), (64, 27), (74, 28)], '#ffd34d', '#a8701c', 1); a.blob([(79, 40), (92, 36), (94, 27), (84, 28)], '#ffd34d', '#a8701c', 1); a.disc(79, 38, 3, '#ffe9a0', '#a8701c', .8); a.snow(60)

@scene
def promo_newyear(a):
    a.bg('#080820', '#1c1a4a', '#4a2f6e')
    for x, y, r, c in ((30, 26, 22, '#ff5d8a'), (78, 22, 26, '#ffd34d'), (56, 44, 16, '#4dffd0'), (100, 48, 14, '#8a9dff'), (10, 52, 12, '#ff9d4d')):
        a.glow(x, y, r, c, .3); a.disc(x, y, 1.6, '#ffffff')
        for i in range(14): t = math.radians(i * 25.7 + x); a.taper([(x + math.cos(t) * r * .2, y + math.sin(t) * r * .2), (x + math.cos(t) * r * .85, y + math.sin(t) * r * .85)], .5, 1.9, c); a.disc(x + math.cos(t) * r * .92, y + math.sin(t) * r * .92, 1, light(c, .6))
    for i in range(12): h = a.r.uniform(8, 24); x = i * 9.6; a.rect(x, 84 - h, 9.8, h, '#0a0a1c'); [a.rect(x + 1.6 + c * 3.4, 86 - h + r * 4, 1.6, 1.8, '#ffd98a') for c in range(2) for r in range(int(h / 4)) if a.r.random() < .55]

@scene
def promo_love(a):
    a.bg('#3a0c24', '#8a1f4a', '#ff8a9d'); a.glow(56, 30, 50, '#ffb0c0', .5)
    def heart(x, y, s, c, r=0):
        with a.at(x, y, r, s): a.c.new_path(); a.c.move_to(0, 9); a.c.curve_to(-14, -1, -9, -11, 0, -4); a.c.curve_to(9, -11, 14, -1, 0, 9); a.c.close_path(); a._end(a.lin(-8, -8, 8, 8, light(c, .4), c, dark(c, .25)), dark(c, .55), .8); a.ell(-4.4, -4, 1.8, 1.2, ('#ffffff', .8), -30)
    for _ in range(10): heart(a.r.uniform(4, 108), a.r.uniform(4, 40), a.r.uniform(.2, .45), '#ff6b8f', a.r.uniform(-20, 20))
    a.poly([(8, 64), (104, 64), (112, 84), (0, 84)], '#fff3ea'); [a.poly([(8 + i * 16 - (i * 2 - 6) * .0, 64), (16 + i * 16, 64), (15 + i * 17, 84), (i * 18, 84)], ('#e8506e', .35)) for i in range(6)]
    a.rect(53.6, 40, 4.8, 24, a.lin(53, 0, 58, 0, '#fffaf0', '#e8d8c0'), .6); a.flame(56, 41, 6.4); a.ell(56, 65, 9, 2.4, '#ffd34d'); heart(30, 34, 1.3, '#ff3b6e', -12); heart(82, 34, 1.3, '#ff3b6e', 12)
    for x, s in ((26, 1), (86, -1)): a.poly([(x - 7, 48), (x + 7, 48), (x + 3, 60), (x - 3, 60)], ('#ffffff', .5), '#ffffff', 1); a.poly([(x - 5.6, 52), (x + 5.6, 52), (x + 3, 59.4), (x - 3, 59.4)], '#c2204a'); a.seg(x, 60, x, 70, 1.4, '#ffffff'); a.ell(x, 71, 6, 1.6, '#ffffff')

@scene
def promo_fool(a):
    a.bg('#ffd34d', '#ff9d3d', '#e8604a'); a.rays(56, 60, 14, '#fff6c0', .35); a.rect(32, 56, 48, 28, a.lin(32, 0, 80, 0, '#5a6bff', '#2f3ac2'), 2, '#141a5a', 1.8); a.spark(56, 70, 9, '#ffe94d'); [a.disc(x, y, 1.8, '#ff6b8f') for x, y in ((38, 62), (74, 62), (38, 78), (74, 78))]; a.poly([(32, 56), (80, 56), (92, 48), (22, 46)], '#3a48d8', '#141a5a', 1.4)
    for i in range(5): a.ell(56 + (i % 2) * 3 - 1.5, 54 - i * 4.4, 10, 3, None, 6 if i % 2 else -6, '#8a93b0', 1.8)
    a.disc(56, 24, 12, '#ffe0c0', '#5a2a1c', 1.4); a.disc(56, 27, 2.8, '#ff3b4e'); a.ell(51, 21, 1.6, 2.4, '#14141c'); a.ell(61, 21, 1.6, 2.4, '#14141c'); a.path([(49, 29), (56, 34), (63, 29)], 1.6, '#a82a3a')
    a.poly([(44, 19), (34, 2), (52, 9), (56, -2), (60, 9), (78, 2), (68, 19), (56, 13)], '#8a3ad8', '#2f0c5a', 1.4); a.poly([(56, -2), (60, 9), (78, 2), (68, 19), (56, 13)], '#3fc46a', '#0c4a2a', 1); [a.disc(x, y, 2.6, '#ffe94d', '#8a5a0c', .8) for x, y in ((34, 3), (56, 1), (78, 3))]
    for _ in range(26): x, y = a.r.uniform(2, 110), a.r.uniform(2, 54); a.rect(x, y, 2.4, 1.6, a.r.choice(('#ff4f6e', '#4dc9ff', '#ffffff', '#5dd86a', '#a85dff')))

@scene
def promo_spooky(a):
    a.bg('#180a2c', '#4a1f5e', '#ff8a3d'); a.moon(82, 24, 16, '#ffe9b0'); a.path([(-2, 40), (14, 30), (20, 12), (34, 4)], 4, '#0f0618'); a.path([(18, 20), (30, 22), (40, 14)], 2, '#0f0618'); a.path([(12, 32), (2, 16)], 2, '#0f0618')
    for x, y, s in ((58, 16, 1), (96, 38, .7), (44, 30, .6)): a.poly([(x, y), (x + 5 * s, y - 4 * s), (x + 12 * s, y - 2 * s), (x + 8 * s, y + 1 * s), (x + 4 * s, y + 1 * s), (x, y + 4 * s), (x - 4 * s, y + 1 * s), (x - 8 * s, y + 1 * s), (x - 12 * s, y - 2 * s), (x - 5 * s, y - 4 * s)], '#0f0618')
    a.hills(74, 3, '#12081e'); p = '#ff8a1c'; a.glow(52, 58, 34, '#ffb03d', .6)
    for dx, w in ((-14, 11), (14, 11), (-7, 11), (7, 11), (0, 10)): a.ell(52 + dx, 60, w, 17, a.lin(0, 43, 0, 77, light(p, .2), p, dark(p, .35)), 0, dark(p, .5), .8)
    a.path([(52, 44), (52, 38), (57, 35)], 3.4, '#3f6a2a'); a.poly([(36, 56), (46, 56), (42, 48)], '#fff2a0'); a.poly([(58, 56), (68, 56), (62, 48)], '#fff2a0'); a.poly([(33, 62), (40, 64), (43, 62), (47, 66), (52, 63), (57, 66), (61, 62), (64, 64), (71, 62), (64, 72), (52, 75), (40, 72)], '#fff2a0'); a.poly([(50, 60), (54, 60), (52, 57)], '#fff2a0')

@scene
def promo_birthday(a):
    a.bg('#5ac8f0', '#8ae0f4', '#ffd0e8')
    for x, y, c in ((12, 20, '#ff5d7a'), (98, 18, '#ffd34d'), (24, 34, '#7d6bff'), (90, 38, '#5dd88a')): a.path([(x, y + 9), (x + 2, y + 22), (x - 1, y + 40)], .7, '#ffffff'); a.ell(x, y, 8, 9.6, a.rad(x, y, 11, light(c, .5), c, dark(c, .2), fx=x - 3, fy=y - 4)); a.poly([(x - 1.6, y + 11), (x + 1.6, y + 11), (x, y + 8.6)], c)
    a.ell(56, 78, 38, 5, '#ffffff', 0, '#b8c8d8', 1); a.rect(28, 56, 56, 21, a.lin(28, 0, 84, 0, '#ffe8c0', '#f2c88a'), 2, '#a8703a', 1.2); a.rect(36, 38, 40, 19, a.lin(36, 0, 76, 0, '#ffe8c0', '#f2c88a'), 2, '#a8703a', 1.2)
    for x0, x1, y in ((28, 84, 56), (36, 76, 38)):
        a.rect(x0, y - 1, x1 - x0, 5, '#ff7ab0', 2)
        for i in range(int((x1 - x0) / 7)): a.ell(x0 + 3.6 + i * 7, y + 4, 3, 3 + (i % 3) * 1.6, '#ff7ab0')
    [a.disc(a.r.uniform(32, 80), a.r.uniform(66, 74), .9, a.r.choice(('#ff4f6e', '#4d9dff', '#5dc86a'))) for _ in range(16)]
    for i in range(5): x = 42 + i * 7; a.rect(x - 1.2, 27, 2.4, 11, ('#4dc9ff', '#ffd34d', '#ff5d7a', '#8a6bff', '#5dd86a')[i]); a.flame(x, 27, 2.8)

@scene
def promo_unlucky(a):
    a.bg('#2a2f3f', '#56607a', '#8a8f9c'); a.rect(0, 70, W, 14, '#3a3f50'); a.seg(30, 78, 58, 2, 3, '#8a5a30'); a.seg(52, 78, 74, 2, 3, '#8a5a30'); [a.seg(33.6 + i * 5.2, 68 - i * 14, 55 + i * 4, 68 - i * 14, 2, '#a8713e') for i in range(5)]; a.seg(80, 78, 66, 4, 2.6, '#6b4526')
    k = '#0f0f18'; a.blob([(68, 74), (66, 58), (76, 50), (86, 56), (90, 74)], k); a.disc(74, 44, 9.4, k); a.poly([(66, 40), (65, 28), (73, 35)], k); a.poly([(75, 35), (83, 28), (83, 40)], k); a.path([(88, 72), (100, 70), (103, 58), (97, 50)], 3.6, k); a.ell(70.4, 43, 2.4, 2.8, '#a8ff5d'); a.ell(78.4, 43, 2.4, 2.8, '#a8ff5d'); a.ell(70.6, 43, .7, 2.4, k); a.ell(78.2, 43, .7, 2.4, k); a.poly([(73.4, 47), (75.6, 47), (74.5, 48.4)], '#ff8a9d')
    a.poly([(6, 72), (10, 46), (28, 44), (30, 70)], '#7a5a34', '#3a2410', 1.2); a.poly([(9, 69), (12.6, 49), (25.6, 47.4), (27, 67.4)], '#c0e0f0'); a.path([(18, 48), (17, 56), (20, 60), (16, 69)], .9, '#4a6a80'); a.path([(17, 56), (10, 62)], .8, '#4a6a80'); a.path([(20, 60), (27, 56)], .8, '#4a6a80'); a.text('13', 97, 16, 16, '#ff5a5a', line='#2a0c14', lw=2.4)

@scene
def promo_moon(a):
    a.bg('#060a24', '#16245a', '#2f4a8a'); a.stars(56, 66); a.moon(58, 36, 30, '#f4f0dc'); k = '#080a1a'; a.poly([(-2, 84), (-2, 66), (18, 62), (38, 66), (62, 63), (76, 72), (90, 84)], k)
    a.blob([(30, 70), (28, 58), (33, 48), (42, 41), (50, 36), (56, 37), (60, 46), (59, 58), (60, 70)], k)
    a.poly([(44, 42), (46, 33), (43, 27), (50, 28), (54, 23), (63, 15), (70, 9), (72, 11.4), (67, 18), (71, 16.4), (72, 18.6), (65, 25), (62, 33), (60, 44), (56, 52)], k); a.poly([(47, 31), (39, 25), (51, 26)], k); a.poly([(50, 28), (44, 20), (55, 24)], k); a.disc(57.4, 23, .8, '#f4f0dc')
    for i in range(4): a.poly([(58 - i * .3, 38 + i * 4), (63 - i * .6, 42 + i * 4), (57, 44 + i * 4)], k)
    a.taper([(56, 52), (57, 62), (58, 70)], 6, 3.4, k); a.taper([(50, 54), (51, 62), (51, 70)], 6, 3.4, k); a.taper([(33, 62), (24, 67), (14, 62), (11, 54)], 6, 2, k)
    for i in range(3): a.ring(72, 10, 5 + i * 4.4, .9, ('#ffffff', .7 - i * .2), -60, 20)
    for x, h in ((92, 30), (103, 40), (82, 20)): [a.poly([(x - 8 + i * 1.6, 84 - i * h * .24), (x, 84 - h * .5 - i * h * .24), (x + 8 - i * 1.6, 84 - i * h * .24)], '#0a1030') for i in range(4)]

@scene
def promo_wish(a):
    a.bg('#0c0c30', '#2f1f6a', '#8a3f8a'); a.stars(60, 60); a.taper([(4, 34), (48, 20), (88, 8)], .5, 6, ('#fff2c0', .75)); a.glow(90, 8, 18, '#fff2c0', 1); a.spark(90, 8, 11, '#ffffff')
    a.hills(76, 3, '#170f36'); a.rect(20, 42, 72, 32, a.lin(0, 42, 0, 74, '#4a4a6a', '#24243c'), 5, '#0a0a1c', 1.6); a.rect(25, 47, 62, 22, '#120618', 2); a.glow(56, 58, 34, '#ff2f6a', .3)
    for x in (34, 46, 66, 78): a.rect(x - 1.9, 50, 3.8, 7, '#ff3f7a', 1); a.rect(x - 1.9, 59, 3.8, 7, '#ff3f7a', 1)
    a.disc(56, 54, 1.7, '#ff3f7a'); a.disc(56, 62, 1.7, '#ff3f7a'); a.rect(28, 74, 8, 3, '#0a0a1c'); a.rect(76, 74, 8, 3, '#0a0a1c')
