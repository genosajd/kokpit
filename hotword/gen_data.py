# Próbki do treningu hasła „ok / okej / hej BMW” dla openWakeWord.
# Pozytywne: polskie głosy Piper (+ Edge TTS, jeśli jest internet) z różnym tempem i wysokością,
# na tle muzyki, mowy i hałasu z AudioSet oraz z pogłosem pomieszczeń. Negatywne: polskie zdania
# (także podobne do hasła: „okej”, „BMW”, „hej”) i samo tło. Wynik: cechy openWakeWord (N, 16, 96)
# w out/*.npy. Uruchomienie: ~/venvs/oww/bin/python gen_data.py
import asyncio
import glob
import io
import os
import random
import subprocess
import sys

import numpy as np
import pyarrow.parquet as pq
import soundfile as sf
from scipy.signal import fftconvolve, resample_poly

from openwakeword.utils import AudioFeatures
from piper_tts import PiperVoice
from piper_tts.config import SynthesisConfig

SR = 16000
WIN = int(2.4 * SR)  # okno 2,4 s → 21 klatek cech, bierzemy ostatnie 16
HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, "data")
OUT = os.path.join(HERE, "out")
os.makedirs(OUT, exist_ok=True)
rng = random.Random(7)
np_rng = np.random.default_rng(7)

# „ok” Piper czyta jako „około” – dlatego zapis fonetyczny („oke”, „okej”)
POS_TEXTS = [
    "okej be em wu", "okej, be em wu", "oke be em wu", "o kej be em wu", "okej BMW", "OK BMW",
    "hej be em wu", "hej, be em wu", "hej BMW", "okej be em wu?", "hej be em wu!", "okej be em wu.",
]
# trudne negatywy: części hasła i podobne zwroty
CONFUSE = [
    "okej", "ok", "hej", "be em wu", "BMW", "okej, będę", "okej, bez problemu", "hej, Bartek", "okej Google",
    "hej Siri", "o ka", "okej, to jedziemy", "BMW jest szybkie", "be em wu piątka", "okej, wiem", "hej, Wojtek",
    "okej, może", "audi albo be em wu", "ej, be em", "okej, bo", "hej, będziesz", "o kej, to wszystko", "hej, hej",
    "okej, mamy", "e em wu", "be en wu", "pe em wu", "oke be", "okej bym", "hej bym", "okej, wujek", "hej, wujku",
    "be em wu iks pięć", "okej, bardzo dobrze", "hej, Ewa", "ok, w porządku", "okej, w lewo", "hej, Bemowo",
]
SENTENCES = [
    "Dzień dobry, dzisiaj w programie porozmawiamy o pogodzie na weekend.",
    "Na drodze ekspresowej S8 tworzy się korek w kierunku Warszawy.",
    "Ten utwór był nagrany w studiu w Krakowie w zeszłym roku.",
    "Zostań z nami, po przerwie najnowsze wiadomości sportowe.",
    "Witajcie na moim kanale, dzisiaj testujemy nowy telefon.",
    "Kup teraz, a drugą sztukę dostaniesz za pół ceny.",
    "Polska reprezentacja wygrała wczoraj dwa do jednego.",
    "Skręć w prawo za trzysta metrów, a potem jedź prosto.",
    "Lubię jeździć wieczorem, kiedy na drogach jest pusto.",
    "Jutro będzie słonecznie, temperatura do dwudziestu stopni.",
    "Nie zapomnij kupić chleba i mleka w drodze do domu.",
    "Ceny paliwa znowu poszły w górę na większości stacji.",
    "Ten samochód ma silnik wysokoprężny o mocy stu osiemdziesięciu koni.",
    "W następnym odcinku pokażę wam, jak wymienić olej.",
    "Słuchacie radia, zaraz kolejna piosenka z listy przebojów.",
    "Kochanie, wrócę dzisiaj trochę później z pracy.",
    "Proszę zapiąć pasy, za chwilę ruszamy w trasę.",
    "To była naprawdę długa podróż, ale warto było.",
    "Subskrybujcie kanał i zostawcie łapkę w górę.",
    "W tym tygodniu w kinach pojawi się nowy film akcji.",
    "Oddaję głos naszemu reporterowi, który jest na miejscu.",
    "Przepraszam, czy mógłby pan powtórzyć ostatnie zdanie?",
    "Wczoraj wieczorem spadł pierwszy śnieg w górach.",
    "Ta piosenka zawsze przypomina mi wakacje nad morzem.",
    "Bardzo dziękuję za wszystkie komentarze pod ostatnim filmem.",
    "Sprawdźmy, co się stanie, jeśli dodamy więcej wody.",
    "Na skrzyżowaniu doszło do zderzenia dwóch samochodów.",
    "Mamy dla was konkurs, w którym można wygrać bilety.",
    "Okej, to teraz przejdźmy do najważniejszej części.",
    "Hej, co słychać, dawno się nie widzieliśmy.",
    "Ten model BMW ma bardzo wygodne fotele.",
    "Okej, będę za dziesięć minut pod domem.",
    "Hej, możesz mi podać ten kabel z tyłu?",
    "W BMW serii piątej wymieniłem ostatnio klocki hamulcowe.",
    "Okej Google, jaka będzie jutro pogoda?",
    "Dobra, to jedziemy dalej, zostało jeszcze sto kilometrów.",
    "Pamiętaj, żeby zatankować przed autostradą.",
    "To jest najlepszy koncert, na jakim byłem w tym roku.",
    "Teraz posłuchajcie, co mówią eksperci od finansów.",
    "Hejka, tu Ania, witam was w kolejnym odcinku.",
    "Okej, a teraz krótka przerwa na reklamy.",
    "Ten zespół gra razem już od piętnastu lat.",
    "Na Bemowie otwarto nowy park dla mieszkańców.",
    "Wujek Bogdan zawsze jeździł starym oplem.",
    "Ej, patrz, tam jest wolne miejsce do parkowania.",
    "O której jutro zaczynasz pracę?",
    "Czy ktoś widział moje klucze od mieszkania?",
    "Pięćdziesiąt kilometrów na godzinę w terenie zabudowanym.",
    "Nowy album ukaże się w przyszłym miesiącu.",
    "Hej, hej, hej, wszyscy razem śpiewamy refren.",
]


def load_piper():
    voices = []
    for p in sorted(glob.glob(os.path.join(DATA, "voices", "*.onnx"))):
        voices.append((os.path.basename(p)[:-5], PiperVoice.load(p)))
    return voices


def piper_say(voice, text, length, noise, noise_w):
    cfg = SynthesisConfig(length_scale=length, noise_scale=noise, noise_w_scale=noise_w)
    parts = [c.audio_float_array for c in voice.synthesize(text, syn_config=cfg)]
    if not parts:
        return None
    audio = np.concatenate(parts).astype(np.float32)
    sr = voice.config.sample_rate
    if sr != SR:
        g = np.gcd(sr, SR)
        audio = resample_poly(audio, SR // g, sr // g).astype(np.float32)
    return trim(audio)


def trim(a, thr=0.02):
    idx = np.where(np.abs(a) > thr * max(1e-6, np.abs(a).max()))[0]
    return a[idx[0]:idx[-1] + 1] if len(idx) else a


async def edge_say(text, voice, rate, pitch):
    import edge_tts
    com = edge_tts.Communicate(text, voice, rate=rate, pitch=pitch)
    mp3 = b""
    async for ch in com.stream():
        if ch["type"] == "audio":
            mp3 += ch["data"]
    pcm = subprocess.run(["ffmpeg", "-loglevel", "quiet", "-i", "pipe:0", "-f", "s16le", "-ac", "1", "-ar", str(SR), "pipe:1"],
                         input=mp3, capture_output=True).stdout
    return trim(np.frombuffer(pcm, np.int16).astype(np.float32) / 32768)


def google_say(text):
    """Głos Google Tłumacza (jeden głos, przyda się jako kolejny mówca)."""
    import urllib.parse
    import urllib.request
    url = "https://translate.google.com/translate_tts?ie=UTF-8&tl=pl&client=tw-ob&q=" + urllib.parse.quote(text)
    mp3 = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=20).read()
    pcm = subprocess.run(["ffmpeg", "-loglevel", "quiet", "-i", "pipe:0", "-f", "s16le", "-ac", "1", "-ar", str(SR), "pipe:1"],
                         input=mp3, capture_output=True).stdout
    return trim(np.frombuffer(pcm, np.int16).astype(np.float32) / 32768)


def pitch(a, factor):
    """Prosta zmiana wysokości (i tempa) przez przepróbkowanie – udaje innego mówcę."""
    n = int(round(100 * factor))
    return resample_poly(a, 100, n).astype(np.float32)


def load_background():
    clips = []
    for p in sorted(glob.glob(os.path.join(DATA, "audioset_*.parquet"))):
        t = pq.read_table(p, columns=["audio"])
        for row in t.column("audio").to_pylist():
            try:
                a, sr = sf.read(io.BytesIO(row["bytes"]), dtype="float32", always_2d=True)
            except Exception:
                continue
            a = a.mean(axis=1)
            if sr != SR:
                g = np.gcd(sr, SR)
                a = resample_poly(a, SR // g, sr // g).astype(np.float32)
            if len(a) >= WIN and np.abs(a).max() > 0.01:
                clips.append(a)
    print("tło AudioSet:", len(clips), "nagrań", file=sys.stderr)
    return clips


def load_rirs():
    out = []
    for p in sorted(glob.glob(os.path.join(DATA, "rir", "*.wav"))):
        a, sr = sf.read(p, dtype="float32", always_2d=True)
        out.append(a.mean(axis=1))
    return out


def car_noise(n):
    """Szum kabiny: brązowy szum + buczenie silnika."""
    w = np_rng.standard_normal(n).astype(np.float32)
    b = np.cumsum(w)
    b -= np.convolve(b, np.ones(400) / 400, mode="same")
    b /= max(1e-6, np.abs(b).max())
    t = np.arange(n) / SR
    f = rng.uniform(25, 60)
    b += 0.3 * np.sin(2 * np.pi * f * t) * rng.uniform(0, 1)
    return b.astype(np.float32)


def augment(speech, bg, rirs, end_margin=None):
    """Mowa w oknie 2,4 s (koniec mowy blisko końca okna, gdy end_margin), pogłos, tło, wzmocnienie."""
    if rirs and rng.random() < 0.5:
        r = rng.choice(rirs)
        speech = fftconvolve(speech, r)[: len(speech) + SR // 4].astype(np.float32)
    speech = speech / max(1e-6, np.abs(speech).max())
    win = np.zeros(WIN, np.float32)
    if end_margin is not None:
        end = WIN - int(end_margin * SR)
        if end > WIN:  # mowa urwana na końcu okna (negatywy)
            speech = speech[: max(1, len(speech) - (end - WIN))]
            end = WIN
        start = end - len(speech)
        if start < 0:
            speech = speech[-start:]
            start = 0
        win[start:end] = speech[: end - start]
    else:
        if len(speech) >= WIN:
            o = rng.randrange(0, len(speech) - WIN + 1)
            win[:] = speech[o:o + WIN]
        else:
            o = rng.randrange(0, WIN - len(speech) + 1)
            win[o:o + len(speech)] = speech
    r = rng.random()
    if r < 0.75 and bg:
        c = rng.choice(bg)
        o = rng.randrange(0, len(c) - WIN + 1)
        noise = c[o:o + WIN]
    elif r < 0.9:
        noise = car_noise(WIN)
    else:
        noise = np.zeros(WIN, np.float32)
    if np.abs(noise).max() > 0:
        snr = rng.uniform(-3, 20)
        ps = np.mean(win ** 2) + 1e-9
        pn = np.mean(noise ** 2) + 1e-9
        win = win + noise * np.sqrt(ps / (pn * 10 ** (snr / 10)))
    win += np_rng.standard_normal(WIN).astype(np.float32) * 10 ** rng.uniform(-4.5, -3)
    win = win / max(1e-6, np.abs(win).max()) * rng.uniform(0.05, 0.95)
    return (win * 32767).astype(np.int16)


def background_window(bg):
    if bg and rng.random() < 0.8:
        c = rng.choice(bg)
        o = rng.randrange(0, len(c) - WIN + 1)
        w = c[o:o + WIN]
    else:
        w = car_noise(WIN)
    w = w / max(1e-6, np.abs(w).max()) * rng.uniform(0.05, 0.95)
    return (w * 32767).astype(np.int16)


def features(feat, clips):
    x = np.stack(clips)
    e = feat.embed_clips(x, batch_size=256, ncpu=8)
    return e[:, -16:, :].astype(np.float16)


def main():
    voices = load_piper()
    print("głosy Piper:", [v[0] for v in voices], file=sys.stderr)
    bg = load_background()
    rirs = load_rirs()
    print("pogłosy:", len(rirs), file=sys.stderr)

    # ---------- wypowiedzi (zapamiętane w out/tts.pkl – głosy online są wolne) ----------
    import pickle
    cache = os.path.join(OUT, "tts.pkl")
    if os.path.exists(cache):
        with open(cache, "rb") as f:
            pos, neg = pickle.load(f)
        print("wypowiedzi z pamięci:", {k: len(v) for k, v in pos.items()}, len(neg), file=sys.stderr)
    else:
        pos, neg = synthesize(voices)
        with open(cache, "wb") as f:
            pickle.dump((pos, neg), f)
    # głos mls_6892 brzmi nieczytelnie – pomijany także w zapisanej syntezie
    pos = {k: v for k, v in pos.items() if "mls_6892" not in k}
    clone_pos, clone_neg = load_clones()
    windows_and_features(pos, neg, bg, rirs, clone_pos, clone_neg)


def load_clones():
    """Głosy sklonowane (gen_chatterbox.py), sprawdzone rozpoznawaniem mowy: hasło musi brzmieć jak hasło."""
    import json
    from vosk import KaldiRecognizer, Model, SetLogLevel
    SetLogLevel(-1)
    vdir = os.environ.get("VOSK_DIR", "")
    vm = Model(vdir) if vdir else None
    pos, neg, bad = {}, [], 0
    for f in sorted(glob.glob(os.path.join(OUT, "clones", "*.wav"))):
        a, _ = sf.read(f, dtype="float32")
        kind, rest = os.path.basename(f).split("_", 1)
        speaker = rest.rsplit("_", 1)[0]
        if kind == "neg":
            neg.append(trim(a))
            continue
        if vm is not None:
            r = KaldiRecognizer(vm, SR)
            r.AcceptWaveform((a * 32767).astype(np.int16).tobytes())
            text = json.loads(r.FinalResult())["text"]
            # dzieci Vosk rozpoznaje słabo – wystarczy „bmw” albo „okej/hej” na początku
            if "bmw" not in text and not text.startswith(("okej", "hej", "ok")):
                bad += 1
                continue
        pos.setdefault(speaker, []).append(trim(a))
    print("klony: mówców", len(pos), "haseł", sum(len(v) for v in pos.values()), "odrzuconych", bad, "pułapek", len(neg), file=sys.stderr)
    return pos, neg


def synthesize(voices):
    pos = {}  # nazwa głosu → lista nagrań hasła
    neg = []
    for name, v in voices:
        pos[name] = []
        for text in POS_TEXTS:
            for _ in range(25):
                a = piper_say(v, text, rng.uniform(0.75, 1.35), rng.uniform(0.3, 0.9), rng.uniform(0.4, 1.0))
                if a is not None:
                    pos[name].append(pitch(a, rng.uniform(0.86, 1.16)))
        for text in CONFUSE + SENTENCES:
            for _ in range(3):
                a = piper_say(v, text, rng.uniform(0.8, 1.3), rng.uniform(0.3, 0.9), rng.uniform(0.4, 1.0))
                if a is not None:
                    neg.append(pitch(a, rng.uniform(0.86, 1.16)))
        print(name, len(pos[name]), "haseł", file=sys.stderr)

    async def edge_all():
        for ev in ["pl-PL-MarekNeural", "pl-PL-ZofiaNeural"]:
            pos["edge-" + ev] = []
            for text in POS_TEXTS:
                for _ in range(8):
                    try:
                        a = await edge_say(text, ev, f"{rng.randint(-25, 30):+d}%", f"{rng.randint(-15, 15):+d}Hz")
                        if len(a) > SR // 4:
                            pos["edge-" + ev].append(a)
                    except Exception as e:
                        print("edge:", e, file=sys.stderr)
                        return
            for text in CONFUSE + SENTENCES[:25]:
                try:
                    a = await edge_say(text, ev, f"{rng.randint(-20, 25):+d}%", "+0Hz")
                    if len(a) > SR // 4:
                        neg.append(a)
                except Exception as e:
                    print("edge:", e, file=sys.stderr)
                    return
            print("edge", ev, len(pos["edge-" + ev]), "haseł", file=sys.stderr)
    asyncio.run(edge_all())

    pos["google"] = []
    try:
        for text in POS_TEXTS:
            a = google_say(text)
            for _ in range(15):
                pos["google"].append(pitch(a, rng.uniform(0.82, 1.2)))
        for text in CONFUSE:
            a = google_say(text)
            neg.append(pitch(a, rng.uniform(0.85, 1.15)))
        print("google", len(pos["google"]), "haseł", file=sys.stderr)
    except Exception as e:
        print("google:", e, file=sys.stderr)

    return pos, neg


def windows_and_features(pos, neg, bg, rirs, clone_pos, clone_neg):
    feat = AudioFeatures(ncpu=8)
    # HOLDOUT=1: dwa głosy tylko do sprawdzenia (ocena); domyślnie wszystkie głosy uczą model (wersja do radia)
    if os.environ.get("HOLDOUT") == "1":
        test_voices = {n for n in pos if "mc_speech" in n or "Zofia" in n}
    else:
        test_voices = set()
    train_pos, test_pos = [], []
    for n, clips in pos.items():
        for a in clips:
            for _ in range(6 if n not in test_voices else 2):
                # dodatkowa zmiana wysokości – więcej „mówców” z tych samych kilku głosów
                b = pitch(a, rng.uniform(0.84, 1.2))
                (test_pos if n in test_voices else train_pos).append(augment(b, bg, rirs, end_margin=rng.uniform(0.02, 0.35)))
    # klony: co siódmy mówca tylko do sprawdzenia (także dzieci) – uczciwa miara na nieznanych głosach
    clone_test = []
    import zlib
    for spk, clips in sorted(clone_pos.items()):
        held = zlib.crc32(spk.encode()) % 7 == 0
        for a in clips:
            for _ in range(2 if held else 8):
                b = pitch(a, rng.uniform(0.9, 1.12))
                (clone_test if held else train_pos).append(augment(b, bg, rirs, end_margin=rng.uniform(0.02, 0.35)))
    neg = neg + clone_neg
    if clone_test:
        test_pos = clone_test + test_pos
    if not test_pos:  # bez głosów odłożonych – próbka treningowych tylko do podglądu postępu
        test_pos = rng.sample(train_pos, 800)
    neg_w = []
    for a in neg:
        for _ in range(3):
            # mowa w dowolnym miejscu okna, także urwana na końcu
            neg_w.append(augment(a, bg, rirs, end_margin=rng.uniform(-0.6, 0.5) if rng.random() < 0.5 else None))
    for _ in range(6000):
        neg_w.append(background_window(bg))
    rng.shuffle(neg_w)
    print("okna: pozytywne", len(train_pos), "test", len(test_pos), "negatywne", len(neg_w), file=sys.stderr)
    np.save(os.path.join(OUT, "pos_train.npy"), features(feat, train_pos))
    np.save(os.path.join(OUT, "pos_test.npy"), features(feat, test_pos))
    np.save(os.path.join(OUT, "neg_pl.npy"), features(feat, neg_w))
    # kilka próbek do odsłuchu
    for i in range(6):
        sf.write(os.path.join(OUT, f"przyklad_pos_{i}.wav"), train_pos[i], SR)
        sf.write(os.path.join(OUT, f"przyklad_neg_{i}.wav"), neg_w[i], SR)
    print("GOTOWE", file=sys.stderr)


if __name__ == "__main__":
    main()
