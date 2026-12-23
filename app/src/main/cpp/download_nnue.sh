#!/usr/bin/env bash
# Pinned download of the NNUE networks named in stockfish/evaluate.h.
# They are bundled in app/src/main/assets/nnue/ so the app works offline.
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
ASSETS="$DIR/../assets/nnue"
mkdir -p "$ASSETS"
for f in nn-1c0000000000.nnue nn-37f18f62d772.nnue; do
  curl -fL --retry 3 -o "$ASSETS/$f" "https://tests.stockfishchess.org/api/nn/$f"
done
echo "NNUE nets downloaded to $ASSETS"
