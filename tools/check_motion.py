"""Audit local staged motion sheets without redistributing any artwork."""
import hashlib
import sys
from pathlib import Path
from PIL import Image

root = Path(sys.argv[1])
week = dict(think='think', ready='ready', again='reflect', hard='support', good='thumb', easy='laugh')
looks = ['cobalt','v-neck','coral','beach','crop'] + [f'day{i}' for i in range(1,8)]
motions = [('easy','ready','good'), ('good','ready','easy'), ('again','ready','easy')]
counts = {}


def validate(file, w, h, cells):
    with Image.open(file) as im:
        assert im.size == (w*cells, h), file
        assert 'A' in im.getbands(), file
        tiles = [im.crop((i*w,0,(i+1)*w,h)) for i in range(cells)]
        assert all(t.getchannel('A').getbbox() for t in tiles), file
        assert len({hashlib.sha256(t.tobytes()).digest() for t in tiles}) == cells, file
        counts[file] = cells


for day in range(1,8):
    strips = list((root/'idle'/str(day)).glob('*-*.webp'))
    assert len(strips) == (44 if day == 1 else 41)
    for strip in strips:
        validate(strip,180,304,15)
print('Home',len(counts),sum(counts.values()))
counts.clear()
for look in looks:
    for pose in week:
        asset = (root/'wardrobe'/look[-1]/f'lesson-{week[pose]}.webp' if look.startswith('day')
                 else root/'ratings'/f'{look}-{pose}.webp')
        with Image.open(asset) as im:
            assert im.width == im.height and im.width >= 256 and 'A' in im.getbands(), asset
        if pose != 'ready':
            count = (21 if look.startswith('day') else 31) if pose in ('again','good','easy') else 15
            validate(root/'bridges'/f'{look}-{pose}.webp',256,256,count)
    for motion in motions:
        assert all(p == 'ready' or root/'bridges'/f'{look}-{p}.webp' in counts for p in motion)
print('Questions',len(counts),sum(counts.values()),'finishes',len(looks)*len(motions))
