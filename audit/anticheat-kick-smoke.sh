#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
javac -encoding UTF-8 -sourcepath '' -d "$TMP" \
  "$ROOT/src/client/java/net/favouritefriends/punish/PunishmentBroadcastParser.java" \
  "$ROOT/audit/AntiCheatKickSmoke.java"
java -cp "$TMP" net.favouritefriends.punish.AntiCheatKickSmoke
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root=Path(sys.argv[1])
chat=(root/'src/client/java/net/favouritefriends/punish/PunishChat.java').read_text(encoding='utf-8')
safety=(root/'src/client/java/net/favouritefriends/punish/PunishmentSafety.java').read_text(encoding='utf-8')
model=(root/'src/client/java/net/favouritefriends/punish/PunishOwoConfigModel.java').read_text(encoding='utf-8')
checks={
  'anti-cheat messages are routed to broadcast parser':'PunishmentBroadcastParser.antiCheatKickTarget(s) != null' in chat,
  'victim-only action opens target, not AntiCheat':'if ("victimOnly".equals(flag))' in chat and 'return tagOnly(victimOnly, original);' in chat,
  'severe punishment confirmation removed':'misclickProtectionEnabled' not in safety and 'isSevere(' not in safety and 'Суровое наказание' not in safety,
  'repeat-punishment guard still active':'wasRecentlyPunishedByOther(nick, now)' in safety and 'Мод спас вас от повторного наказания.' in safety,
  'repeat-guard configuration retained':'repeatPunishmentGuardEnabled' in model,
  'old misclick option removed from config model':'misclickConfirmMillis' not in model and 'protectedDonorPrefixes' not in model,
}
for name, ok in checks.items(): print(('PASS ' if ok else 'FAIL ')+name)
if not all(checks.values()): raise SystemExit(1)
PY
