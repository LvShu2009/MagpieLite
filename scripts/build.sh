#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="${1:-full}"
ANDROID_JAR="${ANDROID_JAR:-${ANDROID_SDK_ROOT:-/root/android-sdk}/platforms/android-34/android.jar}"
D8_JAR="${D8_JAR:-${ANDROID_SDK_ROOT:-/root/android-sdk}/build-tools/34.0.0/lib/d8.jar}"

if [[ "$MODE" != "full" && "$MODE" != "slim" ]]; then
  echo "Usage: $0 [full|slim]" >&2
  exit 2
fi
: "${MAGPIE_KEYSTORE:?Set MAGPIE_KEYSTORE to your signing keystore}"
: "${MAGPIE_KS_PASS:?Set MAGPIE_KS_PASS to keystore password}"
: "${MAGPIE_KEY_PASS:?Set MAGPIE_KEY_PASS to key password}"

cd "$ROOT"
BUILD="$ROOT/build"
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dexout" "$ROOT/dist"

aapt package -f -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -J "$BUILD/gen" -F "$BUILD/app_unsigned.apk"
javac -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" $(find src "$BUILD/gen" -name '*.java')
python3 scripts/strip_methodparams.py "$BUILD/classes"
java -cp "$D8_JAR" com.android.tools.r8.D8 --lib "$ANDROID_JAR" --min-api 26 \
  --output "$BUILD/dexout" $(find "$BUILD/classes" -name '*.class')

cp "$BUILD/app_unsigned.apk" "$BUILD/app_with_dex.apk"
(cd "$BUILD/dexout" && zip -q -u ../app_with_dex.apk classes.dex)

if [[ "$MODE" == "full" ]]; then
  if [[ ! -f lib/arm64-v8a/libmagpie.so ]]; then
    echo "Missing lib/arm64-v8a/libmagpie.so; run scripts/fetch-official.sh first." >&2
    exit 1
  fi
  zip -q -u "$BUILD/app_with_dex.apk" lib/arm64-v8a/libmagpie.so
  OUT="$ROOT/dist/MagpieLite.apk"
else
  OUT="$ROOT/dist/MagpieLite-slim.apk"
fi

zipalign -f 4 "$BUILD/app_with_dex.apk" "$BUILD/app_aligned.apk"
apksigner sign --ks "$MAGPIE_KEYSTORE" --ks-pass "pass:$MAGPIE_KS_PASS" \
  --key-pass "pass:$MAGPIE_KEY_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT" "$BUILD/app_aligned.apk"
echo "Built: $OUT"
