"""Verify private, synthetic instrumentation output. No Android or network dependency."""
import csv
import hashlib
import json
import sys
import re
from pathlib import Path

root = Path(sys.argv[1])
pack = Path(sys.argv[2]).read_bytes()


def require(condition, message):
    if not condition:
        raise ValueError(message)


def lines(name):
    return (root / name).read_text(encoding="utf-8-sig").splitlines()


require(hashlib.sha256(pack[:-32]).digest() == pack[-32:], "pack checksum")
header, audio = pack[:-32].split(b"\n\n", 1)
require(lines("index.txt") == header.decode().splitlines(), "installed index differs")
require(lines("index.txt")[0] == "SMA1\ten-US-AvaNeural\t+0%\t+0Hz\tmp3\tgain1", "voice")
hashes = {name: digest for digest, name in map(str.split, lines("installed.txt"))}
sizes = {name: int(size) for size, name in map(str.split, lines("sizes.txt")) if name.endswith(".mp3")}
require(len(sizes) == len(hashes) == 107, "unexpected installed assets")
fixture = Path(__file__).resolve().parents[1] / "specs" / "fixtures"
examples = fixture.parents[1] / "android/app/src/main/java/com/smrutra/app/DemoExamples.kt"
sentences = dict(re.findall(r'"([^"]+)" to "([^"]+)"', examples.read_text(encoding="utf8")))
require(len(sentences) >= 36, "sentence manifest")
senses = {}
cloze = set()
contrast = set()
recognition = set()
for source in ("learning", "recognition"):
    data = json.loads((fixture / (source + "-demo-v2.json")).read_text(encoding="utf8"))
    for entry in data["entries"]:
        if entry["language"] != "en":
            continue
        for s in entry["senses"]:
            sid = s["id"]
            if source == "recognition":
                recognition.add(sid)
            text = {"target": entry["form"], "meaning": s["meaning"], "example": sentences[sid]}
            for ex in s.get("learning", {}).get("exercises", []):
                if ex["type"] == "cloze":
                    cloze.add(sid)
                    require(text["example"] == ex["before"] + ex["answers"][0] + ex["after"], sid)
                elif ex["type"] == "contrast":
                    contrast.add(sid)
            senses[sid] = (str(s["revision"]), text)
require(len(senses) == 36, "unexpected corpus")
results = {}
for mode in ("rating", "recognition", "extra", "cloze", "contrast", "recall", "reopen"):
    require("OK (1 test)" in lines(mode + ".log"), mode + " failed")
    played = {}
    sequence = []
    for line in lines(mode + ".tsv"):
        stamp, sid, roles, status = line.split("\t")
        require(status == "OK" and sid in senses, line)
        played.setdefault(sid, []).extend(roles.split(","))
        for role in roles.split(","):
            if role != "silent":
                sequence.extend([f"start {sid}/{role}", f"end {sid}/{role} true"])
    if (root / f"timing-{mode}.tsv").exists():
        timing = [row.split(" ", 1) for row in lines(f"timing-{mode}.tsv") if row]
        times = [int(t) for t, _ in timing]
        require(times == sorted(times) and [event for _, event in timing] == sequence, mode + " timing")
    results[mode] = played
    if mode in ("rating", "recognition", "extra"):
        if mode == "extra":
            require(len(played) == 8, "Extra should hold 4 fresh questions")
        else:
            require(set(played) == (recognition if mode == "recognition" else set(senses)), mode)
        for sid, seq in played.items():
            require(seq == ["target","meaning","example"] * (2 if mode == "recognition" else 1), (mode,sid,seq))
    elif mode == "reopen":
        require(list(played.values()) == [["target","target"]], "reopen")
    else:
        ids = {"cloze": cloze, "contrast": contrast, "recall": set(senses)}[mode]
        require(set(played) == ids, mode)
        for sid, seq in played.items():
            require(seq == (["silent"] if mode == "contrast" else ["target","example"]), (mode,sid,seq))
    print(mode, len(played), "senses")

seen = set()
distinct = set()
rows = []
for row in lines("index.txt")[1:]:
    sid, rev, role, text, sha, size, ms = row.split("\t")
    key = (sid,role)
    require(key not in seen and role in ("target","meaning","example"), key)
    seen.add(key)
    revision, exact = senses[sid]
    require(rev == revision and text == exact[role], key)
    require(hashes[sha+".mp3"] == sha and sizes[sha+".mp3"] == int(size) == int(ms)*6, sha)
    if sha not in distinct:
        distinct.add(sha)
        require(hashlib.sha256(audio[:int(size)]).hexdigest() == sha, sha)
        audio = audio[int(size):]
    require(role in results["rating"][sid], key)
    rows.append([sid,rev,role,text,sha,size,ms,"yes","complete"] +
                [",".join(results[m].get(sid, [])) for m in results])
require(not audio and len(seen) == 108 and len(distinct) == 107, "incomplete")
with (root/"coverage.csv").open("w", newline="", encoding="utf8") as out:
    writer = csv.writer(out)
    writer.writerow(["sense","revision","role","text","installed_sha256","bytes","ms",
                     "verified_decode","real_player"] + list(results))
    writer.writerows(rows)
print("Verified", len(rows), "roles,", len(distinct), "assets")
