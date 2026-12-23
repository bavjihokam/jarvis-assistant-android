#!/usr/bin/env bash
set -e
ASSETS="app/src/main/assets"
TMP="${TMPDIR:-/tmp}/jarvis_models"
mkdir -p "$ASSETS" "$TMP"

echo "Downloading Three.js..."
curl -fsSL https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js -o "$ASSETS/three.min.js"

echo "Downloading Vosk English model (vosk-model-small-en-us-0.15)..."
curl -fsSL https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip -o "$TMP/en.zip"
rm -rf "$TMP/en" "$ASSETS/model-en-us"
unzip -q "$TMP/en.zip" -d "$TMP/en"
mv "$TMP/en/vosk-model-small-en-us-0.15" "$ASSETS/model-en-us"

echo "Downloading Kaldi Speaker Verification model (vosk-model-spk-0.4)..."
curl -fsSL https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip -o "$TMP/spk.zip"
rm -rf "$TMP/spk" "$ASSETS/model-spk"
unzip -q "$TMP/spk.zip" -d "$TMP/spk"
mv "$TMP/spk/vosk-model-spk-0.4" "$ASSETS/model-spk"

rm -rf "$TMP"
echo "Done! Models ready in $ASSETS"
