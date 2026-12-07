#!/bin/sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
OUT="${TMPDIR:-/tmp}/friends-punish-pattern-test"
rm -rf "$OUT" && mkdir -p "$OUT"
cd "$OUT"
javac -encoding UTF-8 -d "$OUT" \
  "$ROOT/src/client/java/net/favouritefriends/punish/ChatLinePatterns.java" \
  "$ROOT/audit/ChatLinePatternsSmoke.java"
java -cp "$OUT" ChatLinePatternsSmoke
