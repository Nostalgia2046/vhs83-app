#!/usr/bin/env bash
# Fabrique vhs83.apk. Utilisé par GitHub (voir .github/workflows/apk.yml).
# Clé de signature : variables CLE (fichier .jks) et CLE_PASSE.
set -euo pipefail
cd "$(dirname "$0")"
VERSION="${VERSION:-1.0}"; CODE="${CODE:-1}"
if [ -n "${ANDROID_HOME:-}" ]; then
  BT="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"; export PATH="$BT:$PATH"
  JAR="${JAR:-$ANDROID_HOME/platforms/android-34/android.jar}"
fi
rm -rf out && mkdir -p out/gen out/classes out/dex
aapt2 compile --dir app/res -o out/res.zip
aapt2 link -I "$JAR" --manifest app/AndroidManifest.xml -A app/assets --java out/gen \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "$CODE" --version-name "$VERSION" \
  -o out/base.apk out/res.zip
javac -nowarn -encoding UTF-8 --release 8 -cp "$JAR" -d out/classes $(find app/java out/gen -name '*.java')
if command -v d8 >/dev/null; then
  d8 --release --min-api 26 --lib "$JAR" --output out/dex $(find out/classes -name '*.class')
else
  dalvik-exchange --dex --min-sdk-version=26 --output=out/dex/classes.dex out/classes
fi
(cd out/dex && zip -q -X ../base.apk classes.dex)
zipalign -f -p 4 out/base.apk out/aligne.apk
apksigner sign --ks "$CLE" --ks-pass env:CLE_PASSE --out vhs83.apk out/aligne.apk
apksigner verify --min-sdk-version 26 vhs83.apk
echo "vhs83.apk est prêt (version $VERSION)"
