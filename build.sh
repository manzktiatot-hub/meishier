#!/bin/bash
set -eu
cd "$(dirname "$0")"
. scripts/android-env.sh
umask 077
mkdir -p .build .sign outputs
if ! test -e .sign/key.p12; then
 openssl rand -hex 24 > .sign/password
 keytool -genkeypair -storetype PKCS12 -keystore .sign/key.p12 -storepass:file .sign/password -alias mei -keyalg RSA -keysize 3072 -validity 9999 -dname CN=Meishier
fi
rm -rf .build/classes
mkdir .build/classes
aapt2 compile --dir res -o .build/res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o .build/app.apk .build/res.zip
javac -encoding UTF-8 --release 8 -cp "$ANDROID_JAR" -d .build/classes src/*.java
d8 --min-api 26 --lib "$ANDROID_JAR" --output .build .build/classes/local/mei/*.class
zip -qj .build/app.apk .build/classes.dex
zipalign -f 4 .build/app.apk .build/aligned.apk
apksigner sign --v4-signing-enabled false --ks .sign/key.p12 --ks-pass file:.sign/password --out outputs/没事儿.apk .build/aligned.apk
apksigner verify outputs/没事儿.apk
aapt dump permissions outputs/没事儿.apk
