#!/usr/bin/env bash
# Checks a jpackage app image: the launcher exists, and the bundled runtime runs a full headless
# generation against a benchmark page, including the Java compile gate and the smoke run.
# Usage: packaging/smoke-test.sh <app-image-dir> <url>
set -euo pipefail
IMG="${1:?app image dir}"
URL="${2:?benchmark url}"
OUT="$(mktemp -d)"

case "$(uname -s)" in
  Linux*)  LAUNCHER="$IMG/POMForge/bin/POMForge"; CLI="$IMG/POMForge/bin/pomforge-cli" ;;
  Darwin*) LAUNCHER="$IMG/POMForge.app/Contents/MacOS/POMForge"; CLI="$IMG/POMForge.app/Contents/MacOS/pomforge-cli" ;;
  *)       LAUNCHER="$IMG/POMForge/POMForge.exe"; CLI="$IMG/POMForge/pomforge-cli.exe" ;;
esac

test -f "$LAUNCHER" || { echo "Launcher missing: $LAUNCHER"; exit 1; }
echo "Desktop launcher found: $LAUNCHER"
test -f "$CLI" || { echo "CLI launcher missing: $CLI"; exit 1; }
"$CLI" --url "$URL" --lang java --out "$OUT" | tee "$OUT/log.txt"
grep -q "GATE Compile: PASSED" "$OUT/log.txt"
grep -q "GATE Smoke run: PASSED" "$OUT/log.txt"
test -f "$OUT/LoginPage.java"
echo "Packaged app smoke test passed"
