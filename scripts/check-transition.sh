#!/bin/bash
# macOS diagnostic for an existing Android screen recording. No device access.
set -eu
base=$(cd "$(dirname "$0")/.." && pwd)
bin="$base/.build/check-transition"
mkdir -p "$base/.build"
if [ ! -x "$bin" ] || [ "$base/scripts/CheckTransition.swift" -nt "$bin" ]; then
  swiftc -parse-as-library -O "$base/scripts/CheckTransition.swift" -o "$bin"
fi
exec "$bin" "$@"
