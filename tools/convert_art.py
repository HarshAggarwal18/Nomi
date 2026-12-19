"""Convert the Nomi art pack (NOMI_COMPLETE_MASTER) into app resources.

Usage: python3 -I tools/convert_art.py <path to NOMI_COMPLETE_MASTER> app/src/main/res
Stills: 256 px WebP. Animations: 256 px animated WebP that play once, keeping each frame's timing.
Needs Pillow. The face_full pictures are not used by the app and can be deleted afterwards.
"""
import struct, sys, os, glob
from PIL import Image

SRC = sys.argv[1]      # .../NOMI_COMPLETE_MASTER
RES = sys.argv[2]      # app/src/main/res
STILL = 256            # stills: the bubble and big Nomi are at most ~100dp
ANIM = 256
ICON = 432             # adaptive icon layer at xxxhdpi (108dp)
draw = os.path.join(RES, 'drawable-nodpi'); raw = os.path.join(RES, 'raw')
os.makedirs(draw, exist_ok=True); os.makedirs(raw, exist_ok=True)

def durations(path):
    b = open(path, 'rb').read(); i = 12; out = []
    while i + 8 <= len(b):
        t = b[i:i+4]; n = struct.unpack('<I', b[i+4:i+8])[0]
        if t == b'ANMF': out.append(int.from_bytes(b[i+8+12:i+8+15], 'little'))
        i += 8 + n + (n & 1)
    return out

def still(src, name, size=STILL, q=82):
    im = Image.open(src).convert('RGBA')
    im = im.resize((size, size), Image.LANCZOS)
    im.save(os.path.join(draw, name + '.webp'), 'WEBP', quality=q, method=6)

def anim(src, name):
    im = Image.open(src); d = durations(src); frames = []
    for i in range(im.n_frames):
        im.seek(i); frames.append(im.convert('RGBA').resize((ANIM, ANIM), Image.LANCZOS))
    assert len(d) == len(frames), (src, len(d), len(frames))
    frames[0].save(os.path.join(raw, name + '.webp'), 'WEBP', save_all=True, append_images=frames[1:],
                   duration=d, loop=1, quality=72, method=6, minimize_size=True, kmin=1, kmax=1)

def avatar(folder, src_prefix, out_prefix):
    for p in sorted(glob.glob(f'{SRC}/{folder}/faces/*.png')):
        still(p, out_prefix + os.path.basename(p)[len(src_prefix):-4])
    for p in sorted(glob.glob(f'{SRC}/{folder}/tasks/*.png')):
        still(p, out_prefix + os.path.basename(p)[len(src_prefix):-4])
    for p in sorted(glob.glob(f'{SRC}/{folder}/animations/*.webp')):
        anim(p, out_prefix + os.path.basename(p)[len(src_prefix):-5])
    still(f'{SRC}/{folder}/app-icon/{src_prefix}icon_foreground.png', f'ic_launcher_{out_prefix}foreground', ICON, 90)
    still(f'{SRC}/{folder}/app-icon/{src_prefix}icon_background.png', f'ic_launcher_{out_prefix}background', ICON, 90)

avatar('boy', 'boy_', 'boy_')
avatar('girl', 'girl_', 'poni_')
boy_outfits = sorted(glob.glob(f'{SRC}/boy/clothing/boy_cloth_*.png')) + sorted(glob.glob(f'{SRC}/boy/clothing/boy_weird_*.png'))
for n, p in enumerate(boy_outfits, 1): still(p, f'boy_outfit_{n}')
for n in range(1, 9): still(f'{SRC}/girl/cloth/cloth_{n}.png', f'poni_outfit_{n}')
print('outfits', len(boy_outfits), 8)
