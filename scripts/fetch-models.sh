#!/usr/bin/env bash
# Downloads the models of the Play asset packs (they are not committed) and puts them in place, for CI.
# Usage: scripts/fetch-models.sh <work directory>
set -euo pipefail
work="${1:?usage: fetch-models.sh <work directory>}"
root="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$work"

# The same revision as E2B in ModelDownloader.kt
e2b="https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b"
host="https://gh-share.liteapp.fr"
model="embeddinggemma-300M_seq512_mixed-precision.tflite"

fetch() { curl --fail --location --retry 3 --silent --show-error -o "$2" "$1"; }

fetch "$e2b/gemma-4-E2B-it.litertlm" "$work/gemma-4-E2B-it.litertlm"
fetch "$host/$model.part00" "$work/$model.part00"
fetch "$host/$model.part01" "$work/$model.part01"
fetch "$host/sentencepiece.model" "$work/sentencepiece.model"
cat "$work/$model.part00" "$work/$model.part01" > "$work/$model"
rm "$work/$model".part0*

(cd "$work" && sha256sum --check) <<SUMS
3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415  gemma-4-E2B-it.litertlm
ad09e81557203cb0e177abf9bf8727dfe138a7d394aa0f70f0b2ed16432e121a  $model
d6daa52d93d7aad10e8388bd526c4e501d914b47177398d1d9621f1fe48438c7  sentencepiece.model
SUMS

"$root/scripts/split-e2b-model.sh" "$work/gemma-4-E2B-it.litertlm"
"$root/scripts/add-embedding-model.sh" "$work/$model" "$work/sentencepiece.model"
rm -r "$work"
