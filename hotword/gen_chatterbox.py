# Hasło „okej / hej BMW” (i zdania-pułapki) setkami różnych głosów: Chatterbox Multilingual (licencja MIT)
# klonuje głos z krótkiej próbki mowy z AudioSet (data/refs/: dzieci, kobiety, mężczyźni) i mówi nim po polsku.
# Zgoda użytkownika na klonowanie głosów do treningu: 2026-12-11. Wynik: out/clones/<pos|neg>_<próbka>_<n>.wav
# (16 kHz). Wznawia się – pomija próbki już zrobione. Kilka części naraz:
#   ~/venvs/xtts/bin/python gen_chatterbox.py <część> <liczba_części>
import glob
import os
import random
import sys

import numpy as np
import soundfile as sf
import torch
from scipy.signal import resample_poly

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "out", "clones")
os.makedirs(OUT, exist_ok=True)
part, parts = int(sys.argv[1]), int(sys.argv[2])
torch.set_num_threads(int(os.environ.get("THREADS", "5")))

POS = ["Okej, be em wu.", "Hej, be em wu.", "Okej be em wu.", "Hej be em wu.", "Oke, be em wu.", "OK, be em wu."]
NEG = ["Okej.", "Hej!", "Be em wu.", "Okej, będę za chwilę.", "Hej, Bartek!", "Okej Google.", "Okej, to wszystko.",
       "Hej, będziesz jechał?", "Okej, bez problemu.", "Be em wu jest szybkie.", "Okej, w lewo.", "Hej, wujku!",
       "Mamo, kiedy dojedziemy?", "Tato, włącz muzykę.", "Okej, a teraz przerwa.", "Hej, co słychać?"]


def refs():
    r = random.Random(5)
    all_refs = sorted(glob.glob(os.path.join(HERE, "data", "refs", "*.wav")))
    special = [p for p in all_refs if not os.path.basename(p).startswith("mowa_")]
    general = [p for p in all_refs if os.path.basename(p).startswith("mowa_")]
    r.shuffle(general)
    return (special + general[:600])[part::parts]


def main():
    from chatterbox.mtl_tts import ChatterboxMultilingualTTS
    tts = ChatterboxMultilingualTTS.from_pretrained("cpu")
    rng = random.Random(10 + part)
    for i, ref in enumerate(refs()):
        name = os.path.basename(ref)[:-4]
        if glob.glob(os.path.join(OUT, f"*_{name}_*.wav")):
            continue
        jobs = [("pos", t) for t in rng.sample(POS, 2)] + ([("neg", rng.choice(NEG))] if i % 2 == 0 else [])
        for n, (kind, text) in enumerate(jobs):
            try:
                w = tts.generate(text, language_id="pl", audio_prompt_path=ref, temperature=rng.uniform(0.6, 0.85),
                                 exaggeration=rng.uniform(0.3, 0.7), cfg_weight=rng.uniform(0.3, 0.6))
                a = resample_poly(w.squeeze().numpy(), 16000, tts.sr).astype(np.float32)
                if 16000 * 0.4 < len(a) < 16000 * 4 and np.abs(a).max() > 0:
                    sf.write(os.path.join(OUT, f"{kind}_{name}_{n}.wav"), a / np.abs(a).max() * 0.9, 16000)
            except Exception as e:
                print("błąd", name, text, e, flush=True)
        print(i, name, flush=True)
    print("GOTOWE", flush=True)


if __name__ == "__main__":
    main()
