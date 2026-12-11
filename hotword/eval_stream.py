# Porównanie silników hasła na długich nagraniach, tak jak działają w Kokpicie (strumień, fragmenty 0,2 s):
#  - fałszywe wywołania na godzinę na nagraniach bez hasła (radio, YouTube itp.),
#  - trafienia: hasło wstawione w te same nagrania głosami, których model nie słyszał w treningu.
# openWakeWord liczony dokładnie jak OwwDetector w WakeEngines.kt; Vosk jak VoskDetector + Hotword.isWake.
# Uruchomienie: ~/venvs/oww/bin/python eval_stream.py model.onnx vosk_model_dir plik.wav [plik.wav…]
import json
import os
import sys

import numpy as np
import onnxruntime as ort
import soundfile as sf
from vosk import KaldiRecognizer, Model, SetLogLevel

SetLogLevel(-1)
SR = 16000
RES = os.path.join(os.path.dirname(ort.__file__), "..", "openwakeword", "resources", "models")
PHRASES = [["ok", "bmw"], ["okej", "bmw"], ["hej", "bmw"]]
DECOYS = ["to", "jest", "nie", "tak", "co", "no", "dobrze", "a", "i", "w", "na", "do", "po", "be", "em", "wu",
          "bez", "bo", "bardzo", "ale", "tu", "ten", "ma"]
MIN_BMW = [0.95, 0.8, 0.6]
MIN_LEAD = [0.8, 0.4, 0.3]


class Oww:
    def __init__(self, model):
        o = ort.SessionOptions(); o.intra_op_num_threads = 1; o.inter_op_num_threads = 1
        self.mel = ort.InferenceSession(os.path.join(RES, "melspectrogram.onnx"), o)
        self.emb = ort.InferenceSession(os.path.join(RES, "embedding_model.onnx"), o)
        self.word = ort.InferenceSession(model, o)
        self.raw = np.zeros(1760, np.float32); self.fill = 0
        self.pending = []
        self.melbuf = [np.ones(32, np.float32)] * 76
        self.feats = []

    def feed(self, chunk):
        """Zwraca listę wyników (po jednym na 80 ms)."""
        out = []
        self.pending.extend(chunk.tolist())
        while len(self.pending) >= 1280:
            c = np.array(self.pending[:1280], np.float32); del self.pending[:1280]
            self.raw = np.concatenate([self.raw[1280:], c]); self.fill = min(1760, self.fill + 1280)
            if self.fill < 1760:
                continue
            m = self.mel.run(None, {"input": self.raw[None]})[0].reshape(-1, 32) / 10 + 2
            self.melbuf = (self.melbuf + list(m))[-76:]
            w = np.array(self.melbuf, np.float32)[None, :, :, None]
            self.feats = (self.feats + [self.emb.run(None, {"input_1": w})[0].reshape(96)])[-16:]
            if len(self.feats) == 16:
                out.append(float(self.word.run(None, {"input": np.array(self.feats, np.float32)[None]})[0].reshape(-1)[0]))
        return out


class Vosk:
    def __init__(self, model, sens=1):
        self.r = KaldiRecognizer(model, SR, json.dumps([" ".join(p) for p in PHRASES] + DECOYS + ["[unk]"]))
        self.r.SetWords(True)
        self.sens = sens
        self.prev, self.prev_t, self.t = [], -10, 0.0

    def wake(self, seq):
        for p in PHRASES:
            n = len(p)
            for end in range(n - 1, len(seq)):
                ok = True
                for k in range(n):
                    w = seq[end - n + 1 + k]
                    lim = MIN_BMW[self.sens] if k == n - 1 else MIN_LEAD[self.sens]
                    if w["word"] != p[k] or w["conf"] < lim or (k > 0 and w["start"] - seq[end - n + k]["end"] >= 1.0):
                        ok = False; break
                if ok:
                    return True
        return False

    def feed(self, chunk):
        self.t += len(chunk) / SR
        if not self.r.AcceptWaveform(chunk.astype(np.int16).tobytes()):
            return False
        words = json.loads(self.r.Result()).get("result", [])
        if not words:
            return False
        p = self.prev if self.t - self.prev_t < 2.5 else []
        if self.wake(p + words):
            self.prev = []
            return True
        self.prev = (p + words)[-1:]; self.prev_t = self.t
        return False


def run(path_audio, model, vmodel, thresholds):
    a, sr = sf.read(path_audio, dtype="int16")
    o, v = Oww(model), Vosk(vmodel)
    times_v, scores = [], []
    for i in range(0, len(a) - 3200, 3200):  # 0,2 s jak w Kokpicie
        c = a[i:i + 3200]
        scores += o.feed(c)
        if v.feed(c):
            times_v.append(i / SR)
    scores = np.array(scores)
    return scores, times_v, len(a) / SR


def hits(scores, thr):
    """Wywołania z przerwą 2 s (25 kroków po 80 ms); zwraca czasy w sekundach."""
    out, last = [], -100
    for i, s in enumerate(scores):
        if s >= thr and i - last > 25:
            out.append(i * 0.08 + 2.0); last = i
    return out


if __name__ == "__main__":
    model, vdir, files = sys.argv[1], sys.argv[2], sys.argv[3:]
    vmodel = Model(vdir)
    for f in files:
        scores, tv, dur = run(f, model, vmodel, None)
        h = dur / 3600
        line = [f"{os.path.basename(f)} ({dur / 60:.0f} min): Vosk {len(tv)} ({len(tv) / h:.1f}/h)"]
        for thr in (0.4, 0.5, 0.6, 0.7, 0.8, 0.9):
            line.append(f"OWW≥{thr}: {len(hits(scores, thr))}")
        print(" | ".join(line), flush=True)
        if tv:
            print("   Vosk w sekundach:", [round(t) for t in tv][:30])
