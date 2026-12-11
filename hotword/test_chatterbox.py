# Próba klonowania głosu (Chatterbox, MIT) na kilku próbkach z data/refs – czy mówi hasło po polsku.
import glob, time, sys, pickle
import numpy as np, soundfile as sf, torch
from scipy.signal import resample_poly
torch.set_num_threads(6)
from chatterbox.mtl_tts import ChatterboxMultilingualTTS
from chatterbox.vc import ChatterboxVC
D = sys.argv[1]
refs = sorted(glob.glob('data/refs/dziecko_*.wav'))[:2] + sorted(glob.glob('data/refs/kobieta_*.wav'))[:1] + sorted(glob.glob('data/refs/mowa_*.wav'))[:1]
t0 = time.time(); tts = ChatterboxMultilingualTTS.from_pretrained('cpu'); print('tts load', int(time.time() - t0), flush=True)
for r in refs:
    for t in ["Okej, be em wu.", "Hej, be em wu."]:
        t0 = time.time(); w = tts.generate(t, language_id='pl', audio_prompt_path=r, temperature=0.7)
        a = resample_poly(w.squeeze().numpy(), 16000, tts.sr).astype(np.float32)
        sf.write(D + 'tts_' + r.split('/')[-1][:-4] + '_' + t[:3] + '.wav', a / abs(a).max() * 0.9, 16000)
        print('tts', r.split('/')[-1], t, f'{len(a)/16000:.2f}s', f'{time.time()-t0:.1f}s', flush=True)
t0 = time.time(); vc = ChatterboxVC.from_pretrained('cpu'); print('vc load', int(time.time() - t0), flush=True)
pos, _ = pickle.load(open('out/tts.pkl', 'rb'))
sf.write(D + 'src.wav', pos['pl_PL-darkman-medium'][0], 16000)
for r in refs:
    t0 = time.time(); w = vc.generate(D + 'src.wav', target_voice_path=r)
    a = resample_poly(w.squeeze().numpy(), 16000, vc.sr).astype(np.float32)
    sf.write(D + 'vc_' + r.split('/')[-1], a / abs(a).max() * 0.9, 16000)
    print('vc', r.split('/')[-1], f'{time.time()-t0:.1f}s', flush=True)
