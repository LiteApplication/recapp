#!/usr/bin/env bash
# Puts the files of EmbeddingGemma into the model_embeddinggemma asset pack (they are not committed, see the Gemma terms of use).
# Usage: scripts/add-embedding-model.sh /path/to/embeddinggemma-300M_seq512_mixed-precision.tflite /path/to/sentencepiece.model
set -euo pipefail
model="${1:?path to embeddinggemma-300M_seq512_mixed-precision.tflite}"
tokenizer="${2:?path to sentencepiece.model}"
root="$(cd "$(dirname "$0")/.." && pwd)"
[ "$(stat -c %s "$model")" -eq 179132472 ] || { echo "Unexpected size of the model, expected 179132472" >&2; exit 1; }
[ "$(stat -c %s "$tokenizer")" -eq 4683319 ] || { echo "Unexpected size of the tokenizer, expected 4683319" >&2; exit 1; }
cp "$model" "$root/model_embeddinggemma/src/main/assets/embeddinggemma-300M_seq512_mixed-precision.tflite"
cp "$tokenizer" "$root/model_embeddinggemma/src/main/assets/sentencepiece.model"
ls -l "$root"/model_embeddinggemma/src/main/assets/
