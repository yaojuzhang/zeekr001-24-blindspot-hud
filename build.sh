#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
KEY="${KEY:-keys/platform.pk8}"
CERT="${CERT:-keys/platform.x509.pem}"
[[ -f "$KEY" && -f "$CERT" ]] || { echo "Signing key/cert missing. Pass KEY=/path/to/key.pk8 CERT=/path/to/cert.x509.pem" >&2; exit 1; }
: "${ANDROID_HOME:?Android SDK root is required}"
BT="${BT:-$ANDROID_HOME/build-tools/34.0.0}"
JAR="$ANDROID_HOME/platforms/android-34/android.jar"
export PATH="$BT:$PATH"
OUT="${OUT:-../artifacts}"
mkdir -p "$OUT"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/classes" "$tmp/dex"
aapt2 compile --dir res -o "$tmp/res.zip"
aapt2 link -I "$JAR" --manifest AndroidManifest.xml "$tmp/res.zip" -o "$tmp/main.apk"
javac -encoding UTF-8 -source 17 -target 17 -XDstringConcat=inline -cp "$JAR" -d "$tmp/classes" src/*.java
jar cf "$tmp/app.jar" -C "$tmp/classes" .
d8 --min-api 28 --lib "$JAR" --output "$tmp/dex" "$tmp/app.jar"
zip -qj "$tmp/main.apk" "$tmp/dex/classes.dex"
zipalign -f 4 "$tmp/main.apk" "$tmp/aligned.apk"
apk="$OUT/zeekr001-24-hud-v3.10.11.apk"
apksigner sign --key "$KEY" --cert "$CERT" --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out "$apk" "$tmp/aligned.apk"
apksigner verify --verbose --print-certs "$apk"
zipalign -c 4 "$apk"
aapt dump badging "$apk" | head -16 || true
shasum -a 256 "$apk"
