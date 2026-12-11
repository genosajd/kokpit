# Trening modelu hasła „ok / okej / hej BMW” (openWakeWord) na cechach z gen_data.py.
# Negatywy: 2000 h ACAV100M (mowa, muzyka, hałas z YouTube) + polskie zdania i tło z gen_data.py.
# Ocena: fałszywe wywołania na godzinę na ~11 h nagrań bez hasła (validation_set_features)
# i trafienia na głosach, których model nie widział. Wynik: out/ok_bmw.onnx
# Uruchomienie: ~/venvs/oww/bin/python train.py [kroki]
import os
import sys

import numpy as np
import torch
from torch import nn

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, "data")
OUT = os.path.join(HERE, "out")
STEPS = int(sys.argv[1]) if len(sys.argv) > 1 else 40000
ACAV_RAM = 1_200_000  # okien ACAV w pamięci (~3,7 GB)
WIDTH = int(sys.argv[2]) if len(sys.argv) > 2 else 128
MAX_NEG = float(sys.argv[3]) if len(sys.argv) > 3 else 1000
torch.manual_seed(1)
rng = np.random.default_rng(1)
torch.set_num_threads(8)


class Net(nn.Module):
    """Ta sama budowa co modele openWakeWord: (1, 16, 96) → prawdopodobieństwo hasła."""

    def __init__(self, width=64):
        super().__init__()
        self.f = nn.Sequential(
            nn.Flatten(), nn.Linear(16 * 96, width), nn.LayerNorm(width), nn.ReLU(),
            nn.Linear(width, width), nn.LayerNorm(width), nn.ReLU(),
            nn.Linear(width, 1), nn.Sigmoid(),
        )

    def forward(self, x):
        return self.f(x)


def windows(feat, step=1):
    """Ciągłe cechy (N, 96) → okna (M, 16, 96)."""
    idx = np.arange(0, len(feat) - 16, step)
    return np.stack([feat[i:i + 16] for i in idx]).astype(np.float32)


def false_per_hour(model, val, thr):
    """Wywołania (z przerwą 2 s jak w Kokpicie) na godzinę ciągłego nagrania bez hasła."""
    scores = predict(model, val)
    hits, last = 0, -100
    for i, s in enumerate(scores):
        if s >= thr and i - last > 25:  # 25 klatek × 80 ms = 2 s
            hits += 1
            last = i
    hours = len(scores) * 0.08 / 3600
    return hits / hours


def predict(model, x, bs=4096):
    out = []
    with torch.no_grad():
        for i in range(0, len(x), bs):
            out.append(model(torch.from_numpy(np.asarray(x[i:i + bs], np.float32))).squeeze(1).numpy())
    return np.concatenate(out) if out else np.zeros(0)


def main():
    pos = np.load(os.path.join(OUT, "pos_train.npy")).astype(np.float32)
    pos_test = np.load(os.path.join(OUT, "pos_test.npy")).astype(np.float32)
    neg_pl = np.load(os.path.join(OUT, "neg_pl.npy")).astype(np.float32)
    acav_all = np.load(os.path.join(DATA, "openwakeword_features_ACAV100M_2000_hrs_16bit.npy"), mmap_mode="r")
    # losowy wycinek do pamięci (czytanie losowych okien z 17 GB na dysku było wąskim gardłem)
    start = int(rng.integers(0, len(acav_all) - ACAV_RAM))
    acav = np.array(acav_all[start:start + ACAV_RAM])
    print("ACAV w pamięci:", acav.shape, flush=True)
    val = windows(np.load(os.path.join(DATA, "validation_set_features.npy")))
    print(f"pozytywne {len(pos)}, test {len(pos_test)}, negatywne PL {len(neg_pl)}, ACAV {len(acav)}, walidacja {len(val)} okien")

    model = Net(WIDTH)
    opt = torch.optim.Adam(model.parameters(), lr=1e-3)
    bce = nn.BCELoss(reduction="none")
    for step in range(1, STEPS + 1):
        p = pos[rng.integers(0, len(pos), 128)]
        n1 = neg_pl[rng.integers(0, len(neg_pl), 128)]
        # losowe okna z ACAV – posortowane indeksy szybciej czytają się z dysku
        n2 = acav[rng.integers(0, len(acav), 1024)].astype(np.float32)
        x = torch.from_numpy(np.concatenate([p, n1, n2]))
        y = torch.cat([torch.ones(len(p)), torch.zeros(len(n1) + len(n2))])
        # waga negatywów rośnie w trakcie treningu: najpierw uczy się hasła, potem nie mylić się
        # jak w openWakeWord: waga negatywów rośnie wykładniczo do MAX_NEG (fałszywe wywołania są dużo gorsze niż pominięte)
        wneg = MAX_NEG ** min(1.0, step / (STEPS * 0.7))
        w = torch.cat([torch.ones(len(p)), torch.full((len(n1) + len(n2),), wneg)])
        out = model(x).squeeze(1)
        loss = (bce(out, y) * w).mean()
        opt.zero_grad()
        loss.backward()
        opt.step()
        if step == int(STEPS * 0.8):
            for g in opt.param_groups:
                g["lr"] = 2e-4
        if step % 10000 == 0 or step == STEPS:
            model.eval()
            rec = predict(model, pos_test)
            line = [f"krok {step}: strata {loss.item():.4f}"]
            for thr in (0.3, 0.5, 0.7, 0.9):
                line.append(f"próg {thr}: trafienia {np.mean(rec >= thr) * 100:.0f}% fałszywe {false_per_hour(model, val, thr):.2f}/h")
            print(" | ".join(line), flush=True)
            model.train()

    model.eval()
    torch.save(model.state_dict(), os.path.join(OUT, "ok_bmw.pt"))
    torch.onnx.export(model, torch.zeros(1, 16, 96), os.path.join(OUT, "ok_bmw.onnx"),
                      input_names=["input"], output_names=["score"], opset_version=13, dynamo=False)
    # szczegółowa tabela progów do wyboru czułości w Kokpicie
    rec = predict(model, pos_test)
    for thr in np.arange(0.1, 1.0, 0.1):
        print(f"próg {thr:.1f}: trafienia {np.mean(rec >= thr) * 100:.1f}%, fałszywe {false_per_hour(model, val, thr):.2f}/h")
    print("ZAPISANO out/ok_bmw.onnx")


if __name__ == "__main__":
    main()
