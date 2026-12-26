#!/usr/bin/env bash
# Splits gemma-4-E2B-it.litertlm into the two asset packs (a pack can be 1.5 GB at most; the model is 2.5 GB).
# Usage: scripts/split-e2b-model.sh /path/to/gemma-4-E2B-it.litertlm
set -euo pipefail
src="${1:?path to gemma-4-E2B-it.litertlm}"
root="$(cd "$(dirname "$0")/.." && pwd)"
name="gemma-4-E2B-it.litertlm"
size=$(stat -c %s "$src")
[ "$size" -eq 2481831936 ] || { echo "Unexpected size $size, expected 2481831936" >&2; exit 1; }
head -c 1300000000 "$src" > "$root/model_e2b_1/src/main/assets/$name.part1"
tail -c +1300000001 "$src" > "$root/model_e2b_2/src/main/assets/$name.part2"
ls -l "$root"/model_e2b_*/src/main/assets/
