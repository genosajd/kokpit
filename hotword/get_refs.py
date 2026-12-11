# Próbki głosów do klonowania (XTTS): nagrania mowy z AudioSet (dzieci, kobiety, mężczyźni), bez muzyki.
# Pobiera kolejne części zbioru, wycina mowę do data/refs/<rodzaj>_<id>.wav i usuwa pobrany plik.
import io, os, subprocess, sys
import numpy as np, pyarrow.parquet as pq, soundfile as sf
from scipy.signal import resample_poly
D = os.path.join(os.path.dirname(os.path.abspath(__file__)), "data")
KINDS = {"Child speech, kid speaking": "dziecko", "Female speech, woman speaking": "kobieta",
         "Male speech, man speaking": "mezczyzna", "Speech": "mowa"}
BAD = {"Music", "Singing", "Vehicle", "Car", "Engine", "Laughter", "Crowd", "Television", "Radio", "Chatter"}
for i in range(38):
    p = os.path.join(D, f"audioset_{i:02d}.parquet")
    keep = i < 2
    if not os.path.exists(p):
        subprocess.run(["curl", "-sL", "-o", p, f"https://huggingface.co/datasets/agkphysics/AudioSet/resolve/main/data/bal_train/{i:02d}.parquet"], check=True)
    t = pq.read_table(p, columns=["video_id", "audio", "human_labels"])
    n = 0
    for vid, au, hl in zip(t.column("video_id").to_pylist(), t.column("audio").to_pylist(), t.column("human_labels").to_pylist()):
        s = set(hl)
        if s & BAD: continue
        kind = next((KINDS[k] for k in KINDS if k in s), None)
        if kind is None: continue
        try:
            a, sr = sf.read(io.BytesIO(au["bytes"]), dtype="float32", always_2d=True)
        except Exception:
            continue
        a = a.mean(axis=1)
        if sr != 22050:
            g = np.gcd(sr, 22050); a = resample_poly(a, 22050 // g, sr // g).astype(np.float32)
        if len(a) < 22050 * 4 or np.abs(a).max() < 0.02: continue
        sf.write(os.path.join(D, "refs", f"{kind}_{vid}.wav"), a / np.abs(a).max() * 0.9, 22050)
        n += 1
    print(i, n, flush=True)
    if not keep: os.remove(p)
print("GOTOWE")
