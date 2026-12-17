"""Check offline audit files without publishing or modifying either sidecar."""
import hashlib
import subprocess
import sys
import tempfile
from pathlib import Path


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def read(name):
    return (root / name).read_text(encoding='utf-8-sig').splitlines()


def bundle(path):
    data = path.read_bytes()
    require(hashlib.sha256(data[:-32]).digest() == data[-32:], path)
    manifest, audio = data[:-32].split(b'\n\n', 1)
    rows = [line.split('\t') for line in manifest.decode().splitlines()[1:]]
    seen = set()
    for fields in rows:
        sha, size = fields[4], int(fields[5])
        if sha in seen:
            continue
        require(hashlib.sha256(audio[:size]).hexdigest() == sha, sha)
        seen.add(sha)
        audio = audio[size:]
    require(not audio, path)
    return rows


root, english, hindi = map(Path, sys.argv[1:])
en, hi = bundle(english), bundle(hindi)
require(len(en) == 108 and len(hi) == 54, 'inventory')
active = read('index.txt')
require(active[0] == 'SMA2\troles\t+0%\t+0Hz\tmp3\tgain1', 'index')
expected = [r + ['en', 'en-US', 'en-US-AvaNeural'] for r in en] + hi
require(sorted(active[1:]) == sorted('\t'.join(r) for r in expected), 'merge')
hashes = dict((name, sha) for sha, name in map(str.split, read('installed.txt')))
sizes = {name: int(n) for n, name in map(str.split, read('sizes.txt'))}
require(set(hashes) == {r[4]+'.mp3' for r in expected}, 'stale files')
for row in expected:
    name = row[4]+'.mp3'
    require(hashes[name] == row[4] and sizes[name] == int(row[5]), name)
for r in hi:
    voice = 'en-US-AvaNeural' if r[2] == 'meaning' else 'hi-IN-SwaraNeural'
    require(r[7:] == ['hi', voice[:5], voice], r[0])
ids = {r[0] for r in hi}
require(len(ids) == 18, 'Hindi corpus')
for mode, roles in [('hi-rating', ['target','meaning','example']), ('hi-recall', ['target','example'])]:
    require('OK (1 test)' in read(mode+'.log'), mode)
    played = {sid: [] for sid in ids}
    events = []
    for row in read(mode+'.tsv'):
        _, sid, sequence, status = row.split('\t')
        require(status == 'OK', row)
        for role in sequence.split(','):
            played[sid].append(role)
            events.extend([f'start {sid}/{role}', f'end {sid}/{role} true'])
    require(all(v == roles for v in played.values()), mode)
    actual = [line.split(' ', 1)[1] for line in read('timing-'+mode+'.tsv') if line]
    require(actual == events, mode+' callbacks')
# Verify the original English contract against the validated English subset.
with tempfile.TemporaryDirectory() as folder:
    dest = Path(folder)
    for mode in ('rating','recognition','extra','cloze','contrast','recall','reopen'):
        for name in (mode+'.log', mode+'.tsv', 'timing-'+mode+'.tsv'):
            if (root/name).exists():
                (dest/name).write_bytes((root/name).read_bytes())
    (dest/'index.txt').write_bytes(english.read_bytes().split(b'\n\n',1)[0])
    for name in ('installed.txt','sizes.txt'):
        names = {r[4]+'.mp3' for r in en}
        (dest/name).write_text('\n'.join(s for s in read(name) if s.split()[-1] in names))
    subprocess.run([sys.executable, str(Path(__file__).with_name('verify_voice_journey.py')),
                    folder, str(english)], check=True)
print('Verified 162 roles and offline English and Hindi playback')
