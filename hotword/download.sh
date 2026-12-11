#!/bin/bash
# Dane do treningu hasła (openWakeWord): przykłady negatywne (cechy z 2000 h ACAV100M), zbiór walidacyjny,
# polskie głosy Piper, pogłosy pomieszczeń. Wszystko do data/ (poza git).
set -e
cd "$(dirname "$0")/data"
HF=https://huggingface.co/datasets/davidscripka/openwakeword_features/resolve/main
[ -s validation_set_features.npy ] || curl -sL -o validation_set_features.npy $HF/validation_set_features.npy
[ -s openwakeword_features_ACAV100M_2000_hrs_16bit.npy ] || curl -sL -o openwakeword_features_ACAV100M_2000_hrs_16bit.npy $HF/openwakeword_features_ACAV100M_2000_hrs_16bit.npy
V=https://huggingface.co/rhasspy/piper-voices/resolve/main/pl/pl_PL
for v in darkman/medium gosia/medium mc_speech/medium mls_6892/low; do
  n=pl_PL-$(echo $v | tr / -)
  [ -s voices/$n.onnx ] || { curl -sL -o voices/$n.onnx $V/$v/$n.onnx; curl -sL -o voices/$n.onnx.json $V/$v/$n.onnx.json; }
done
echo GOTOWE
