#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
cd "$TMP"
javac -encoding UTF-8 -sourcepath '' -d "$TMP" "$ROOT/audit/Round2FeaturesSmoke.java"
java -cp "$TMP" Round2FeaturesSmoke
