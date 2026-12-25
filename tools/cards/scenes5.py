from kit import *
S = {}
def scene(f): S[f.__name__] = f; return f
GEMS = ['#3fe07a', '#ff9d2e', '#ffe23c', '#3fb4ff', '#b05cff', '#ff3f5e', '#ff5fc0']
def cave(a, *c, floor='#1a1430', n=9):
    a.bg(*(c or ('#0c0a20', '#241a4a', '#3a2a6a')))
    for i in range(n): x = 4 + i * 13; c2 = a.r.choice(GEMS); h = a.r.uniform(6, 15); a.glow(x, 82 - h * .5, h, c2, .3); a.crystal(x, 86, a.r.uniform(4, 7), h + 8, c2, a.r.uniform(-16, 16))
    a.poly([(-2, -2), (114, -2), (114, 10), (100, 6), (92, 14), (80, 5), (66, 11), (52, 4), (38, 13), (24, 6), (12, 12), (-2, 8)], floor)
def hexa(a, x, y, r, c, open=False):
    p = [(x + math.sin(math.radians(60 * i)) * r, y - math.cos(math.radians(60 * i)) * r) for i in range(6)]
    if open: a.poly(p, '#1a133c', '#8a7ad0', 1.2); return
    a.poly(p, c, dark(c, .6), 1.2); q = [(x + (u - x) * .5, y + (v - y) * .5) for u, v in p]
    for i in range(6): a.poly([p[i], p[(i + 1) % 6], q[(i + 1) % 6], q[i]], (light(c, .4) if i in (5, 0) else dark(c, .3) if i in (2, 3) else c), dark(c, .4), .4)
    a.poly(q, light(c, .25)); a.spark(x - r * .3, y - r * .35, r * .22)
def drill(a, x, y, s, rot=0):
    with a.at(x, y, rot, s):
        a.poly([(0, 0), (17, -7.4), (17, 7.4)], a.lin(0, -7, 0, 7, '#f2f7ff', '#9fb0c8', '#56647e'), '#141826', .9); [a.taper([(3 + k * 4, -(3 + k * 4) * .43), (4.6 + k * 4, 0), (4 + k * 4, (3 + k * 4) * .43)], 1.4, 1.4, '#26304a') for k in range(4)]; a.rect(16.4, -8.4, 4, 16.8, '#e0a93a', 1.2, '#2c1c08', .8); a.rect(20, -6.4, 17, 12.8, a.lin(0, -6, 0, 6, '#6fe0b8', '#2a9c7a', '#14584a'), 2.4, '#0a241e', .9); a.gem(28.6, .4, 4, '#ff5fc0'); a.rect(36, -4, 6, 8, '#3a4460', 1.6, '#0c1020', .8); a.rect(26, 6, 5, 9, '#3a4460', 1.6, '#0c1020', .8)


# ---------------- The Hollows
@scene
def nu_25(a):
    cave(a); a.poly([(-2, 60), (114, 60), (114, 86), (-2, 86)], '#241a3a'); a.seg(-2, 66, 114, 66, 2, '#8a93a8'); a.seg(-2, 76, 114, 76, 2.4, '#b0b8c8'); [a.poly([(x, 64), (x + 4, 64), (x + 2, 79), (x - 3, 79)], '#5a3a22') for x in range(0, 114, 11)]
    for x, s in ((18, .8), (52, 1), (88, 1.1)):
        with a.at(x, 70, 0, s): a.poly([(-14, -22), (14, -22), (10, -4), (-10, -4)], a.lin(-14, 0, 14, 0, '#6a7288', '#3a4056'), '#14182a', 1.2); a.disc(-7, -2, 4, '#2a2e3e', '#8a93a8', 1.2); a.disc(7, -2, 4, '#2a2e3e', '#8a93a8', 1.2); [a.gem(-8 + i * 5.4, -24 - (i % 2) * 3, 4, GEMS[(i + int(x)) % 7]) for i in range(4)]
    a.text('25', 92, 22, 13, '#ffe27a', line='#0c0a20', lw=2.4)

@scene
def nu_100(a):
    a.bg('#1a1430', '#3a2a5a', '#5a4a7a'); [a.rect(4 + i * 18, 4, 16, 62, ('#2a2048', .8), 1) for i in range(6)]; a.rect(0, 66, W, 18, '#5a3a26'); a.rect(0, 66, W, 2, '#8a5a3a'); a.rect(22, 34, 68, 34, a.lin(0, 34, 0, 68, '#a84a6a', '#6a2440'), 6, '#2a0c1a', 1.4); a.rect(16, 42, 12, 28, a.lin(0, 42, 0, 70, '#c05a7a', '#7a2c4a'), 5, '#2a0c1a', 1.2); a.rect(84, 42, 12, 28, a.lin(0, 42, 0, 70, '#c05a7a', '#7a2c4a'), 5, '#2a0c1a', 1.2); a.rect(28, 52, 56, 14, '#d86a8a', 3, '#2a0c1a', 1)
    a.guy(56, 66, 1.9, '#2f8a7a'); a.rect(47, 38, 18, 6, '#e8b84a', 2, '#5a3a10', .8); a.disc(56, 39, 2.4, '#fff8d0'); [a.gem(x, y, s, c) for x, y, s, c in ((12, 76, 5, '#3fe07a'), (30, 77, 4, '#ff5fc0'), (82, 77, 4.6, '#3fb4ff'), (100, 75, 6, '#ffe23c'))]; a.path([(56, 0), (56, 12)], 1, '#1a1430'); a.disc(56, 15, 5, '#fff2b0'); a.glow(56, 16, 30, '#fff2b0', .5); a.text('100', 92, 20, 13, '#ffe27a', line='#1a1430', lw=2.4)

@scene
def nu_hand(a):
    cave(a, '#120c2c', '#2a1f58', '#1a1238', n=0); [hexa(a, x, y, 15, c, o) for x, y, c, o in ((30, 26, '#3fe07a', 1), (58, 26, '#ff9d2e', 0), (44, 50, '#ff5fc0', 0), (16, 50, '#ff3f5e', 0), (72, 50, '#ffe23c', 0), (30, 74, '#b05cff', 0), (58, 74, '#3fb4ff', 0))]; a.gem(30, 25, 6, '#ffd34d'); drill(a, 58, 30, 1.25, -28); [a.poly([(x, y), (x + 2, y + 1), (x + .6, y + 3)], '#ffb85a') for x, y in [(a.r.uniform(40, 74), a.r.uniform(12, 46)) for _ in range(14)]]
    s = '#e8b48a'; a.blob([(98, 34), (108, 26), (116, 30), (116, 52), (102, 50)], '#3a6ab0'); a.blob([(88, 30), (96, 24), (104, 30), (104, 42), (94, 44)], s, '#7a4a2a', 1)

@scene
def nu_fast(a):
    a.bg('#1a0c38', '#4a2a8a', '#a86ae0'); [a.seg(a.r.uniform(-10, 50), y, a.r.uniform(60, 118), y, a.r.uniform(.6, 1.8), ('#ffffff', .3)) for y in [a.r.uniform(2, 82) for _ in range(16)]]; hexa(a, 30, 46, 22, '#ff5fc0'); [a.poly([(30 + math.cos(t) * d, 46 + math.sin(t) * d), (33 + math.cos(t) * d, 44 + math.sin(t) * d), (32 + math.cos(t) * d, 49 + math.sin(t) * d)], '#ff9ddc') for t, d in [(a.r.uniform(0, 6.28), a.r.uniform(24, 34)) for _ in range(14)]]; drill(a, 40, 46, 1.5, -10); a.watch(92, 22, 14, '#ffd34d', 36); a.sparks(8, '#ffffff', 1.6, 4)

@scene
def nu_paid(a):
    a.bg('#06241a', '#0f5a3a', '#0a3a28'); a.rays(56, 40, 14, '#8affc0', .14); g = '#e8f4ea'
    with a.at(54, 42, -5): a.poly([(-26, -34), (26, -34), (26, 34), (20, 30), (14, 34), (8, 30), (2, 34), (-4, 30), (-10, 34), (-16, 30), (-22, 34), (-26, 32)], g, '#5a7a68', 1); [a.rect(-20, -28 + i * 7, (24, 30, 20, 27, 22)[i], 2, '#8aa898') for i in range(5)]; [a.rect(12, -28 + i * 7, 9, 2, '#8aa898') for i in range(5)]; a.seg(-20, 8, 21, 8, .9, '#5a7a68'); a.text('+ PROFIT', 0, 18, 9, '#1e9a5a')
    a.coin(92, 62, 11); a.coin(100, 48, 8, rot=20); a.coin(16, 66, 9, rot=-14); a.sparks(9, '#ffffff', 1.5, 3.6)

@scene
def nu_bottom(a):
    a.bg('#3a4458', '#1e2536', '#0a0d16'); [a.poly([(x, 0), (x + 16, 0), (x + 10 + a.r.uniform(-3, 3), 60), (x + 4, 84)], a.r.choice(('#2c3448', '#242b3c', '#343d54'))) for x in range(-8, 120, 13)]; a.poly([(44, -2), (68, -2), (86, 74), (26, 74)], ('#c8d8f0', .13)); a.poly([(-2, 72), (20, 66), (36, 72), (76, 72), (92, 65), (114, 71), (114, 86), (-2, 86)], '#141926'); a.guy(56, 74, 1.7, '#6a5a8a'); a.path([(51, 58), (44, 64), (48, 70)], 2.4, '#5a4a7a'); a.disc(74, 73, 3, '#5a6070'); a.disc(34, 74, 2, '#5a6070'); a.poly([(82, 74), (84, 66), (92, 64), (96, 72)], '#6a7084', '#1a1e2a', .8); a.text('OW', 76, 46, 9, '#c8d0e0', line='#10141e', lw=2, rot=8); a.coin(90, 77, 3.4, 1.6)

@scene
def nu_flawless(a):
    a.bg('#1a0a30', '#4a1f6e', '#1a0a30'); [a.rays(56, 40, 1, GEMS[i % 7], .4, i * 25.7, share=.13) for i in range(14)]; a.glow(56, 40, 46, '#ffffff', .8); a.ell(56, 74, 26, 4, ('#000000', .4)); a.gem(56, 40, 27, '#ff2f6e'); a.rect(34, 70, 44, 11, a.lin(0, 70, 0, 81, '#7a4ab0', '#3a1c60'), 3, '#ffe27a', 1); a.sparks(16, '#ffffff', 2, 5.4); a.spark(44, 27, 9)

@scene
def nu_alloy(a):
    a.bg('#04201c', '#0c5a4a', '#04201c'); a.rays(56, 42, 20, '#7dffd8', .2); a.glow(56, 42, 48, '#5fffc8', .7); m = a.lin(20, 20, 92, 66, '#c8fff0', '#3fd0a8', '#1a7a68', '#8affe0', '#1f8a74')
    a.poly([(18, 58), (34, 30), (94, 30), (78, 58)], m, '#04201c', 1.6); a.poly([(18, 58), (78, 58), (78, 68), (18, 68)], a.lin(18, 58, 78, 68, '#4ae0b8', '#1a7a68'), '#04201c', 1.6); a.poly([(78, 58), (94, 30), (94, 40), (78, 68)], '#14584c', '#04201c', 1.6); a.poly([(32, 53), (42, 36), (80, 36), (70, 53)], None, ('#ffffff', .7), 1); a.gem(56, 44, 7, '#ffd34d'); a.text('1/1000', 56, 14, 11, '#eafff8', line='#04201c', lw=2.4); a.sparks(16, '#ffffff', 1.8, 5)

@scene
def nu_frag(a):
    a.bg('#2a4a7a', '#1a3258', '#2a4a7a'); [a.seg(0, i * 8, W, i * 8, .4, ('#ffffff', .16)) for i in range(12)]; [a.seg(i * 8, 0, i * 8, H, .4, ('#ffffff', .16)) for i in range(15)]; w = ('#e8f4ff', .85)
    a.poly([(12, 60), (28, 30), (72, 30), (56, 60)], None, w, 1); a.poly([(12, 60), (56, 60), (56, 70), (12, 70)], None, w, 1); a.poly([(56, 60), (72, 30), (72, 40), (56, 70)], None, w, 1)
    for x, y, s, r in ((86, 24, 9, 12), (98, 44, 8, -20), (84, 60, 10, 40), (100, 72, 7, 8), (30, 48, 9, -8)):
        with a.at(x, y, r): a.poly([(-s, -s * .3), (-s * .2, -s), (s * .8, -s * .6), (s, s * .4), (0, s * .8), (-s * .7, s * .5)], a.lin(-s, -s, s, s, '#8affe0', '#2a9c80', '#14584a'), '#04201c', 1)
    a.text('A', 20, 24, 8, w); a.text('B', 92, 10, 8, w); a.path([(76, 26), (66, 24), (52, 38)], .8, w); a.text('?', 44, 46, 14, w)


# ---------------- The Grind
def stage(a, *c): a.bg(*c); a.rays(56, 60, 16, '#ffffff', .1)
@scene
def gr_25(a):
    a.bg('#8ad0f0', '#d0f0e0', '#a8d88a'); a.disc(92, 14, 8, '#fff6c0'); a.hills(66, 4, '#6ab050'); a.hills(74, 3, '#4a8a3a'); a.ell(50, 74, 12, 3, '#5a3a20'); a.path([(50, 74), (49, 60), (51, 46)], 2.6, '#3a8a3a'); a.blob([(50, 58), (36, 52), (28, 40), (42, 44)], a.lin(28, 40, 50, 58, '#8ae06a', '#3a9a3a'), '#1f5a24', .8); a.blob([(51, 48), (64, 42), (72, 28), (58, 33)], a.lin(51, 48, 72, 28, '#3a9a3a', '#a0f07a'), '#1f5a24', .8); a.rect(80, 34, 5, 40, '#c8a060', 1, '#6a4a20', .8); [a.seg(80, 38 + i * 6, 83, 38 + i * 6, .7, '#6a4a20') for i in range(6)]; a.text('25', 96, 46, 10, '#2a5a2a', line='#ffffff', lw=1.8); a.poly([(14, 60), (24, 56), (26, 66), (18, 72)], '#8a96a8', '#3a4250', .8); a.path([(24, 58), (30, 54)], 1.4, '#8a96a8')

@scene
def gr_50(a):
    stage(a, '#1a2a5a', '#3a5ab0', '#1a2a5a'); a.glow(56, 40, 42, '#ffe27a', .5); [a.taper([(56 + s * 14, 66), (56 + s * (34 + i * .6), 60 - i * 3), (56 + s * (34 - i * 2.4), 30 - i * 2)], 1.4, .8, '#e0b04a') for s in (-1, 1) for i in range(1)]
    for s in (-1, 1):
        for i in range(6): t = math.radians(118 - i * 27); x, y = 56 + s * math.cos(t - math.pi / 2) * 0 + s * (20 + 14 * math.sin(i * .62)), 66 - i * 9.4; a.ell(x, y, 5, 2.4, '#ffd34d', s * (-50 + i * 6), '#8a5a1c', .7)
    a.disc(56, 40, 20, a.rad(56, 40, 22, '#fff8d0', '#ffd34d', '#c88a1c', fx=50, fy=33), '#6a3a08', 1.4); a.disc(56, 40, 16, None, '#a86a14', 1); a.text('50', 56, 40, 17, '#6a3a08'); a.sparks(9, '#ffffff', 1.6, 4)

@scene
def gr_60(a):
    a.bg('#0a0c24', '#1f2460', '#4a3a9a'); a.stars(60, 80); a.glow(56, 26, 40, '#ffe9b0', .6); a.poly([(6, 86), (56, 24), (106, 86)], a.lin(6, 0, 106, 0, '#8a94c0', '#3a4272'), '#14183a', 1); a.poly([(56, 24), (43, 40), (50, 44), (55, 39), (61, 46), (69, 40)], '#f4f8ff'); a.guy(56, 26, .95, '#d83a5a', arms=1); a.seg(66, 26, 66, 5, 1.2, '#e8d0a0'); a.poly([(66, 5), (82, 9), (66, 14)], '#ff4a5a', '#5a0c1a', .7); a.text('60', 56, 66, 15, '#ffe27a', line='#14183a', lw=2.6); a.spark(90, 16, 5); a.spark(20, 24, 4)

@scene
def gr_three(a):
    stage(a, '#5a1a3a', '#a83a5a', '#5a1a3a')
    for i, (x, y) in enumerate(((56, 70), (54, 52), (57, 34))):
        k = ('#22242e', '#3a2a5a', '#1f4a3a')[i]; a.ell(x, y, 24 - i * 2, 5, dark(k, .3), 0, '#0a0a12', .8); a.rect(x - 14 + i, y - 17, 28 - i * 2, 17, a.lin(x - 14, 0, x + 14, 0, light(k, .25), dark(k, .3)), 1, '#0a0a12', .8); a.ell(x, y - 17, 14 - i, 3, light(k, .15), 0, '#0a0a12', .8); a.rect(x - 14 + i, y - 6, 28 - i * 2, 4, ('#e8304a', '#ffd34d', '#ffffff')[i])
    a.ell(70, 14, 6, 4, '#f4f0ea', 30); a.ell(66, 10, 2, 6, '#f4f0ea', -10); a.sparks(12, '#ffe27a', 1.6, 4)

def calendar(a, x, y, w, h, n, done, top='#e83a4a'):
    a.rect(x + 1.5, y + 2, w, h, ('#000000', .35), 3); a.rect(x, y, w, h, '#fbf6ea', 3, '#3a2a24', 1.4); a.rect(x, y, w, h * .22, top, 3, '#3a2a24', 1.2); [a.rect(x + w * q - 1.2, y - 4, 2.4, 8, '#8a93a8', 1, '#2a2e3a', .6) for q in (.22, .78)]
    cols = 7 if n > 9 else n if n < 5 else 4; rows = -(-n // cols); cw, ch = (w - 8) / cols, (h * .78 - 8) / rows
    for i in range(n):
        cx, cy = x + 4 + cw * (i % cols + .5), y + h * .22 + 4 + ch * (i // cols + .5); a.rect(cx - cw * .42, cy - ch * .42, cw * .84, ch * .84, '#eadfc8', 1)
        if i < done: a.seg(cx - cw * .24, cy, cx - cw * .05, cy + ch * .22, max(1, cw * .11), '#2a9a4a'); a.seg(cx - cw * .05, cy + ch * .22, cx + cw * .28, cy - ch * .24, max(1, cw * .11), '#2a9a4a')
@scene
def gr_streak3(a): a.bg('#f0b06a', '#e88a5a', '#c85a5a'); a.rays(56, 42, 12, '#ffffff', .14); calendar(a, 24, 18, 64, 54, 3, 3)
@scene
def gr_streak7(a): a.bg('#4aa0d8', '#2a6ab0', '#1a3a7a'); a.rays(56, 42, 14, '#ffffff', .14); calendar(a, 14, 16, 70, 58, 7, 7, '#2a5ac0'); a.flame(96, 66, 11); a.text('7', 96, 60, 11, '#ffffff', line='#a8300c', lw=2)
@scene
def gr_streak30(a):
    a.bg('#7ac8f0', '#c8f0d8', '#8ad070'); a.disc(18, 14, 8, '#fff6c0'); a.hills(62, 5, '#5aa848'); a.poly([(-2, 68), (114, 68), (114, 86), (-2, 86)], '#3a8a34'); [a.taper([(x, 86), (x + a.r.uniform(-2, 2), 72), (x + a.r.uniform(-5, 5), a.r.uniform(58, 66))], 2.6, .5, a.r.choice(('#5ac04a', '#4aa83c', '#7ae05a', '#2f7a2a'))) for x in range(-2, 116, 3)]; calendar(a, 60, 8, 46, 44, 28, 28, '#8a3ac0'); s = '#f0b890'
    a.taper([(-4, 34), (20, 42), (36, 54)], 13, 10, s); [a.taper([(36 + i * 1.4, 50 + i * 3), (46 + i * 2, 54 + i * 4), (50 + i * 1.6, 61 + i * 3.4)], 4.6, 3, light(s, .05 * i)) for i in range(4)]; a.text('30', 83, 55, 0.1, '#ffffff')

@scene
def gr_hours(a):
    a.bg('#2a2a3a', '#4a4a62', '#2a2a3a'); a.rect(0, 70, W, 14, '#1c1c28'); a.rect(8, 14, 44, 56, '#5a6478', 3, '#14161f', 1.4); a.rect(13, 19, 34, 16, '#0c1a14', 1.4); a.text('100:00', 30, 27, 8.4, '#5dff9a'); a.rect(16, 42, 28, 5, '#14161f', 1); a.poly([(20, 44), (40, 44), (42, 76), (18, 76)], '#f4ecd8', '#8a7a5a', .8); [a.seg(22, 52 + i * 5, 38, 52 + i * 5, .8, '#a89a7a') for i in range(4)]; a.poly([(64, 70), (68, 40), (90, 40), (94, 70)], '#3a6ab0', '#14243a', 1); a.disc(79, 28, 10, '#e8b48a', '#6a3a20', 1); a.poly([(68, 25), (90, 25), (88, 16), (70, 16)], '#d83a4a', '#5a0c18', .8); a.poly([(88, 25), (99, 27), (88, 22)], '#d83a4a', '#5a0c18', .8); a.seg(74, 29, 77, 29, 1, '#3a2418'); a.seg(81, 29, 84, 29, 1, '#3a2418'); a.ell(79, 33.6, 2, 1.4, '#7a2a24'); a.text('Z', 96, 14, 9, '#ffffff'); a.text('z', 104, 7, 6, '#ffffff'); a.rect(70, 50, 8, 9, '#ffffff', 1, '#8a93a8', .6)

@scene
def gr_early(a):
    a.bg('#3a3a7a', '#e87a6a', '#ffd38a'); a.disc(56, 58, 22, '#fff0b0'); a.rays(56, 58, 22, '#fff6d0', .3); a.hills(64, 4, '#5a3a5a'); a.hills(74, 3, '#3a2440'); a.path([(-2, 40), (40, 36), (72, 42)], 3, '#2a1a2a'); b = '#ffb83a'; a.blob([(38, 32), (40, 22), (50, 17), (60, 22), (60, 32), (50, 38)], a.lin(38, 17, 60, 38, '#ffe07a', b, '#d8862a'), '#5a300c', 1); a.poly([(60, 23), (70, 26), (60, 29)], '#ff7a3a', '#5a240c', .8); a.disc(55, 23, 1.7, '#1a1014'); a.disc(54.5, 22.5, .6, '#ffffff'); a.blob([(40, 26), (50, 27), (46, 35), (36, 36)], '#e8962a', '#5a300c', .7); a.poly([(38, 32), (28, 40), (30, 30)], '#d8862a', '#5a300c', .7); [a.text('♪', x, y, s, '#ffffff') for x, y, s in ((78, 20, 10), (90, 12, 8), (86, 30, 7))]; a.path([(66, 27), (70, 32), (68, 36)], 1.6, '#e87a9a')


# ---------------- Money Moves
@scene
def mo_order(a):
    a.bg('#f0c890', '#e8a86a', '#b8744a'); a.rect(0, 66, W, 18, '#8a5230'); b = '#c8925a'; a.poly([(26, 34), (74, 34), (74, 72), (26, 72)], a.lin(26, 0, 74, 0, light(b, .15), b), '#4a2a14', 1.4); a.poly([(74, 34), (90, 26), (90, 62), (74, 72)], dark(b, .25), '#4a2a14', 1.4); a.poly([(26, 34), (42, 26), (90, 26), (74, 34)], light(b, .3), '#4a2a14', 1.4); a.rect(46, 34, 8, 38, '#e8d0a0'); a.poly([(46, 34), (62, 26), (70, 26), (54, 34)], '#f4e4c0'); a.rect(30, 56, 13, 12, '#fff8e8', 1, '#8a6a4a', .6); [a.rect(31.6 + i * 1.7, 58, .9, 7, '#2a1a10') for i in range(6)]; a.disc(86, 60, 15, '#2fae5a', '#ffffff', 2); a.seg(79, 60, 84, 66, 3.4, '#ffffff'); a.seg(84, 66, 94, 54, 3.4, '#ffffff'); a.sparks(5, '#ffffff', 1.4, 3)

@scene
def mo_orders50(a):
    a.bg('#1f2a44', '#34466e', '#1f2a44'); a.rect(0, 76, W, 8, '#5a6a8a')
    for r in range(3):
        a.rect(4, 26 + r * 25, 104, 2.6, '#e87a3a', 0, '#5a240c', .6)
        for i in range(6):
            c = a.r.choice(('#c8925a', '#b87a44', '#d8a870', '#a86a3a')); w, h = a.r.uniform(11, 15), a.r.uniform(11, 18); x = 7 + i * 17; a.rect(x, 26 + r * 25 - h, w, h, c, .6, '#3a2010', .8); a.rect(x + w / 2 - 1.4, 26 + r * 25 - h, 2.8, h, light(c, .35))
    [a.rect(x, 0, 3, H, '#c8542a', 0, '#5a240c', .6) for x in (2, 54, 107)]; a.text('50', 56, 62, 20, '#ffe27a', line='#101828', lw=3.4)

@scene
def mo_sold(a):
    a.bg('#3a1c10', '#6a3820', '#3a1c10'); a.rays(56, 30, 14, '#ffe27a', .14); a.ell(50, 72, 28, 7, '#4a2412'); a.ell(50, 69, 28, 7, a.lin(22, 0, 78, 0, '#a8683a', '#6a3a1c'), 0, '#1f0e06', 1.2)
    with a.at(48, 62, -38): a.rect(6, -2.4, 48, 4.8, a.lin(0, -2, 0, 3, '#d8a060', '#8a5228'), 2, '#2a140a', 1); a.rect(-13, -15, 20, 30, a.lin(-13, 0, 7, 0, '#c88a4a', '#7a4420'), 3, '#2a140a', 1.4); a.rect(-13, -11, 20, 3, '#ffd34d'); a.rect(-13, 8, 20, 3, '#ffd34d')
    a.text('SOLD!', 78, 18, 14, '#ff4a4a', line='#ffffff', lw=2.6, rot=8); [a.seg(30 + math.cos(t) * 24, 60 + math.sin(t) * 14, 30 + math.cos(t) * 32, 60 + math.sin(t) * 19, 1.6, '#ffe27a') for t in (3.4, 3.9, 4.4, 2.9)]

@scene
def mo_big(a):
    a.bg('#1a1030', '#4a2a6a', '#8a4a7a'); a.poly([(30, -2), (50, -2), (80, 66), (18, 66)], ('#fff2c0', .3)); a.poly([(24, 44), (72, 44), (78, 66), (18, 66)], a.lin(0, 44, 0, 66, '#b0304a', '#6a1428'), '#2a0610', 1.2); a.ell(48, 44, 24, 4, '#d84a64', 0, '#2a0610', 1); a.sword(48, 42, 34, 14, '#8affe0', '#ffd34d'); a.glow(50, 26, 22, '#a0fff0', .5)
    for i, x in enumerate(range(4, 114, 12)): c = ('#2a1a3a', '#3a2448', '#1f1430')[i % 3]; a.disc(x, 72, 5.4, c); a.rect(x - 7, 76, 14, 10, c, 3); (a.seg(x + 5, 76, x + 8, 60, 2.6, c), a.rect(x + 4, 49, 9, 11, '#f4ecd8', 1, '#3a2a1c', .7), a.text(str((7, 3, 9)[i % 3]), x + 8.5, 54.5, 6.6, '#c2203a')) if i % 3 == 1 else None
    a.text('10M', 92, 18, 13, '#ffe27a', line='#1a1030', lw=2.6)

@scene
def mo_stonks5(a):
    a.bg('#f4e8c8', '#e0cc98', '#c8b078'); a.disc(50, 44, 28, '#ffffff', '#5a4a2a', 1.4); t = -90
    for f, c in ((.32, '#3fb87a'), (.24, '#3f8ae0'), (.2, '#ffb83a'), (.14, '#e8506e'), (.1, '#a86ae0')):
        t2 = t + f * 360; o = 4 if c == '#e8506e' else 0; m = math.radians((t + t2) / 2); x, y = 50 + math.cos(m) * o, 44 + math.sin(m) * o; a.poly([(x, y)] + [(x + math.cos(math.radians(t + (t2 - t) * k / 24)) * 26, y + math.sin(math.radians(t + (t2 - t) * k / 24)) * 26) for k in range(25)], c, '#5a4a2a', 1); t = t2
    [(a.rect(86, 18 + i * 10, 7, 7, c, 1, '#5a4a2a', .7), a.rect(96, 20 + i * 10, 11, 2.6, '#8a7a50')) for i, c in enumerate(('#3fb87a', '#3f8ae0', '#ffb83a', '#e8506e', '#a86ae0'))]; a.coin(88, 74, 6); a.coin(99, 76, 6)

@scene
def mo_goal(a):
    a.bg('#4a9ad8', '#a8dcf0', '#6ab84a'); a.poly([(-2, 60), (114, 60), (114, 86), (-2, 86)], '#4aa040'); [a.poly([(x, 60), (x + 10, 60), (x + 6 - (56 - x) * .3, 86), (x - 6 - (56 - x) * .3, 86)], ('#ffffff', .1)) for x in range(-4, 114, 22)]; [a.seg(16 + i * 8, 16, 16 + i * 8, 60, .5, ('#ffffff', .6)) for i in range(11)]; [a.seg(14, 20 + i * 7, 98, 20 + i * 7, .5, ('#ffffff', .6)) for i in range(6)]; a.seg(13, 62, 13, 14, 3, '#ffffff'); a.seg(99, 62, 99, 14, 3, '#ffffff'); a.seg(13, 14, 99, 14, 3, '#ffffff'); a.coin(80, 28, 9); [a.seg(40 - i * 4, 62 - i * 3 + j * 5, 68 - i * 2, 36 + j * 5 - i, .9, ('#ffffff', .7)) for i in range(2) for j in range(3)]; a.guy(30, 60, 1.7, '#e8b83a', arms=1, legs=2); a.poly([(33, 50), (42, 44), (44, 50), (36, 56)], '#f0b890')

@scene
def mo_purse(a):
    a.bg('#2a5a4a', '#1a3a30', '#2a5a4a'); d = '#3a5a9a'; a.poly([(8, 4), (104, 4), (104, 84), (8, 84)], a.lin(8, 0, 104, 0, light(d, .12), dark(d, .25))); [a.disc(a.r.uniform(10, 102), a.r.uniform(6, 82), .4, ('#ffffff', .25)) for _ in range(160)]; a.path([(20, 26), (24, 74), (56, 80), (88, 74), (92, 26)], 1.4, '#e8b04a'); a.path([(22.6, 27), (26.4, 71), (56, 77), (85.6, 71), (89.4, 27)], .7, '#e8b04a'); a.poly([(18, 20), (94, 20), (92, 32), (20, 32)], dark(d, .2)); a.pile(56, 32, 34, 26, 60, r=3.4); a.seg(18, 32, 94, 32, 2.4, '#2a4478'); a.seg(19, 34.6, 93, 34.6, .7, '#e8b04a'); a.disc(24, 34, 2, '#d8a040'); a.disc(88, 34, 2, '#d8a040'); a.text('100M', 56, 56, 15, '#ffe27a', line='#14243f', lw=2.6)

@scene
def mo_guard(a):
    a.bg('#e87a5a', '#c84a5a', '#5a1f4a'); [a.seg(56 + math.cos(t) * 34, 34 + math.sin(t) * 26, 56 + math.cos(t) * 50, 34 + math.sin(t) * 40, 1.6, ('#ffffff', .5)) for t in [i * .52 for i in range(12)]]; s = '#f0b890'; a.sword(56, 50, 40, 172, '#a8f0ff', '#ffd34d'); a.taper([(116, 14), (92, 20), (72, 28)], 15, 12, '#3a6ab0'); a.blob([(74, 22), (62, 22), (50, 28), (48, 36), (58, 40), (72, 38)], s, '#7a4428', 1.1); [a.rect(47, 26 + i * 4, 12, 4, light(s, .06 * i), 2, '#7a4428', .7) for i in range(4)]; a.text('PHEW', 28, 72, 12, '#ffffff', line='#5a1f4a', lw=2.4, rot=-8); a.poly([(86, 50), (90, 58), (86, 62), (82, 58)], '#8ad8ff')

@scene
def mo_chests(a):
    a.bg('#3a2a1c', '#6a4a2e', '#3a2a1c'); [a.rect(i * 16, 0, 15, H, ('#000000', .12)) for i in range(7)]; a.rect(0, 78, W, 6, '#241810')
    for i, (x, y, s) in enumerate(((20, 78, 1.15), (47, 78, 1.1), (74, 78, 1.15), (99, 78, 1), (33, 60, 1.1), (60, 61, 1.1), (87, 61, 1.05), (46, 43, 1), (74, 44, 1), (60, 27, .95))): a.chest(x, y, s, 0, a.r.choice(('#8a5528', '#7a4a34', '#6a5a3a', '#9a6030')), a.r.choice(('#f0c04a', '#c8d0dc', '#e0a030')))
    a.guy(104, 60, .01, '#ffffff'); a.sparks(6, '#ffe27a', 1.4, 3.2)


# ---------------- Secrets
def void(a, *c): a.bg(*(c or ('#06030f', '#150a2c', '#0a0518'))); [a.disc(a.r.uniform(0, W), a.r.uniform(0, H), .4, (a.r.choice(('#7dffb0', '#c86bff', '#ffffff')), a.r.uniform(.3, .9))) for _ in range(46)]

@scene
def secret_zen(a):
    void(a); a.glow(56, 40, 50, '#7a5cff', .5); [a.ring(56, 40, r, 1, ('#b8a0ff', .5 - r * .008)) for r in (24, 31, 39)]; a.disc(56, 40, 19, a.rad(56, 40, 20, '#ffffff', '#c8b4ff', '#6a3ae0', fx=50, fy=33)); a.path([(47, 39), (50, 36), (53, 39)], 1.6, '#1a0c3a'); a.path([(59, 39), (62, 36), (65, 39)], 1.6, '#1a0c3a'); a.path([(51, 47), (56, 50), (61, 47)], 1.6, '#1a0c3a'); [a.disc(56 + math.cos(t) * r, 40 + math.sin(t) * r * .9, 1.8, c) for t, r, c in ((.4, 31, '#ff8ad0'), (2.2, 39, '#7dffd8'), (4.4, 31, '#ffe27a'), (5.3, 39, '#8ad4ff'))]; a.path([(36, 74), (56, 70), (76, 74)], 3, ('#c8b4ff', .5)); a.text('zen', 56, 76, 8, '#e8dcff')

@scene
def secret_code(a):
    a.bg('#0a1a0c', '#143a18', '#0a1a0c'); [a.seg(0, y, W, y, .5, ('#5dff7a', .08)) for y in range(0, 84, 2)]; g = '#8aff9a'
    def arrow(x, y, r):
        with a.at(x, y, r): a.rect(-6.4, -6.4, 12.8, 12.8, '#1f5a28', 2, g, 1); a.poly([(0, -4), (4, 1), (1.4, 1), (1.4, 4), (-1.4, 4), (-1.4, 1), (-4, 1)], g)
    for i, r in enumerate((0, 0, 180, 180, 270, 90, 270, 90)): arrow(14 + (i % 4) * 17 + (i // 4) * 0, 26 + (i // 4) * 18, r)
    for x, t, c in ((86, 'B', '#ff5a6a'), (101, 'A', '#5ab4ff')): a.disc(x, 35, 7, c, '#ffffff', 1); a.text(t, x, 35, 8, '#ffffff')
    a.text('+30', 56, 66, 14, '#ffe27a', line='#0a1a0c', lw=2.4)

@scene
def secret_duck(a):
    a.bg('#7ad8e8', '#c0f0f0', '#e8fbf4'); [a.ring(a.r.uniform(0, W), a.r.uniform(0, 60), a.r.uniform(2, 6), .7, ('#ffffff', .8)) for _ in range(16)]; a.water(60, '#4ab8d8', '#1f7aa8'); y = '#ffd12a'; a.blob([(30, 56), (44, 48), (62, 48), (80, 40), (86, 50), (76, 66), (50, 69), (34, 66)], a.lin(30, 40, 86, 69, light(y, .35), y, '#e09a14'), '#7a4a08', 1.2); a.disc(48, 34, 16, a.rad(48, 34, 18, light(y, .5), y, '#e8a81c', fx=43, fy=28), '#7a4a08', 1.2); a.blob([(34, 36), (24, 36), (20, 40), (30, 42), (36, 41)], '#ff8a2c', '#7a300c', 1); a.disc(43, 30, 2.7, '#1a1014'); a.disc(42.2, 29, 1, '#ffffff'); a.blob([(58, 54), (74, 50), (72, 60), (62, 63)], '#f0b01c', '#7a4a08', .8); a.ell(56, 69, 32, 2.6, ('#ffffff', .6)); a.text('quack', 90, 20, 8.6, '#1f5a7a', rot=8)

@scene
def secret_edge(a):
    a.bg('#4a4460', '#3a3450', '#2a2540'); [a.ell(a.r.uniform(0, W), a.r.uniform(0, H), a.r.uniform(1, 5), a.r.uniform(.6, 2.4), (a.r.choice(('#6d6684', '#2a2540', '#7f789a')), .5), a.r.uniform(0, 180)) for _ in range(90)]; a.ell(38, 44, 18, 17, '#1a1628'); a.ell(38, 44, 13, 12, '#0c0a16'); [a.seg(38 + math.cos(t) * 17, 44 + math.sin(t) * 16, 38 + math.cos(t) * a.r.uniform(26, 34), 44 + math.sin(t) * a.r.uniform(24, 32), .9, '#14101f') for t in [i * .7 for i in range(9)]]; drill(a, 40, 44, 1.6, -12); [a.poly([(x, y), (x + 3, y - 1), (x + 2, y + 3)], '#8a84a0') for x, y in [(a.r.uniform(14, 62), a.r.uniform(10, 80)) for _ in range(18)]]; a.text('...why?', 78, 74, 9, '#e8e0ff', line='#1a1628', lw=2)

@scene
def secret_sum(a):
    a.bg('#1f4a3a', '#2a5e4a', '#1f4a3a'); a.rect(5, 6, 102, 66, None, 2, '#a8703a', 4); [a.ell(a.r.uniform(10, 100), a.r.uniform(12, 66), a.r.uniform(6, 16), 3, ('#ffffff', .03), a.r.uniform(-20, 20)) for _ in range(14)]; w = '#f4f8f0'; a.text('9 + 10', 40, 26, 14, w); a.text('=', 74, 26, 14, w); a.text('21', 56, 51, 25, '#ffe27a'); a.path([(38, 66), (56, 63), (76, 67)], 1.4, w); a.rect(8, 73, 96, 3, '#8a5a2c'); a.rect(20, 70.6, 9, 2.6, '#ffffff', 1); a.rect(34, 70.6, 7, 2.6, '#ffb0c0', 1); a.disc(94, 58, 7, '#d83a4a', '#5a0c18', .8); a.path([(94, 52), (95, 48)], 1.2, '#5a3a1c'); a.poly([(95, 49), (101, 46), (99, 51)], '#4aa04a')

@scene
def secret_flick(a):
    void(a, '#2a1448', '#5a2a8a', '#a85ac8'); [a.path([(0, y), (40, y - 8), (112, y - 20)], .8, ('#ffffff', .25)) for y in range(16, 100, 9)]; c = '#43245f'; a.poly([(8, 72), (56, 80), (104, 72), (104, 66), (56, 74), (8, 66)], c, '#1c0c2c', 1)
    for i in range(9): t = math.radians(200 + i * 17.5); x, y = 56 + math.cos(t) * 46, 72 + math.sin(t) * 50; a.poly([(56, 74), (56 + (x - 56) * .5 - 4, 74 + (y - 74) * .62), (x, y), (56 + (x - 56) * .55 + 5, 74 + (y - 74) * .5)], mix('#f4ead8', '#c8b0e0', i / 9), '#3a2450', .8)
    [a.card(x, y, 11, r, cc) for x, y, r, cc in ((18, 18, -30, '#e8506e'), (92, 14, 24, '#3fb4ff'), (104, 42, 50, '#ffb83a'), (56, 10, 8, '#3fd08a'))]

@scene
def secret_timing(a):
    a.bg('#1a0408', '#6a1420', '#e85a2a'); a.rays(80, 30, 16, '#ffd36b', .18); a.poly([(58, 86), (62, 40), (52, 22), (64, 26), (74, 6), (84, 20), (98, 8), (98, 28), (112, 30), (102, 44), (112, 86)], '#1c060c', '#ff6a3a', 1.4); a.poly([(68, 34), (80, 40), (70, 43)], '#ffe94d'); a.poly([(98, 34), (87, 40), (96, 43)], '#ffe94d'); a.poly([(68, 52), (74, 56), (78, 51), (84, 56), (90, 51), (94, 56), (100, 51), (94, 66), (76, 66)], '#ff8a3a'); a.guy(28, 82, 2.3, '#3a6ab0'); a.poly([(14, 60), (28, 64), (42, 60), (42, 72), (28, 76), (14, 72)], '#43245f', '#e0b04a', 1); a.seg(28, 64, 28, 76, .8, '#e0b04a'); a.gem(21, 67.4, 2.6, '#ff5fc0'); a.gem(35, 67.4, 2.6, '#7de8ff'); a.text('one sec', 30, 40, 8.4, '#ffffff', line='#1a0408', lw=2)

@scene
def secret_more(a):
    a.bg('#1f0a30', '#5a1a5a', '#c23a6a'); a.rays(56, 42, 16, '#ffd34d', .18); a.disc(38, 44, 24, '#1a0c24', '#ffd34d', 2.4); [a.poly([(38, 44)] + [(38 + math.cos(math.radians(i * 45 + k * 5)) * 22, 44 + math.sin(math.radians(i * 45 + k * 5)) * 22) for k in range(10)], c) for i, c in enumerate(('#e8506e', '#ffb83a', '#3fd08a', '#3fb4ff', '#a86ae0', '#ff8ad0', '#ffe27a', '#4dd9c8'))]; a.disc(38, 44, 5, '#ffd34d', '#1a0c24', 1.2); a.poly([(33, 14), (43, 14), (38, 24)], '#ffffff', '#1a0c24', 1); a.card(80, 34, 20, 14, '#6a35c9'); a.card(94, 46, 20, 30, '#e8506e'); a.path([(70, 78), (82, 70), (92, 74), (100, 66)], 7, '#f0b890'); a.coin(76, 66, 7); a.text('again!', 78, 12, 9.6, '#ffffff', line='#1f0a30', lw=2.2)

@scene
def secret_eye(a):
    a.bg('#000004', '#0a0414', '#000004'); a.glow(56, 42, 54, '#3aff9a', .28); [a.taper([(56 + math.cos(t) * 60, 42 + math.sin(t) * 46), (56 + math.cos(t + .3) * 44, 42 + math.sin(t + .3) * 33), (56 + math.cos(t) * 33, 42 + math.sin(t) * 22)], 5, .8, '#140a24') for t in [i * .45 for i in range(14)]]
    a.poly([(22, 42), (36, 28), (56, 21), (76, 28), (90, 42), (76, 56), (56, 63), (36, 56)], '#04100a', '#3aff9a', 1); a.blob([(25, 42), (40, 30), (56, 25), (72, 30), (87, 42), (72, 54), (56, 59), (40, 54)], a.rad(56, 42, 34, '#d8ffe8', '#5affb0', '#0a5a38')); a.disc(56, 42, 15, a.rad(56, 42, 15, '#0a2a1c', '#04140c', '#000000')); [a.seg(56 + math.cos(t) * 6, 42 + math.sin(t) * 6, 56 + math.cos(t) * 14, 42 + math.sin(t) * 14, .7, '#3aff9a') for t in [i * .39 for i in range(16)]]; a.ell(56, 42, 3, 11, '#000000'); a.disc(51, 36, 2.4, '#ffffff')
    for x, y, s in ((14, 16, 1), (98, 14, .8), (10, 70, .8), (100, 70, 1)): a.ell(x, y, 5 * s, 2.6 * s, '#5affb0'); a.ell(x, y, 1.2 * s, 2.4 * s, '#000000')
