#!/usr/bin/env bash
set -euo pipefail
sdk=${SCREW_SDK:-${ANDROID_HOME:-/workspace/sdk}}
bt=$sdk/build-tools/35.0.0
jar=$sdk/platforms/android-35/android.jar
if [[ -f "$sdk/android-35/android.jar" ]]; then bt=$sdk/android-15; jar=$sdk/android-35/android.jar; fi
compiler=(javac)
if [[ ${SCREW_ECJ:-0} == 1 ]] || ! command -v javac >/dev/null; then compiler=(java -jar "$sdk/ecj.jar"); fi
out=$(mktemp -d)
mkdir -p "$out/classes" "$out/test" build
"${compiler[@]}" -source 8 -target 8 -encoding UTF-8 -d "$out/test" src/Engine.java src/Navigator.java tests/*.java
java -ea -cp "$out/test" auto.screw.Check
if [[ -n ${1:-} ]]; then java -ea -Djava.awt.headless=true -cp "$out/test" auto.screw.Replay "$1"; fi
if [[ -n ${SCREW_ACTION_REPLAY:-} ]]; then java -ea -Djava.awt.headless=true -cp "$out/test" auto.screw.ActionReplay "$SCREW_ACTION_REPLAY"; fi
"$bt/aapt2" compile --dir res -o "$out/res.zip"
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$out/app.apk" "$out/res.zip"
"${compiler[@]}" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar:$bt/core-lambda-stubs.jar" -d "$out/classes" src/*.java
"$bt/d8" --lib "$jar" --min-api 30 --output "$out" "$out"/classes/auto/screw/*.class
(cd "$out"; zip -q app.apk classes.dex)
"$bt/zipalign" -f 4 "$out/app.apk" build/unsigned.apk
key=${SIGN_KEY:-$out/test.p12}
if [[ -z ${SIGN_KEY:-} ]]; then
  export KEYPASS=$(openssl rand -hex 24)
  keytool -genkeypair -keystore "$key" -storepass:env KEYPASS -alias test -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Screw Auto Test'
fi
"$bt/apksigner" sign --ks "$key" --ks-pass env:KEYPASS --out build/ScrewAuto.apk build/unsigned.apk
"$bt/apksigner" verify --verbose --print-certs build/ScrewAuto.apk
"$bt/zipalign" -c 4 build/ScrewAuto.apk
"$bt/aapt" dump badging build/ScrewAuto.apk > "$out/info"
grep -F "launchable-activity: name='auto.screw.Main'" "$out/info"
