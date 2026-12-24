#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${MAGPIE_VERSION:-0.1.7433}"
SHA="${MAGPIE_SHA:-6fb2c67352294d8694270201f4db5c8f4151149085741668d95edbd19be9af82}"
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
