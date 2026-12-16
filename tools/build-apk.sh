#!/usr/bin/env bash
# Build debug APK without Gradle/AGP: aapt2 + javac + d8 + zipalign + apksigner
# Mirror of tools/build-apk.ps1 for Linux/macOS (CI runners).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
BT="$SDK/build-tools/34.0.0"
if [ ! -x "$BT/aapt2" ]; then BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)"; fi
AJ="$SDK/platforms/android-34/android.jar"
if [ ! -f "$AJ" ]; then AJ="$(ls -d "$SDK"/platforms/android-* 2>/dev/null | sort -V | tail -1)/android.jar"; fi
APP="$ROOT/android/app/src/main"
WORK="$ROOT/build/android"
OUT="$ROOT/android/Tgu-Shangmao-1.83.0-debug.apk"
ZXING="$ROOT/android/libs/zxing-core-3.5.3.jar"

rm -rf "$WORK"
mkdir -p "$WORK/flat" "$WORK/gen" "$WORK/classes" "$WORK/dex"

echo "[1/7] aapt2 compile"
"$BT/aapt2" compile --dir "$APP/res" -o "$WORK/res.zip"
unzip -q -o "$WORK/res.zip" -d "$WORK/flat"
FLATS=()
while IFS= read -r f; do FLATS+=("$f"); done < <(find "$WORK/flat" -name '*.flat')

echo "[2/7] aapt2 link (${#FLATS[@]} flat files)"
sed 's#<manifest #<manifest package="cn.tgu.schedule.Yxin" #' "$APP/AndroidManifest.xml" > "$WORK/AndroidManifest.xml"
"$BT/aapt2" link -o "$WORK/base.apk" -I "$AJ" --manifest "$WORK/AndroidManifest.xml" \
  --java "$WORK/gen" --min-sdk-version 23 --target-sdk-version 34 \
  --version-code 179 --version-name "1.83.0" --auto-add-overlay "${FLATS[@]}"

echo "[3/7] javac"
mapfile -t SRCS < <(find "$APP/java" -name '*.java'; find "$WORK/gen" -name '*.java')
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$AJ" \
  -classpath "$AJ:$ZXING" -d "$WORK/classes" "${SRCS[@]}"

echo "[4/7] d8"
(cd "$WORK/classes" && jar cf "$WORK/classes.jar" .)
"$BT/d8" --lib "$AJ" --min-api 23 --output "$WORK/dex" "$WORK/classes.jar" "$ZXING"

echo "[5/7] add assets + classes.dex"
cp "$WORK/base.apk" "$WORK/app.apk"
(cd "$APP" && zip -q -r "$WORK/app.apk" assets)
(cd "$WORK/dex" && zip -q "$WORK/app.apk" classes.dex)

echo "[6/7] zipalign"
"$BT/zipalign" -f 4 "$WORK/app.apk" "$WORK/aligned.apk"

echo "[7/7] sign"
KS="$ROOT/android/signing/tgu-debug.jks"
mkdir -p "$(dirname "$KS")"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android \
    -alias tgu -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Tgu Debug, O=Tgu, C=CN" >/dev/null 2>&1
fi
rm -f "$OUT"
"$BT/apksigner" sign --ks "$KS" --ks-key-alias tgu --ks-pass pass:android \
  --key-pass pass:android --out "$OUT" "$WORK/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT" | head -n 4
ls -lh "$OUT"
