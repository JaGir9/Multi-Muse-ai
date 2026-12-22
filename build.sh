#!/usr/bin/env bash
# Multi Muse — build manual tanpa Gradle:
#   aapt2 -> javac -> d8 -> zipalign -> apksigner
#
# Prasyarat:
#   - JDK 17+ (JAVA_HOME, atau java/keytool/jar di PATH)
#   - Android SDK: platforms;android-35 dan build-tools;35.0.0
#     (ANDROID_HOME / ANDROID_SDK_ROOT, atau ~/Android/Sdk)
#   - curl atau wget (hanya untuk mengunduh dependensi saat pertama build)
#
# Dependensi tunggal: AndroidX WebKit 1.12.1 untuk profil WebView
# terisolasi per slot. Berkas binernya TIDAK disimpan di repo: skrip ini
# mengunduh AAR resmi dari Google Maven, memverifikasi SHA-256-nya, lalu
# mengekstrak classes.jar ke libs/ (lisensi Apache 2.0 ada di
# libs/androidx-webkit-LICENSE.txt).
#
# Pemakaian:
#   ./build.sh [path-output.apk]     # bawaan: ./Multi-Muse.apk
#
# Tanda tangan: debug.keystore lokal di root proyek. Bila belum ada,
# skrip membuatnya; build berikutnya memakai keystore yang sama sehingga
# APK baru bisa mengupdate instalasi lama tanpa uninstall. Keystore ini
# tidak boleh dibagikan/di-commit (lihat .gitignore).
set -euo pipefail
cd "$(dirname "$0")"

VERSION_CODE=11
VERSION_NAME=2.9
WEBKIT_VERSION=1.12.1
WEBKIT_AAR_URL="https://dl.google.com/dl/android/maven2/androidx/webkit/webkit/${WEBKIT_VERSION}/webkit-${WEBKIT_VERSION}.aar"
WEBKIT_AAR_SHA256="18a0a51ad129e0c8563f031d46c8a7e61169f56ae84e562a0d75686941262111"
WEBKIT_JAR="libs/androidx-webkit-${WEBKIT_VERSION}-classes.jar"

# --- Toolchain -------------------------------------------------------------
if [ -z "${JAVA_HOME:-}" ] && [ -x "$HOME/workspace/.tools/jdk/bin/javac" ]; then
  JAVA_HOME="$HOME/workspace/.tools/jdk"
fi
if [ -n "${JAVA_HOME:-}" ]; then
  JAVAC="$JAVA_HOME/bin/javac"; KEYTOOL="$JAVA_HOME/bin/keytool"; JAR="$JAVA_HOME/bin/jar"
  export PATH="$JAVA_HOME/bin:$PATH"  # d8/apksigner memanggil java dari PATH
else
  JAVAC="$(command -v javac)"; KEYTOOL="$(command -v keytool)"; JAR="$(command -v jar)"
fi

ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$ANDROID_HOME" ] && [ -d "$HOME/workspace/.tools/android-sdk" ]; then
  ANDROID_HOME="$HOME/workspace/.tools/android-sdk"
fi
if [ -z "$ANDROID_HOME" ] && [ -d "$HOME/Android/Sdk" ]; then
  ANDROID_HOME="$HOME/Android/Sdk"
fi
if [ -z "$ANDROID_HOME" ]; then
  echo "Android SDK tidak ditemukan. Set ANDROID_HOME ke folder SDK Anda." >&2
  exit 1
fi
BT="$ANDROID_HOME/build-tools/35.0.0"
ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$ANDROID_JAR"; do
  [ -e "$f" ] || { echo "Tidak ditemukan: $f" >&2; exit 1; }
done

OUT="${1:-$PWD/Multi-Muse.apk}"
BUILD=build
rm -rf "$BUILD"
mkdir -p "$BUILD/compiled" "$BUILD/classes" "$BUILD/dex" "$(dirname "$OUT")" libs

# --- Dependensi AndroidX WebKit (unduh + verifikasi checksum) --------------
if [ ! -f "$WEBKIT_JAR" ]; then
  echo "== unduh AndroidX WebKit $WEBKIT_VERSION dari Google Maven =="
  AAR="$BUILD/webkit-${WEBKIT_VERSION}.aar"
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "$AAR" "$WEBKIT_AAR_URL"
  elif command -v wget >/dev/null 2>&1; then
    wget -q -O "$AAR" "$WEBKIT_AAR_URL"
  else
    echo "Butuh curl atau wget untuk mengunduh dependensi." >&2
    exit 1
  fi
  echo "== verifikasi SHA-256 AAR =="
  if command -v sha256sum >/dev/null 2>&1; then
    echo "$WEBKIT_AAR_SHA256  $AAR" | sha256sum -c -
  else
    echo "$WEBKIT_AAR_SHA256  $AAR" | shasum -a 256 -c -
  fi
  (cd "$BUILD" && "$JAR" xf "webkit-${WEBKIT_VERSION}.aar" classes.jar)
  cp "$BUILD/classes.jar" "$WEBKIT_JAR"
fi

echo "== aapt2 compile resources =="
"$BT/aapt2" compile --dir res -o "$BUILD/compiled/resources.zip"

echo "== aapt2 link =="
"$BT/aapt2" link -o "$BUILD/app-unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 24 --target-sdk-version 35 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  "$BUILD/compiled/resources.zip"

echo "== javac =="
find src -name '*.java' > "$BUILD/sources.txt"
"$JAVAC" -encoding UTF-8 -source 17 -target 17 \
  -classpath "$ANDROID_JAR:$WEBKIT_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "== d8 =="
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class') "$WEBKIT_JAR"

echo "== masukkan classes.dex ke APK =="
cp "$BUILD/app-unsigned.apk" "$BUILD/app-with-dex.apk"
"$JAR" uf "$BUILD/app-with-dex.apk" -C "$BUILD/dex" classes.dex

echo "== zipalign =="
"$BT/zipalign" -f -p 4 "$BUILD/app-with-dex.apk" "$BUILD/app-aligned.apk"

echo "== keystore debug lokal =="
KS=debug.keystore
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Multi Muse,C=ID" >/dev/null 2>&1
  echo "debug.keystore baru dibuat (lokal, jangan dibagikan/di-commit)."
fi

echo "== apksigner sign (debug) =="
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" "$BUILD/app-aligned.apk"

echo "== verifikasi =="
"$BT/apksigner" verify --verbose "$OUT" > "$BUILD/verify.txt"
head -5 "$BUILD/verify.txt"
"$BT/aapt2" dump badging "$OUT" > "$BUILD/badging.txt"
head -8 "$BUILD/badging.txt"
ls -lh "$OUT"
if command -v sha256sum >/dev/null 2>&1; then sha256sum "$OUT"; else shasum -a 256 "$OUT"; fi
echo "Selesai: $OUT"
