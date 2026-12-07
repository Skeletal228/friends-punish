#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
moderation = (root / 'src/client/java/net/favouritefriends/punish/ChatModerationFeatures.java').read_text(encoding='utf-8')
model = (root / 'src/client/java/net/favouritefriends/punish/PunishOwoConfigModel.java').read_text(encoding='utf-8')
ru = (root / 'src/client/resources/assets/friends_punish/lang/ru_ru.json').read_text(encoding='utf-8')
checks = {
    'caps detection remains available': 'boolean caps = antiCapsEnabled() && isCaps(raw);' in moderation,
    'caps still records a violation': 'if (caps) recordViolation(actor, "капс");' in moderation,
    'caps recolor has been removed': 'if (caps) out = recolor' not in moderation,
    'legacy cap colour is hidden from the GUI': '@ExcludeFromScreen\n    public String antiCapsColor' in model,
    'GUI label no longer promises yellow highlighting': 'Учитывать капс при анализе нарушений (без изменения цвета текста)' in ru,
}
for label, passed in checks.items():
    print(('PASS ' if passed else 'FAIL ') + label)
if not all(checks.values()):
    raise SystemExit(1)
PY
