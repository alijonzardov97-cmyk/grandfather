#!/usr/bin/env bash
# Скачивает офлайн-голос (sherpa-onnx + русская модель Piper) в проект.
# Файлы большие, поэтому в git не хранятся; их скачивает CI (или вы вручную перед сборкой).
# Смена голоса: VOICE=ruslan|dmitri|denis|irina ./scripts/fetch_tts.sh
set -euo pipefail

VER="${SHERPA_VERSION:-v1.12.23}"
VOICE="${VOICE:-irina}"
MODEL="vits-piper-ru_RU-${VOICE}-medium-int8"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "== библиотека sherpa-onnx $VER (arm64-v8a)"
curl -fSL --retry 3 -o "$TMP/android.tar.bz2" \
  "https://github.com/k2-fsa/sherpa-onnx/releases/download/${VER}/sherpa-onnx-${VER}-android.tar.bz2"
mkdir "$TMP/android" && tar xjf "$TMP/android.tar.bz2" -C "$TMP/android"
SRC="$(find "$TMP/android" -type d -path '*jniLibs/arm64-v8a' | head -1)"
test -n "$SRC"
mkdir -p "$ROOT/app/src/main/jniLibs/arm64-v8a"
cp "$SRC"/*.so "$ROOT/app/src/main/jniLibs/arm64-v8a/"

echo "== модель $MODEL"
curl -fSL --retry 3 -o "$TMP/model.tar.bz2" \
  "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/${MODEL}.tar.bz2"
tar xjf "$TMP/model.tar.bz2" -C "$TMP"
OUT="$ROOT/app/src/main/assets/tts"
rm -rf "$OUT" && mkdir -p "$OUT"
cp "$TMP/$MODEL"/*.onnx "$OUT/model.onnx"
cp "$TMP/$MODEL/tokens.txt" "$OUT/tokens.txt"
cp -r "$TMP/$MODEL/espeak-ng-data" "$OUT/espeak-ng-data"
echo "$VER $MODEL" > "$OUT/version.txt"
ls -la "$ROOT/app/src/main/jniLibs/arm64-v8a" "$OUT"
