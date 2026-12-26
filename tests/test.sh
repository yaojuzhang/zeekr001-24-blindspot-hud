#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac -encoding UTF-8 -d "$tmp" src/Policy.java src/TurnLogic.java tests/Tests.java
java -ea -cp "$tmp" com.zeekrview.parked.Tests
grep -q 'android:stopWithTask="false"' AndroidManifest.xml || { echo "FAIL: DisplayService must have stopWithTask=false" >&2; exit 1; }
if [[ -f tests/harness.py ]];then
    python3 tests/harness.py "$tmp"
fi
