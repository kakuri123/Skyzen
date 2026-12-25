from kit import *
S = {}
def scene(f): S[f.__name__] = f; return f
CAS = ('#1b0b36', '#4a1a6e', '#8a2d6d')


# ---------------- Casino
def reels(a, x, y, s, syms, lever=0):
    with a.at(x, y, 0, s):
        a.rect(-24, -20, 48, 44, a.lin(-24, 0, 24, 0, '#c22d5a', '#e8557c', '#8f1c43'), 5, '#3a0a22', 1.4)
        a.rect(-21, -29, 42, 10, a.lin(0, -29, 0, -19, '#ffe28a', '#e09a2c'), 4, '#6b3a0c', 1.2)
        for i in range(7): a.disc(-17.5 + i * 5.8, -24, 1.5, '#fffbe0' if i % 2 else '#ff6b8f')
        a.rect(-20, -13, 40, 19, '#2a0b1e', 2); a.rect(-20, 11, 40, 8, '#6d1433', 2); a.rect(-9, 13, 18, 3, '#2a0b1e', 1.5)
        for i in range(3):
            a.rect(-18.5 + i * 12.6, -11.5, 11.6, 16, a.lin(0, -12, 0, 5, '#cfc4b0', '#fffdf2', '#cfc4b0'), 1); syms[i](a, -12.7 + i * 12.6, -3.6)
        a.seg(24, 4, 30, 4, 4, '#8a93a8'); ly = -18 if not lever else 14
        a.seg(30, 4, 34, ly, 2.4, '#dfe6f2'); a.ball(34, ly, 4.2, '#ff3b4e')
def sgem(c): return lambda a, x, y: a.gem(x, y, 4.6, c)
def sseven(a, x, y): a.text('7', x, y, 12, '#e8304f')
def sstar(a, x, y): a.spark(x, y, 5.6, '#f2a71c')

@scene
def first_spin(a):
    a.bg(*CAS); a.rays(50, 44, 14, '#ff8ad0', .16, 8); a.sparks(12, '#ffe28a'); reels(a, 50, 46, 1.15, [sgem('#3fd0ff'), sseven, sgem('#ff4f8b')])
    a.path([(98, 26), (103, 40), (98, 56)], 1.4, ('#ffffff', .8)); a.poly([(94, 53), (101, 54), (97, 60)], ('#ffffff', .9))

@scene
def jackpot(a):
    a.bg('#5a0f3c', '#c2372f', '#ffb347'); a.rays(56, 40, 18, '#fff0a0', .4, 3); a.glow(56, 40, 50, '#fff2a8', .7)
    for i in range(16):
        t = math.pi * (1.05 + .9 * i / 15); d = a.r.uniform(30, 50); a.coin(56 + math.cos(t) * d * 1.1, 46 + math.sin(t) * d * .85, 3.6, a.r.uniform(1.6, 3.6), a.r.uniform(-60, 60))
    for i in range(3):
        a.rect(12 + i * 30, 26, 28, 34, a.lin(0, 26, 0, 60, '#d8ccb4', '#ffffff', '#d8ccb4'), 3, '#7a2a10', 1.6); a.gem(26 + i * 30, 41, 10, '#ff2f6e')
    a.rect(8, 63, 96, 15, '#4a0d25', 4, '#ffd34d', 1.6); a.text('777', 56, 70.5, 11, '#ffe27a', line='#7a2a10', lw=1.6); a.sparks(10, '#ffffff', 2, 4)

@scene
def card_first(a):
    a.bg('#0c2f26', '#14513b', '#0a2a20'); a.glow(56, 38, 48, '#8dffcf', .35)
    for i in range(7): a.seg(-10 + i * 22, 84, 20 + i * 12, 56, .6, ('#ffffff', .07))
    a.ell(56, 73, 24, 4, ('#000000', .4)); a.card(56, 38, 38, -8, '#6a35c9'); a.sparks(12, '#c9ffe8', 1.4, 3.4); a.spark(76, 14, 7, '#ffffff')

@scene
def card_holo(a):
    a.bg('#100a2a', '#241453', '#100a2a'); cols = ['#ff4f6d', '#ffa63d', '#ffe94d', '#5dff8a', '#4dd9ff', '#8a6bff', '#ff62e0']
    for i in range(14): a.rays(56, 42, 1, cols[i % 7], .4, i * 360 / 14, share=3.2 / 14 * 14 / 3.4)
    a.glow(56, 42, 40, '#ffffff', .7)
    def face(w, h):
        for i in range(-4, 11):
            a.c.save(); a.c.new_path(); a.c.rectangle(-w * .43, -h * .45, w * .86, h * .9); a.c.clip(); a.poly([(-w + i * 6, h), (-w + i * 6 + 6, h), (-w + i * 6 + 26, -h), (-w + i * 6 + 20, -h)], (cols[i % 7], .85)); a.c.restore()
        a.rect(-w * .33, -h * .3, w * .66, h * .42, '#160d33', 2); a.gem(0, -h * .09, 7.4, '#5df0ff'); a.rect(-w * .3, h * .2, w * .6, 2, '#ffffff'); a.rect(-w * .3, h * .28, w * .4, 2, ('#ffffff', .8))
    a.card(56, 42, 42, 10, '#8a6bff', face); a.sparks(14, '#ffffff', 2, 5)

@scene
def crazy(a):
    a.bg('#2b3a6b', '#6d7fb8', '#e8c58a'); a.poly([(44, -4), (68, -4), (88, 84), (24, 84)], ('#fff3b8', .5)); a.poly([(50, -4), (62, -4), (74, 84), (38, 84)], ('#ffffff', .55))
    for x, y, s in ((14, 8, 10), (36, 5, 9), (76, 6, 10), (99, 9, 11), (56, 0, 8)): a.cloud(x, y, s, '#f6f1ff')
    a.hills(72, 5, '#4a7a4a'); a.hills(78, 3, '#335e3b'); a.glow(56, 52, 30, '#ffe98a', .8); a.chest(56, 72, 1.35, 1); a.ring(56, 30, 13, 2.2, '#ffe27a', ry=4); a.sparks(12, '#ffffff', 1.5, 4, 30, 82, 14, 60)

@scene
def card_25(a):
    a.bg('#2a0d1c', '#6b1f33', '#2a0d1c'); a.glow(56, 60, 60, '#ff8a5c', .4); cs = ['#c93545', '#d9822b', '#c9b02f', '#3f9d57', '#2f8fc9', '#5b46c9', '#a53fb8']
    for i, c in enumerate(cs):
        t = -48 + i * 16; r = math.radians(t - 90); a.card(56 + math.cos(r) * 40, 86 + math.sin(r) * 40, 23, t, c)
    a.sparks(10, '#ffe28a', 1.4, 3, 4, 108, 2, 26)

@scene
def card_value(a):
    a.bg('#1b2233', '#39455f'); a.rect(0, 70, W, 14, '#20283a')
    for i in range(6): a.rect(2 + i * 19, 4, 17, 64, ('#4a5876', .5), 1)
    a.disc(48, 40, 32, '#7f8ba6', '#141a28', 2); a.disc(48, 40, 27, '#120f0a'); a.glow(48, 48, 30, '#ffcf4d', .9); a.c.save(); a.c.new_path(); a.c.arc(48, 40, 26.5, 0, 6.3); a.c.clip(); a.pile(48, 70, 34, 36, 90); a.c.restore()
    a.ell(93, 40, 14, 32, a.lin(79, 0, 107, 0, '#aeb9d2', '#6b7793', '#434d66'), 0, '#141a28', 1.6); a.ell(93, 40, 8, 19, '#59657f', 0, '#2c354a', 1.2)
    for t in range(0, 360, 60): r = math.radians(t); a.seg(93, 40, 93 + math.cos(r) * 7, 40 + math.sin(r) * 17, 1.6, '#d6deee')
    a.disc(93, 40, 3, '#ffd34d'); a.pile(50, 82, 36, 12, 44); a.sparks(8, '#ffffff', 2, 4, 26, 74, 24, 70)

@scene
def divan_10(a):
    a.bg('#06241f', '#0d4a3d', '#0a2f2a'); a.glow(56, 40, 46, '#7dffcf', .6)
    a.rect(34, 24, 44, 44, '#1d6b57', 1); a.poly([(28, 26), (56, 8), (84, 26)], '#2b8f72', '#0a3a2e', 1.2); a.rect(47, 38, 18, 30, '#032019', 8); a.glow(56, 56, 14, '#aaffdf', .9)
    for x in (37, 69): a.rect(x, 27, 6, 41, a.lin(x, 0, x + 6, 0, '#5fd6ae', '#1c6b55'), 1)
    a.gem(56, 19, 4.6, '#ffd34d'); a.poly([(0, 84), (0, 66), (112, 66), (112, 84)], '#0b3a30')
    for x, y, w, h, c, r in ((8, 84, 11, 46, '#ff5d9e', -12), (20, 84, 8, 28, '#c25dff', 8), (3, 84, 8, 26, '#ffb13d', -24), (104, 84, 11, 50, '#4dc9ff', 12), (93, 84, 8, 30, '#7dff8a', -6), (110, 84, 8, 28, '#ff7a4d', 22)): a.glow(x, y - h * .5, h * .5, c, .3); a.crystal(x, y, w, h, c, r)
    a.sparks(12, '#d8fff0', 1.2, 3)

@scene
def card_same(a):
    a.bg('#0f2447', '#1f4a8a', '#0f2447'); a.rays(56, 42, 16, '#9fd0ff', .14)
    def face(w, h): a.rect(-w * .35, -h * .36, w * .7, h * .5, '#1a1030', 1.5); a.gem(0, -h * .1, 6, '#ffb13d'); a.rect(-w * .3, h * .24, w * .6, 1.8, '#ffffff')
    for x, y, t in ((26, 46, -14), (56, 40, 0), (86, 46, 14)): a.card(x, y, 27, t, '#c94f7c', face)
    a.text('x3', 56, 73, 11, '#ffe27a', line='#1a0f2a', lw=2); a.sparks(8, '#ffffff', 1.5, 3.5, 0, 112, 2, 22)


# ---------------- Myths
AEG = ('#123a4f', '#2f7f86', '#f0c27a')
def column(a, x, y, h, w=9, c='#efe6cf'):
    a.rect(x - w / 2 - 1.6, y - h, w + 3.2, 3.4, light(c, .3), .6); a.rect(x - w / 2, y - h + 3, w, h - 3, a.lin(x - w / 2, 0, x + w / 2, 0, c, light(c, .3), dark(c, .3)))
    for i in range(3): a.seg(x - w / 2 + 2 + i * 2.4, y - h + 5, x - w / 2 + 2 + i * 2.4, y - 1, .5, (dark(c, .4), .5))
    a.rect(x - w / 2 - 1.6, y - 2.6, w + 3.2, 2.6, dark(c, .1), .6)

@scene
def diana_card(a):
    a.bg('#0c3b38', '#1c6f63', '#0c3b38'); a.rays(56, 42, 14, '#ffe9a8', .13)
    with a.at(52, 42, -9):
        a.rect(-24, -34, 50, 72, ('#000010', .4), 2); a.rect(-26, -36, 50, 72, a.lin(0, -36, 0, 36, '#17665a', '#0c3340'), 2, '#e9c46a', 1.4); a.rect(-20, -32, 38, 8, '#e9c46a', 1)
        for r in range(3):
            for c in range(3):
                x, y = -21 + c * 14, -20 + r * 14; done = r * 3 + c < 4; a.rect(x, y, 12, 12, '#f4ead0' if done else a.lin(x, y, x + 12, y + 12, '#e6eaf2', '#8f97a8'), 1)
                if done: (a.coin(x + 6, y + 6, 3.6) if (r * 3 + c) % 2 else a.gem(x + 6, y + 5.4, 4, '#ff5d9e'))
        a.rect(-20, 24, 38, 8, '#061218', 1); a.text('WIN', -1, 28, 6.5, '#ffd34d')
    a.path([(62, 40), (70, 46), (62, 50), (72, 56)], 4, ('#f4ead0', .9)); a.coin(80, 58, 11, rot=18); a.sparks(12, '#ffffff', 1, 3, 54, 100, 34, 78)

@scene
def diana_card_big(a):
    a.bg('#0f1c3f', '#3d3a6e', '#c97a5a'); a.stars(40, 44); a.moon(92, 16, 9); a.rect(0, 24, 34, 50, '#5a4a52'); a.rect(78, 30, 34, 44, '#54454e')
    for x0, y in ((0, 24), (78, 30)):
        for i in range(4): a.rect(x0 + i * 9, y - 5, 6, 6, '#5a4a52' if x0 == 0 else '#54454e')
    a.rect(0, 72, W, 12, '#3b2c30'); w = '#a86f3a'; a.glow(56, 44, 40, '#ffcf7a', .45)
    for x in (42, 50, 66, 74): a.rect(x - 2, 52, 4.4, 17, dark(w, .3))
    a.rect(36, 34, 42, 20, a.lin(0, 34, 0, 54, light(w, .25), w, dark(w, .3)), 6, dark(w, .6), 1); a.poly([(68, 40), (76, 14), (86, 10), (96, 18), (94, 23), (84, 22), (82, 44)], a.lin(68, 10, 90, 44, light(w, .25), dark(w, .15)), dark(w, .6), 1)
    a.poly([(76, 14), (72, 12), (66, 30), (70, 38)], dark(w, .45)); a.poly([(82, 11), (84, 4), (87, 10)], w); a.disc(88, 15.6, 1.2, '#ffe27a'); a.path([(37, 38), (30, 44), (31, 56)], 3, dark(w, .45))
    for x in (45, 54, 63): a.seg(x, 35, x, 53, .6, dark(w, .5))
    a.rect(38, 68, 42, 3, dark(w, .4));
    for x in (43, 75): a.disc(x, 72, 5, dark(w, .2), dark(w, .65), 1); a.disc(x, 72, 1.4, '#e9c46a')
    a.rect(50, 41, 11, 12, '#1c0f08', 1); a.glow(56, 52, 13, '#ffd34d', .9); a.pile(57, 76, 14, 16, 22, r=2.2)

@scene
def diana_mythic(a):
    a.bg('#3a0f2a', '#a8323a', '#ffb35c'); a.disc(60, 40, 27, a.rad(60, 40, 27, '#fff2c0', '#ffd079', '#ff9d4d')); a.hills(74, 6, '#2a0b1c'); k = '#1c0713'
    a.poly([(50, 44), (28, 10), (10, 14), (20, 22), (12, 28), (25, 31), (20, 39), (36, 41), (44, 52)], k); a.poly([(54, 42), (44, 6), (30, 2), (39, 14), (36, 22), (45, 27), (46, 40)], dark('#4a1428', .2))
    a.blob([(34, 50), (46, 43), (62, 42), (74, 46), (74, 58), (60, 60), (44, 60), (34, 60)], k)
    for x0, x1 in ((40, 35), (46, 45), (68, 66), (74, 77)): a.taper([(x0, 56), (x0 - 1, 66), (x1, 76)], 6, 3, k)
    a.disc(80, 40, 13, k); [a.poly([(80 + math.cos(t) * 11, 40 + math.sin(t) * 11), (80 + math.cos(t + .2) * 17, 40 + math.sin(t + .2) * 17), (80 + math.cos(t + .42) * 11, 40 + math.sin(t + .42) * 11)], k) for t in [i * .45 for i in range(14)]]
    a.disc(82, 41, 8, '#5a1a26'); a.disc(79.6, 39, 1.3, '#ffe94d'); a.disc(85, 39, 1.3, '#ffe94d'); a.poly([(79, 45), (86, 45), (82.6, 48)], '#ffdfb0')
    a.taper([(36, 54), (18, 58), (8, 46), (14, 34), (24, 36)], 5, 2.4, k); a.poly([(22, 32), (31, 40), (22, 40)], '#ffcf4d')

@scene
def burrows_1k(a):
    a.bg('#6fc3e8', '#bfe8e0'); a.cloud(20, 14, 7); a.cloud(90, 20, 6); a.hills(58, 6, '#7dbb5a'); a.hills(66, 3, '#5c9c48'); a.ell(48, 73, 30, 6, '#3f7a38'); a.ell(48, 73, 22, 5, '#2a1708'); a.ell(48, 75, 17, 3, '#140a04')
    a.blob([(66, 76), (72, 66), (82, 60), (94, 67), (100, 77), (82, 80)], a.lin(0, 60, 0, 80, '#9b6638', '#5e3a1c')); [a.disc(a.r.uniform(70, 96), a.r.uniform(67, 77), 1.2, '#c08a52') for _ in range(9)]
    a.shovel(58, 66, 1.9, 24); a.glow(46, 70, 15, '#ffe27a', .8); a.sparks(9, '#fff6c0', 1.5, 4, 30, 62, 48, 72)

@scene
def burrows_10k(a):
    a.bg('#31456e', '#d98a5e', '#f5cf8a'); a.disc(56, 34, 12, '#fff0c0'); a.poly([(0, 34), (W, 34), (W, 84), (0, 84)], a.lin(0, 34, 0, 84, '#b08a4a', '#5f8a42', '#3e6b34'))
    for row in range(6):
        y = 38 + row * row * 1.5 + row * 2.2; s = .7 + row * .55
        for i in range(-1, 9 - row):
            x = 56 + (i - (7 - row) / 2 + (row % 2) * .5) * s * 11; a.ell(x, y + s, 3.8 * s, 1.5 * s, '#2c5a2a'); a.ell(x, y + s, 2.9 * s, 1.1 * s, '#1c0f06'); a.blob([(x + 2.2 * s, y + s * 1.4), (x + 3.4 * s, y - s * .8), (x + 5.4 * s, y + s * 1.4)], '#8a5a30')
    a.guy(56, 80, 1.15, '#2f6fb8', arms=1); a.seg(61, 66, 61, 56, 1.2, '#8a5a30')

@scene
def burrows_50k(a):
    a.bg('#1a1040', '#5a3a9a', '#f08fb0'); a.stars(40, 50); a.cloud(16, 70, 8, '#ffd6ea', .8); a.cloud(98, 62, 9, '#ffd6ea', .8); a.glow(56, 42, 48, '#ffe27a', .4)
    a.blob([(12, 32), (34, 22), (74, 21), (100, 32), (88, 50), (66, 72), (54, 78), (40, 66), (22, 50)], a.lin(0, 20, 0, 78, '#ffd95a', '#f2a92e', '#a8641c'), '#7a4210', 1.2); a.blob([(10, 31), (34, 20), (74, 19), (102, 31), (76, 38), (36, 38)], '#7fd05a', '#3f8a36', 1)
    for x, y, r in ((32, 48, 6), (54, 50, 8), (76, 47, 6), (44, 62, 4), (64, 64, 5), (88, 40, 3), (24, 40, 2.6)): a.ell(x, y, r, r * .9, '#8a4c12'); a.ell(x + .6, y + .9, r * .8, r * .72, '#4a2408')
    for x, y, r in ((28, 28, 4), (48, 31, 5), (70, 27, 4.4), (86, 31, 3.4), (57, 24, 3)): a.ell(x, y, r, r * .42, '#2c5a2a'); a.ell(x, y + .3, r * .72, r * .28, '#160c04')
    a.shovel(66, 27, .95, 14); a.sparks(8, '#ffffff', 1.4, 3, 6, 106, 4, 22)

@scene
def diana_chimera(a):
    a.bg('#160a2e', '#3a1a63', '#160a2e'); a.glow(56, 52, 50, '#c98aff', .55)
    for x, y, c, t in ((28, 32, '#ff9d3d', -20), (56, 22, '#ff5dc8', 0), (84, 32, '#4dffc4', 20)):
        a.taper([(56, 60), ((56 + x) / 2, 52), (x, y + 8)], 3, 11, (c, .55)); a.glow(x, y, 17, c, .7); a.disc(x, y, 9.4, c)
    a.poly([(20, 25), (22, 17), (28, 23), (34, 17), (36, 25)], '#ff9d3d'); [a.disc(28 + math.cos(t) * 10, 32 + math.sin(t) * 10, 2.6, '#c9602a') for t in [i * .7 for i in range(9)]]; a.disc(28, 32, 8, '#ffb95c')
    a.taper([(51, 16), (45, 8), (38, 12)], 3.4, 1, '#ffe6f5'); a.taper([(61, 16), (67, 8), (74, 12)], 3.4, 1, '#ffe6f5'); a.poly([(76, 32), (84, 22), (92, 32), (84, 42)], '#7dffd8'); a.path([(84, 40), (84, 46), (81, 49)], 1, '#ff3b5c')
    for x, y in ((28, 31), (56, 21), (84, 30)): a.ell(x - 3, y, 1.4, 1.8, '#1a0a20'); a.ell(x + 3, y, 1.4, 1.8, '#1a0a20')
    a.poly([(56, 66), (24, 58), (18, 74), (56, 82)], '#f4e8cf', '#4a2468', 1.2); a.poly([(56, 66), (88, 58), (94, 74), (56, 82)], '#e2d2b0', '#4a2468', 1.2)
    for i in range(3): a.seg(28, 64 + i * 4, 50, 69 + i * 4, .8, '#a58acb'); a.seg(62, 69 + i * 4, 84, 64 + i * 4, .8, '#a58acb')
    a.sparks(12, '#ffd8ff', 1.2, 3.4)

@scene
def diana_pace(a):
    a.bg('#f2b35c', '#e8794a', '#8a3a3f')
    for i in range(16): y = a.r.uniform(4, 80); x = a.r.uniform(-10, 60); a.seg(x, y, x + a.r.uniform(18, 46), y, a.r.uniform(.6, 1.6), ('#ffffff', .35))
    a.blob([(0, 84), (6, 72), (22, 64), (40, 74), (52, 84)], '#6b3a24')
    for i in range(20): a.disc(a.r.uniform(4, 52), a.r.uniform(44, 76), a.r.uniform(1, 2.8), a.r.choice(('#7a4528', '#9b6238', '#5a3018')))
    a.shovel(38, 62, 2.0, 62); a.watch(82, 28, 18, '#ffd34d', 300); a.sparks(6, '#fff6c0', 2, 4, 60, 108, 4, 60)

@scene
def diana_inq(a):
    a.bg('#120a1e', '#3a1430', '#7a2a2f'); a.peaks(46, 18, '#1c0c22'); a.glow(56, 40, 44, '#ff7a3d', .4)
    for y, s, xs, c in ((54, 1.0, range(6, 112, 13), '#4a1628'), (67, 1.35, range(0, 118, 19), '#651c2e')):
        for i, x in enumerate(xs): a.hood(x + a.r.uniform(-1, 1), y, s, c, '#ff9d4d')
    a.glow(56, 52, 26, '#ffcf6b', .6); a.hood(56, 84, 3.1, '#a3283a', '#fff2a0'); a.path([(40, 40), (40, 84)], 2, '#5a3a22'); a.flame(40, 41, 6.4); a.hood(17, 85, 1.9, '#7a2236'); a.hood(94, 85, 1.9, '#7a2236')


# ---------------- The Hunt
HUN = ('#12060f', '#3a0d1c', '#7a1a22')

@scene
def wheel_rare(a):
    a.bg('#1a0b33', '#4a1f6e', '#c2475d'); a.stars(40, 50); a.moon(82, 24, 15, '#ffe9c0'); a.peaks(74, 24, '#241038'); a.dragonhead(44, 46, 1.42, '#40306e', '#ffd34d', jaw=0); a.gem(94, 60, 7.4, '#ff5de0'); a.glow(94, 60, 18, '#ff8af0', .6); a.gem(94, 60, 7.4, '#ff5de0'); a.sparks(8, '#ffe9c0', 1.4, 3)

@scene
def slayer_1(a):
    a.bg('#2b1a14', '#4a2c1c', '#24140e')
    for i in range(6): a.rect(0, i * 14.4, W, 13.6, a.lin(0, 0, W, 0, '#5a3822', '#6e4629', '#4a2c1a'), .4); a.seg(0, i * 14.4 + 6, W, i * 14.4 + 7, .4, ('#2b180d', .5))
    with a.at(52, 42, -4):
        a.poly([(-26, -34), (24, -35), (27, 30), (18, 35), (-24, 33)], ('#000000', .4)); a.poly([(-28, -36), (23, -37), (25, 28), (16, 33), (-27, 31)], a.lin(0, -36, 0, 32, '#f0dcae', '#d2b27c'), '#7a5a30', 1); a.text('WANTED', -2, -27, 9, '#5a2414'); a.rect(-18, -20, 33, 28, '#8a6a42', 1)
        a.poly([(-12, 8), (-13, -8), (-10, -17), (-6, -10), (3, -10), (7, -17), (10, -8), (9, 8)], '#2a1218'); a.disc(-6, -5, 1.8, '#ff4040'); a.disc(3, -5, 1.8, '#ff4040'); a.poly([(-7, 2), (4, 2), (2, 5), (-5, 5)], '#ffe6c0'); a.coin(-14, 18, 4); a.rect(-7, 15, 24, 2, '#7a5a30'); a.rect(-7, 20, 16, 2, '#7a5a30'); a.disc(15, 26, 5, '#c22d3a', '#6e1420', 1)
    a.sword(76, 22, 34, 205, '#dfe7f2')

@scene
def slayer_100(a):
    a.bg('#30343f', '#4a505e', '#262a34')
    for r in range(7):
        for c in range(-1, 6): a.rect(c * 21 + (r % 2) * 10.5, r * 12.4, 20, 11.4, a.r.choice(('#525968', '#4a5060', '#5a6272')), 1)
    a.glow(24, 30, 50, '#ff9a4a', .45)
    for i in range(20):
        x, y = 34 + (i % 5) * 15, 10 + (i // 5) * 17
        for k in range(4): a.seg(x + k * 2.6, y, x + k * 2.6 - .5, y + 11, 1.1, '#e6e0d2')
        a.seg(x - 2, y + 9, x + 10, y + 1.6, 1.2, '#ff6b52' if i == 19 else '#e6e0d2')
    a.rect(8, 40, 4, 18, '#5a3a22'); a.flame(10, 40, 7); a.sword(26, 74, 40, -12); a.rect(0, 78, W, 6, '#1c1f28')

@scene
def slayer_pb(a):
    a.bg(*HUN); a.rays(56, 42, 12, '#ff5a5a', .14, 10); a.glow(56, 42, 44, '#ff4a4a', .35); a.sword(20, 76, 70, 42); a.sword(92, 76, 70, -42); f = '#e0a93a'
    a.poly([(42, 14), (70, 14), (58, 42), (70, 70), (42, 70), (54, 42)], ('#dff2ff', .92), '#4a5a72', 1.4); a.poly([(47, 26), (65, 26), (57, 42), (55, 42)], '#d9263c'); a.poly([(56, 54), (66, 69), (46, 69)], '#d9263c'); a.seg(56, 42, 56, 62, 1, '#ff5a6a')
    for y in (9, 70): a.rect(37, y, 38, 5.4, f, 1.6, dark(f, .5), 1)
    a.sparks(8, '#ffd0d0', 1.4, 3)

@scene
def zealot_eye(a):
    a.bg('#07040f', '#1c0f33', '#3a2352'); a.stars(50, 60, '#e0c8ff'); a.hills(74, 5, '#d8d49a'); a.hills(79, 3, '#aaa56e')
    for x, h in ((14, 34), (96, 44), (104, 28)): a.rect(x - 4, 76 - h, 8, h, a.lin(x - 4, 0, x + 4, 0, '#2c2142', '#140d22'))
    a.glow(56, 38, 44, '#d04dff', .7); a.ball(56, 38, 20, '#8a2be2'); a.ell(56, 38, 15, 10, '#f6e6ff'); a.disc(56, 38, 8, a.rad(56, 38, 8, '#ff9dff', '#d02bff', '#6a0fb8')); a.ell(56, 38, 2.2, 7, '#12041c'); a.disc(53, 34.6, 1.8, '#ffffff')
    a.ring(56, 40, 30, 1.6, ('#ffb3ff', .9), 10, 170, 9, -12); a.ring(56, 40, 30, 1, ('#ffb3ff', .5), 190, 350, 9, -12); a.sparks(9, '#ffd0ff', 1.4, 3.4)

@scene
def zealots_5k(a):
    a.bg('#05030a', '#120a22', '#2a1a3d'); a.moon(56, 12, 7, '#cbb8f0')
    for row in range(7):
        y = 24 + row * 9; s = .55 + row * .16
        for i in range(10):
            x = i * 12.6 + (row % 2) * 6 + a.r.uniform(-2, 2); a.rect(x - 2.6 * s, y - 3 * s, 5.2 * s, 40, ('#07040d', .85), 1.4 * s)
            for d in (-1.5, 1.5): a.glow(x + d * s, y, 3.4 * s, '#e05dff', .7); a.ell(x + d * s, y, 1.1 * s, .6 * s, '#ffd6ff')
    a.sword(56, 90, 34, 0, '#c8f6ff')

@scene
def zealot_pity(a):
    a.bg('#2c3550', '#56627f', '#8a90a0'); a.rect(0, 68, W, 16, '#3f475c'); a.ell(56, 73, 34, 5, ('#9fb4d8', .5))
    for _ in range(46): x, y = a.r.uniform(18, 96), a.r.uniform(26, 78); a.seg(x, y, x - 1.6, y + 6, .7, ('#bcd8ff', .8))
    for d, c in ((0, '#39415a'), (-2.4, '#5a6480')): a.cloud(56, 17 + d, 16, c)
    a.poly([(46, 74), (43, 60), (69, 60), (66, 74)], '#e8a04a', '#7a4414', 1); [a.seg(46.5 + i * 4, 61, 47.6 + i * 3.6, 73, .8, '#b8702a') for i in range(6)]; a.blob([(40, 60), (45, 50), (56, 45), (67, 50), (72, 60)], a.lin(0, 46, 0, 60, '#ffd6ea', '#f08ab8')); a.rect(54.4, 34, 3.2, 12, '#7ad0ff'); a.path([(56, 33), (55, 29), (57, 26)], 1.4, ('#d0d4de', .9))
    a.poly([(80, 76), (88, 54), (97, 74)], '#8a6bd8', '#3a2470', 1); a.disc(88, 53, 2.4, '#ffe27a'); a.disc(87, 68, 1.5, '#ffe27a'); a.disc(90, 62, 1.3, '#ff8ab8')

@scene
def dragon_top(a):
    a.bg('#2a0a0a', '#a8321c', '#ffb14a'); a.glow(70, 40, 60, '#ffd36b', .55); a.peaks(78, 14, '#2a0d10'); a.dragonhead(80, 34, 1.75, '#7a1c24', '#ffe94d', flip=True, jaw=8)
    a.poly([(50, 48), (24, 40), (6, 54), (20, 54), (10, 66), (28, 60), (34, 68)], ('#ff8a1c', .85)); a.poly([(48, 50), (30, 47), (18, 55), (32, 55), (34, 62)], ('#fff0a0', .95)); a.hills(80, 2, '#170608'); a.guy(18, 80, 1.7, '#22305c', legs=1); a.sword(25, 67, 27, 28, '#e8f6ff'); a.sparks(12, '#ffd36b', 1, 2.4)

@scene
def dragon_frags(a):
    a.bg('#1c2233', '#3a4660', '#5a6a86'); a.ell(56, 66, 44, 11, '#232a3b'); a.glow(56, 52, 40, '#b9a6ff', .4)
    for x, y, s, t in ((34, 58, 15, -28), (58, 44, 20, 6), (82, 60, 14, 32)):
        a.ell(x, y + s * .75, s * .7, 2.6, ('#000010', .4))
        with a.at(x, y, t): a.poly([(-s * .5, -s * .3), (-s * .1, -s), (s * .45, -s * .5), (s * .55, s * .3), (0, s * .7), (-s * .4, s * .4)], a.lin(-s, -s, s, s, '#d8c8ff', '#8a6bd8', '#4a3484'), '#2a1a52', 1.1); a.poly([(-s * .1, -s), (0, 0), (-s * .4, s * .4), (-s * .5, -s * .3)], ('#ffffff', .4)); a.seg(0, 0, s * .5, -s * .1, .7, '#2a1a52')
    for _ in range(12): x, y = a.r.uniform(18, 94), a.r.uniform(62, 74); a.poly([(x, y), (x + 2, y - 1.6), (x + 3, y + 1)], '#a892e8')
    a.text('AGAIN?', 56, 14, 11, '#e8e0ff', line='#241a40', lw=2.4)
