#!/bin/bash
# Optional --live checks the public listings and selected detail pages.
set -eu
cd "$(dirname "$0")/.."
. scripts/android-env.sh
D=.build/video
mkdir -p "$D"
if ! test -s "$D/android-json.jar"; then
  curl -fLsS --max-time 25 https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar -o "$D/android-json.jar"
fi
echo "dfb7bae2f404cfe0b72b4d23944698cb716b7665171812a0a4d0f5926c0fac79  $D/android-json.jar" | shasum -a 256 -c -
CP="$D/android-json.jar:$ANDROID_JAR:$D"
javac -encoding UTF-8 --release 8 -cp "$CP" -d "$D" src/*.java scripts/*Test.java
java -ea -cp "$CP" local.mei.PhotoArchiveTest
java -ea -cp "$CP" local.mei.UpgradeTest
java -ea -cp "$CP" local.mei.LiveFeedTest
java -ea -cp "$CP" local.mei.ContentMixTest
java -ea -cp "$CP" local.mei.PortraitSourceTest
java -ea -cp "$CP" local.mei.VideoFeedTest "$@"
