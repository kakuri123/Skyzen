"""Draws every trophy card picture. python3 build.py [--sheet file] writes ../../src/main/resources/assets/skyzen/textures/gui/cards/<id>.png"""
import sys, os, zlib
from kit import *
import scenes1
S = dict(scenes1.S)
for m in ('scenes2', 'scenes3', 'scenes4', 'scenes5'):
    try: S.update(__import__(m).S)
    except ImportError: pass
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/skyzen/textures/gui/cards')
only = [x for x in sys.argv[1:] if x in S]
sheet = sys.argv[sys.argv.index('--sheet') + 1] if '--sheet' in sys.argv else None
pics = []
os.makedirs(out, exist_ok=True)
for k, f in S.items():
    if only and k not in only: continue
    a = Art(zlib.crc32(k.encode())); f(a); im = a.pixels(); pics.append((k, im))
    im.resize((W * 2, H * 2), Image.NEAREST).quantize(64).save(os.path.join(out, k + '.png'))
    open(os.path.join(out, k + '.png.mcmeta'), 'w').write('{"texture": {"blur": true, "clamp": true}}\n')
if sheet:
    n = 5; z = 3; rows = -(-len(pics) // n); s = Image.new('RGB', (n * (W * z + 6), rows * (H * z + 6)), '#101014')
    for i, (k, im) in enumerate(pics): s.paste(im.resize((W * z, H * z), Image.NEAREST), ((i % n) * (W * z + 6), (i // n) * (H * z + 6)))
    s.save(sheet)
print(len(pics), 'drawn')
