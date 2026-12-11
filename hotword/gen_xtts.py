# Hasło „okej / hej BMW” i zdania-pułapki wieloma różnymi głosami: XTTS v2 (Coqui) klonuje głos z krótkiej
# próbki (data/refs/ – dzieci, kobiety, mężczyźni z AudioSet) i mówi nim po polsku. Wynik: out/xtts/*.wav (16 kHz),
# nazwa: <pos|neg>_<rodzaj>_<id>_<n>.wav. Licencja modelu XTTS: CPML (tylko użytek niekomercyjny).
# Uruchomienie: COQUI_TOS_AGREED=1 ~/venvs/xtts/bin/python gen_xtts.py [część] [liczba_części]
import glob
import os
import random
import sys

import numpy as np
import soundfile as sf
import torch
from scipy.signal import resample_poly

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "out", "xtts")
os.makedirs(OUT, exist_ok=True)
part, parts = (int(sys.argv[1]), int(sys.argv[2])) if len(sys.argv) > 2 else (0, 1)
torch.set_num_threads(int(os.environ.get("THREADS", "4")))
rng = random.Random(100 + part)

POS = ["okej be em wu", "hej be em wu", "oke be em wu", "okej BMW", "hej BMW", "OK BMW", "okej, be em wu", "hej, be em wu"]
NEG = ["okej", "hej", "be em wu", "okej, będę", "hej, Bartek", "okej Google", "o kej, to wszystko", "hej, będziesz",
       "okej, bez problemu", "be em wu jest szybkie", "okej, w lewo", "hej, wujku", "ok, w porządku", "e em wu",
       "Dzień dobry, jak się masz?", "Zaraz będziemy w domu.", "Mamo, kiedy dojedziemy?", "Tato, włącz muzykę.",
       "Okej, a teraz krótka przerwa.", "Hej, co słychać u ciebie?"]


def main():
    from TTS.api import TTS
    tts = TTS("tts_models/multilingual/multi-dataset/xtts_v2").to("cpu")
    model = tts.synthesizer.tts_model
    refs = sorted(glob.glob(os.path.join(HERE, "data", "refs", "*.wav")))[part::parts]
    rng.shuffle(refs)
    for ref in refs:
        name = os.path.basename(ref)[:-4]
        if glob.glob(os.path.join(OUT, f"*_{name}_*.wav")):
            continue
        try:
            lat, spk = model.get_conditioning_latents(audio_path=[ref], gpt_cond_len=6, max_ref_length=10)
        except Exception as e:
            print("próbka", name, e, flush=True)
            continue
        jobs = [("pos", t) for t in rng.sample(POS, 3)] + [("neg", t) for t in rng.sample(NEG, 2)]
        for n, (kind, text) in enumerate(jobs):
            try:
                out = model.inference(text, "pl", lat, spk, temperature=rng.uniform(0.6, 0.85),
                                      speed=rng.uniform(0.85, 1.2), enable_text_splitting=False)
                a = np.asarray(out["wav"], np.float32)
                a = resample_poly(a, 2, 3).astype(np.float32)  # 24 kHz → 16 kHz
                if len(a) < 16000 * 0.3 or len(a) > 16000 * 4:
                    continue
                sf.write(os.path.join(OUT, f"{kind}_{name}_{n}.wav"), a / max(1e-6, np.abs(a).max()) * 0.9, 16000)
            except Exception as e:
                print("synteza", name, text, e, flush=True)
        print("gotowe", name, flush=True)


if __name__ == "__main__":
    main()
