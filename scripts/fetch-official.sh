#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${MAGPIE_VERSION:-0.1.7217}"
SHA="${MAGPIE_SHA:-c109b4d8a99c11addc8867b7960e3adfa26906ecf2c345f79af7839747ce57a0}"
MIRROR="${MAGPIE_MIRROR:-}"
URL="${MIRROR}https://github.com/yetone/magpie-releases/releases/download/v${VERSION}/magpie-cli-android-arm64"
OUT="$ROOT/lib/arm64-v8a/libmagpie.so"

mkdir -p "$(dirname "$OUT")"
echo "Downloading Magpie v${VERSION} -> $OUT"
if ! curl -fL --retry 3 --connect-timeout 20 -o "$OUT" "$URL"; then
  echo "Download failed. You can set MAGPIE_MIRROR (for example https://gh-proxy.com/) and retry." >&2
  exit 1
fi
echo "${SHA}  ${OUT}" | sha256sum -c -
echo "Official binary ready."
