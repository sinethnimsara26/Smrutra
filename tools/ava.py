"""Private PC staging for the two synthetic English Journey fixtures only."""
import asyncio, hashlib, json, sys, subprocess, re, math
from pathlib import Path
import edge_speech as edge
from importlib.metadata import version

voice = 'en-US-AvaNeural'
examples = """Did you mean to imply that I was late?
We can infer the season from the leaves.
The green curtains complement the rug.
I wanted to compliment her on the painting.
Please be discreet about the surprise.
The course has three discrete sections.
Try to read the room before telling that joke.
Never cut corners on safety.
I am still on the fence about joining.
We met by chance at the station.
Can you figure out the answer?
I called to check in on my friend.
Let us wrap up the meeting.
Someone needs to step up and lead.
Thanks for the heads-up about the delay.
Please follow through on your promise.
We moved the chairs to make room.
The train arrived on time.
We need a precise measurement.
That was a generous gift.
I commute by train every day.
Please keep your receipt.
How much do you charge for delivery?
I need to charge my phone.
The potter put the bowl in the kiln.
We picked apples in the orchard.
The boats waited in the harbor.
The compass needle pointed north.""".splitlines()

def corpus():
    extra = iter(examples)
    for fixture in ('learning', 'recognition'):
        path = Path('specs/fixtures', fixture+'-demo-v2.json')
        for entry in json.loads(path.read_text(encoding='utf8'))['entries']:
            if entry['language'] != 'en':
                continue
            for s in entry['senses']:
                word = entry['form']
                c = next((c for c in s.get('learning',{}).get('exercises',[]) if c['type']=='cloze'),None)
                example = c['before']+word+c['after'] if c else next(extra)
                assert word in example
                yield s,word,example
    assert not list(extra)

def digest(b):
    return hashlib.sha256(b).hexdigest()

async def generate():
    assert version('edge-tts')=='7.4.2'
    root=Path(sys.argv[1]).resolve()
    edge.CACHE=root/'provider'
    rows=[]
    for s,word,example in corpus():
        for role,text in [('target',word),('meaning',s['meaning']),('example',example)]:
            key=digest(json.dumps(['edge-7.4.2',voice,'+0%','+0Hz','gain1',s['id'],s.get('part_of_speech'),role,text]).encode())
            path=root/'raw'/(key+'.mp3')
            rows.append((s,role,text,path))
    hits = sum(row[-1].is_file() for row in rows)
    print('Voice', voice, 'role cache hits', hits, 'misses', len(rows)-hits)
    for attempt in range(3):
        for s,role,text,path in rows:
            if path.exists(): continue
            try:
                print(s['id'],role,await edge.synthesize(text,voice,path))
            except Exception as e:
                print('Failure',s['id'],role,str(e))
        if all(row[-1].exists() for row in rows): break
        await asyncio.sleep(5)
    missing = [(sense['id'], role) for sense, role, _, path in rows if not path.is_file()]
    if missing:
        raise RuntimeError(f'Missing audio after retries: {missing}')
    return root,rows

def measure(b):
 p=subprocess.run(['ffmpeg','-hide_banner','-xerror','-f','mp3','-i','pipe:0','-af','ebur128=peak=true','-f','null','-'],input=b,capture_output=True,check=True)
 s=p.stderr.decode(errors='replace').split('Summary:')[-1]
 return [float(re.search(k+r':\s+([-\d.]+)',s)[1]) for k in ['I','Peak']]
def gain(b,n):
 # MPEG-2 Layer III mono, 48 kb/s 24 kHz. Side info starts after 4 bytes.
 # main_data_begin 8, private 1, part2_3_length 12, big_values 9, global_gain 8.
 out=bytearray(b)
 assert len(b)%144==0
 for i in range(0,len(b),144):
  assert b[i:i+3]==bytes.fromhex('fff364') and b[i+3]>>6==3
  if not int.from_bytes(b[i+5:i+7],'big')&0x7ff8:continue
  j=i+7
  word=int.from_bytes(b[j:j+2],'big')
  val=(word>>2)&255
  assert 0<=val+n<=255
  out[j:j+2]=(word+4*n).to_bytes(2,'big')
 return bytes(out)

def trim_tail(raw):
    # Leave the leading bit reservoir intact. Preserve 168 ms beyond the last
    # sample above -60 dBFS and remove only complete trailing frames.
    from array import array
    pcm = array('h', subprocess.run(['ffmpeg','-v','error','-xerror','-f','mp3','-i','pipe:0',
        '-f','s16le','-'], input=raw, capture_output=True, check=True).stdout)
    last = next(i for i in reversed(range(len(pcm))) if abs(pcm[i]) > 32)
    assert last > 2400
    return raw[:(last//576 + 8)*144]

def stage(root,rows):
    lines=[]
    stats=[]
    for s,role,text,path in rows:
        raw=trim_tail(path.read_bytes())
        l,p=measure(raw)
        if not (-55<l<0 and -50<p<1 and 1800<=len(raw)<=72000):
            raise ValueError((text,l,p,len(raw)))
        n=min(round((-19.5-l)/1.50515), math.floor((-1.15-p)/1.50515))
        out=gain(raw,n)
        a,t=measure(out)
        assert gain(out,-n)==raw and -28<a<-14 and t<=-1,(text,a,t)
        name=digest(out)
        (root/(name+'.mp3')).write_bytes(out)
        fields=[s['id'],str(s['revision']),role,text,name,str(len(out)),str(len(out)//6)]
        lines.append('\t'.join(fields))
        stats.append([*fields,a,t])
    (root/'clips.tsv').write_bytes(('\n'.join(lines)+'\n').encode())
    (root/'audit.json').write_text(json.dumps(stats,indent=2))
    print(len(lines),'roles',sum(int(row[5]) for row in stats),'bytes',sum(int(row[6]) for row in stats),'ms')

if __name__=='__main__':
    stage(*asyncio.run(generate()))
