#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
javac -encoding UTF-8 -sourcepath '' -d "$TMP" \
  "$ROOT/src/client/java/net/favouritefriends/punish/RightClickGate.java" \
  "$ROOT/audit/RightClickGateSmoke.java"
java -cp "$TMP" net.favouritefriends.punish.RightClickGateSmoke
