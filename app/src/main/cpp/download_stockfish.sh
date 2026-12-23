#!/usr/bin/env bash
# Pinned download of the official Stockfish source used by the JNI library.
# Stockfish is GPLv3; see app/src/main/cpp/stockfish/Copying.txt.
#
# Usage: ./download_stockfish.sh
set -euo pipefail

TAG="sf_17.1"
DIR="$(cd "$(dirname "$0")" && pwd)"
DEST="$DIR/stockfish"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

git clone --depth 1 --branch "$TAG" https://github.com/official-stockfish/Stockfish.git "$TMP/sf"

rm -rf "$DEST"
mkdir -p "$DEST"
cp -r "$TMP/sf/src/"* "$DEST/"
cp "$TMP/sf/Copying.txt" "$DEST/Copying.txt"
cp "$TMP/sf/AUTHORS" "$DEST/AUTHORS"

# Only change: rename main() to stockfish_main() so the engine can run in a native thread.
python3 - "$DEST/main.cpp" << 'PY'
import sys
path = sys.argv[1]
t = open(path).read()
old = "int main(int argc, char* argv[]) {"
new = ("namespace Stockfish { int stockfish_main(int argc, char* argv[]); }\n\n"
       "int Stockfish::stockfish_main(int argc, char* argv[]) {")
assert old in t, "main() signature not found"
open(path, "w").write(t.replace(old, new, 1))
PY

echo "Stockfish $TAG sources copied to $DEST"
