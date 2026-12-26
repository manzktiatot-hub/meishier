#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
bash scripts/test-video.sh "$@"
. scripts/android-env.sh
D=.build/video
CP="$D/android-json.jar:$ANDROID_JAR:$D"
java -ea -cp "$CP" local.mei.MagazineFeedTest "$@"
java -ea -cp "$CP" local.mei.OldIssuesTest "$@"
if [ "${1:-}" = "--live" ] && [ "${2:-}" = "--sample" ]; then
  java -ea -cp "$CP" local.mei.FeedSampleTest
fi
