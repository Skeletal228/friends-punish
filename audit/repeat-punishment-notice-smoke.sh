#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
python3 - "$ROOT/src/client/java/net/favouritefriends/punish/PunishmentSafety.java" <<'PY'
from pathlib import Path
import sys

source = Path(sys.argv[1]).read_text(encoding="utf-8")
checks = {
    "exact notice text": 'Мод спас вас от повторного наказания. Для подтверждения выдачи нажмите повторно' in source,
    "requested cyan color": 'TextColor.fromRgb(0x00FFF8)' in source,
    "notice added to chat": 'ChatBridge.addMessage(notice);' in source,
    "notice limited to repeat-guard branch": 'if (recentOther) {\n            Component notice' in source,
}
for name, passed in checks.items():
    print(("PASS " if passed else "FAIL ") + name)
if not all(checks.values()):
    raise SystemExit(1)
PY
