"""Run from the repository root with the same private authoring environment as ava.py."""
import asyncio
import json
import sys
from pathlib import Path

import ava

SWARA = 'hi-IN-SwaraNeural'
EXAMPLES = """हर दिन थोड़ा अभ्यास करो।
उसने फिर से प्रयास किया।
हमारे पास एक और विकल्प है।
यह निर्णय आसान नहीं था।
आज परीक्षा का परिणाम आएगा।
मुझे तुम पर विश्वास है।
हम बस की प्रतीक्षा कर रहे हैं।
थोड़ा धैर्य रखो।
पानी की अच्छी व्यवस्था है।
यह मेरे बचपन की एक प्यारी स्मृति है।
आपके सहयोग के लिए धन्यवाद।
बच्चों में बहुत जिज्ञासा होती है।
तुम अपना निर्णय लेने के लिए स्वतंत्र हो।
यह एक महत्त्वपूर्ण सवाल है।
आपकी बात स्पष्ट है।
धीरे धीरे बारिश थम गई।
मुझे अब घर जाना है।
हमें सड़क पर ध्यान देना चाहिए।""".splitlines()


def corpus():
    pairs = []
    for name in ('journey-demo-hindi-v2', 'learning-demo-v2'):
        data = json.loads(Path('specs/fixtures', name+'.json').read_text(encoding='utf8'))
        for entry in data['entries']:
            if entry['language'] == 'hi':
                pairs.extend((s, entry['form']) for s in entry['senses'])
    for (sense, word), example in zip(pairs, EXAMPLES, strict=True):
        assert word in example
        yield sense, word, example


async def build(root):
    assert ava.version('edge-tts') == '7.4.2'
    ava.edge.CACHE = root/'provider'
    (root/'raw').mkdir(parents=True, exist_ok=True)
    rows = []
    for s, word, example in corpus():
        for role, text in [('target', word), ('meaning', s['meaning']), ('example', example)]:
            voice = ava.voice if role == 'meaning' else SWARA
            key = ava.digest(json.dumps(['edge-7.4.2','hi',voice[:5],voice,'+0%','+0Hz','gain1',
                                         s['id'],s['revision'],word,role,text]).encode())
            path = root/'raw'/(key+'.mp3')
            rows.append((s,role,text,path))
            if not path.exists():
                print(s['id'],role,await ava.edge.synthesize(text,voice,path),flush=True)
            else:
                print(s['id'],role,'cached')
    ava.stage(root,rows)
    index = ['SMA2\troles\t+0%\t+0Hz\tmp3\tgain1']
    files = {}
    for line in (root/'clips.tsv').read_text(encoding='utf8').splitlines():
        fields = line.split('\t')
        voice = ava.voice if fields[2] == 'meaning' else SWARA
        index.append('\t'.join([line,'hi',voice[:5],voice]))
        files[fields[4]] = (root/(fields[4]+'.mp3')).read_bytes()
    content = ('\n'.join(index)+'\n\n').encode()+b''.join(files.values())
    (root/'Hindi.sma').write_bytes(content+bytes.fromhex(ava.digest(content)))


if __name__ == '__main__':
    asyncio.run(build(Path(sys.argv[1]).resolve()))
