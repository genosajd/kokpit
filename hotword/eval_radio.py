# Test na prawdziwym nagraniu radia (bez hasła) + to samo nagranie z wstawionym hasłem w głosach spoza treningu.
# Liczy dla Vosk (czułość 0/1/2) i openWakeWord (próg × liczba kolejnych kroków): fałszywe wywołania na godzinę
# i odsetek trafionych haseł. Uruchomienie: ~/venvs/oww/bin/python eval_radio.py model.onnx vosk_dir radio.wav [...]
import os
import pickle
import random
import sys

import numpy as np
import soundfile as sf
from vosk import Model

import eval_stream as e

SR = 16000
rng = random.Random(3)


def insert_phrases(audio, clips, every=20.0):
    """Co ~20 s hasło (głośniej od radia o 0–12 dB, jak mówiący w aucie przy grającym radiu)."""
    a = audio.astype(np.float32)
    ends = []
    t = 5.0
    while t < len(a) / SR - 5:
        c = rng.choice(clips)
        s = int(t * SR)
        seg = a[s:s + len(c)]
        pr = np.sqrt(np.mean(seg ** 2)) + 1.0
        gain = pr * 10 ** (rng.uniform(0, 12) / 20) / (np.sqrt(np.mean(c ** 2)) + 1e-9)
        a[s:s + len(c)] += c * gain
        ends.append((s + len(c)) / SR)
        t += every + rng.uniform(-3, 3)
    a = a / max(1.0, np.abs(a).max() / 32000)
    return a.astype(np.int16), ends


def events(scores, thr, k):
    ok = np.convolve((np.array(scores) >= thr).astype(int), np.ones(k, int), "valid") >= k
    out, last = [], -100
    for i in np.where(ok)[0]:
        if i - last > 25:
            out.append((i + k - 1) * 0.08 + 2.0)  # czas końca okna w sekundach (pierwsze 2 s rozruchu)
        last = i
    return out


def recall(times, ends):
    return np.mean([any(end - 0.5 <= t <= end + 2.5 for t in times) for end in ends]) * 100


def main():
    model, vdir, files = sys.argv[1], sys.argv[2], sys.argv[3:]
    vm = Model(vdir)
    # głosy sklonowane odłożone z treningu (co siódmy mówca – jak w gen_data.py), w tym dzieci
    import glob
    files_c = sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), "out", "clones", "pos_*.wav")))
    speakers = sorted({os.path.basename(f).split("_", 1)[1].rsplit("_", 1)[0] for f in files_c})
    import zlib
    held = {sp for sp in speakers if zlib.crc32(sp.encode()) % 7 == 0}
    clips = [sf.read(f, dtype="float32")[0] * 32767 for f in files_c if os.path.basename(f).split("_", 1)[1].rsplit("_", 1)[0] in held]
    print("hasła odłożonych mówców:", len(clips), "dzieci:", sum(1 for sp in held if sp.startswith("dziecko")))
    for f in files:
        a, _ = sf.read(f, dtype="int16")
        h = len(a) / SR / 3600
        mixed, ends = insert_phrases(a, clips)
        res = {}
        for name, audio in (("czyste", a), ("z hasłem", mixed)):
            o = e.Oww(model)
            vs = [e.Vosk(vm, s) for s in range(3)]
            vt = [[] for _ in range(3)]
            scores = []
            for i in range(0, len(audio) - 3200, 3200):
                c = audio[i:i + 3200]
                scores += o.feed(c)
                for s in range(3):
                    if vs[s].feed(c):
                        vt[s].append(i / SR)
            res[name] = (scores, vt)
        print(f"== {os.path.basename(f)}: {len(a) / SR / 60:.0f} min, wstawionych haseł {len(ends)}")
        for s in range(3):
            print(f"  Vosk czułość {s}: fałszywe {len(res['czyste'][1][s]) / h:.1f}/h, trafienia {recall(res['z hasłem'][1][s], ends):.0f}%")
        for thr in (0.5, 0.7, 0.9):
            for k in (1, 2, 3):
                fp = len(events(res["czyste"][0], thr, k)) / h
                rc = recall(events(res["z hasłem"][0], thr, k), ends)
                print(f"  OWW próg {thr} kroki {k}: fałszywe {fp:.1f}/h, trafienia {rc:.0f}%")
        # oba naraz: Vosk (czułość 1) i OWW z niższym progiem w ciągu 2,5 s
        for thr in (0.2, 0.3, 0.5):
            for nm in ("czyste", "z hasłem"):
                ow = events(res[nm][0], thr, 1)
                both = [t for t in res[nm][1][1] if any(abs(t - u) <= 2.5 for u in ow)]
                if nm == "czyste":
                    fp = len(both) / h
                else:
                    rc = recall(both, ends)
            print(f"  Oba (Vosk 1 + OWW ≥{thr}): fałszywe {fp:.1f}/h, trafienia {rc:.0f}%")


if __name__ == "__main__":
    main()
