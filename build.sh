#!/usr/bin/env bash
# 万能リモコンJP ビルドスクリプト（Gradle不使用: aapt2 + javac + d8 + zipalign + apksigner）
#
# 必要な環境変数（未設定の場合は既定値を使う）:
#   JAVA_HOME           JDK 17+ の場所
#   ANDROID_BUILD_TOOLS Android SDK build-tools の場所（aapt2/d8/zipalign/apksigner があるディレクトリ）
#   ANDROID_JAR         android.jar のパス（既定: tools/android-35/android.jar）
#   KEYSTORE            署名キーストアのパス（既定: ./irremotejp-release.keystore）
#   KEYSTORE_PASS       キーストア／鍵のパスワード（署名時に必須。リポジトリには書かないこと）
#   OUT                 出力APKのパス（既定: dist/IrRemoteJP-v0.1.0.apk）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
ANDROID_JAR="${ANDROID_JAR:-$ROOT/tools/android-35/android.jar}"
SRC="$ROOT/app/src/main"
BUILD="$ROOT/build"
OUT="${OUT:-$ROOT/dist/IrRemoteJP-v0.1.0.apk}"
KEYSTORE="${KEYSTORE:-$ROOT/irremotejp-release.keystore}"
KEY_ALIAS="${KEY_ALIAS:-irremotejp}"

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
if [ -n "${ANDROID_BUILD_TOOLS:-}" ]; then
  export PATH="$ANDROID_BUILD_TOOLS:$PATH"
fi

for cmd in aapt2 javac d8 zipalign apksigner keytool zip; do
  command -v "$cmd" >/dev/null 2>&1 || {
    echo "エラー: $cmd が見つかりません。JAVA_HOME / ANDROID_BUILD_TOOLS を設定してください。" >&2
    exit 1
  }
done
[ -f "$ANDROID_JAR" ] || {
  echo "エラー: android.jar が見つかりません: $ANDROID_JAR" >&2
  echo "Android SDK の platforms/android-35/android.jar を用意し、ANDROID_JAR で指定してください。" >&2
  exit 1
}
: "${KEYSTORE_PASS:?エラー: KEYSTORE_PASS（キーストアのパスワード）を環境変数で指定してください}"

rm -rf "$BUILD"
mkdir -p "$BUILD/compiled-res" "$BUILD/classes" "$BUILD/dex" "$(dirname "$OUT")"

echo "== リソースをコンパイル =="
find "$SRC/res" -type f | while read -r f; do
  aapt2 compile "$f" -o "$BUILD/compiled-res/"
done

echo "== リソースをリンク =="
aapt2 link \
  -o "$BUILD/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$SRC/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  --version-code 1 \
  --version-name 0.1.0 \
  "$BUILD"/compiled-res/*.flat

echo "== Javaをコンパイル =="
find "$SRC/java" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath "$ANDROID_JAR" \
  -d "$BUILD/classes" \
  @"$BUILD/sources.txt"

echo "== dex化 =="
d8 --min-api 26 --lib "$ANDROID_JAR" --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "== APKにdexを追加 =="
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
cd "$BUILD/dex" && zip -q "$BUILD/unsigned.apk" classes.dex && cd "$ROOT"

echo "== zipalign =="
zipalign -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
  echo "== 署名キーを新規作成 =="
  keytool -genkeypair -keystore "$KEYSTORE" -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEYSTORE_PASS" -keypass "$KEYSTORE_PASS" \
    -dname "CN=IrRemoteJP, O=IrRemoteJP, C=JP"
fi

echo "== 署名 =="
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEYSTORE_PASS" \
  --out "$OUT" "$BUILD/aligned.apk"

echo "== 検証 =="
apksigner verify --verbose "$OUT"
zipalign -c -p 4 "$OUT" && echo "zipalign: OK"
ls -lh "$OUT"
