#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
python3 - "$ROOT" <<'PY'
from pathlib import Path
import sys
root = Path(sys.argv[1])
config = (root / 'src/main/java/net/favouritefriends/punish/PunishConfig.java').read_text(encoding='utf-8')
editor = (root / 'src/client/java/net/favouritefriends/punish/PunishEditScreen.java').read_text(encoding='utf-8')
model = (root / 'src/client/java/net/favouritefriends/punish/PunishOwoConfigModel.java').read_text(encoding='utf-8')
client = (root / 'src/client/java/net/favouritefriends/punish/PunishClient.java').read_text(encoding='utf-8')
chat = (root / 'src/client/java/net/favouritefriends/punish/mixin/ChatComponentMixin.java').read_text(encoding='utf-8')
checks = {
    'columns default is 4': 'public int rulesPerColumn = 4;' in config,
    'editor page default is 4': 'public int overlayPage = 4;' in config,
    'four rules per editor page': 'public int rulesPerPage = 4;' in config,
    'right-click punishment disabled': 'public boolean rmbOnPlayer = false;' in config,
    'chat punishment buttons enabled': 'public boolean viaChat = true;' in config,
    'focus freeze default enabled': 'public boolean freezeChatOnFocus = true;' in config,
    'ChatPatches default disabled': 'public boolean chatPatches = false;' in config,
    'spam filter default disabled': 'public boolean spamFilter = false;' in config,
    'color abuse default disabled': 'public boolean colorAbuse = false;' in config,
    'time calculator default disabled': 'public boolean timeCalc = false;' in config,
    'extra buttons default enabled': 'public boolean extraButtons = true;' in config,
    'rule answer default disabled': 'public boolean rulesAnswers = false;' in config,
    'violation sound default disabled': 'public boolean alertSound = false;' in config,
    'HUD coordinates default disabled': 'public boolean hudCoords = false;' in config,
    'watch list default disabled': 'public boolean watchEnabled = false;' in config,
    'watch chat alert default disabled': 'public boolean watchChat = false;' in config,
    'clan HUD default disabled': 'public boolean hudClanTag = false;' in config,
    'masked profanity detector default enabled': 'public boolean maskedDetect = true;' in config,
    'nickname color toggle default disabled': 'public boolean chatColorNick = false;' in config,
    'nickname color default is #0DFF00': 'public String chatColorNickHex = "#0DFF00";' in config,
    'time color toggle default disabled': 'public boolean chatColorTime = false;' in config,
    'time color default is #AAAAAA': 'public String chatColorTimeHex = "#AAAAAA";' in config,
    'ping and TPS HUD default enabled': 'public boolean hudPingTps = true;' in config,
    'suspect buttons default enabled': 'public boolean suspectButtons = true;' in config,
    'auto-example default disabled': 'public boolean autoSolveExamples = false;' in config,
    'one-time old-config migration': 'migrateRequestedDefaults(c)' in config and 'c.data >= DATA - 1' in config,
    'counter toggle in editor': 'Счётчик одинаковых сообщений' in editor and 'chatStackerEnabled(v)' in editor,
    'counter config is saved immediately': 'PunishClient.OWO_CONFIG.save()' in editor,
    'counter still controlled by ChatCompact setting': 'chatStackerEnabled = true' in model and 'ChatCompact.enabled()' in chat,
    'column count control is bound to rulesPerColumn': 'plusMinus(\"Правил в столбце: \" + c.rulesPerColumn' in editor,
    'page control uses editorPage': 'plusMinus(\"Страница: \" + editorPage' in editor,
    'auto-example option in editor': 'Авто пример (Chat Game)' in editor,
    'auto-example is connected to incoming messages': 'AutoExampleSolver.observe' in client,
}
for name, passed in checks.items():
    print(('PASS ' if passed else 'FAIL ') + name)
if not all(checks.values()):
    raise SystemExit(1)
PY
(
  cd "$TMP"
  javac -encoding UTF-8 -sourcepath '' -d "$TMP" \
    "$ROOT/audit/defaults-stubs/net/minecraft/client/Minecraft.java" \
    "$ROOT/audit/defaults-stubs/net/favouritefriends/punish/PunishConfig.java" \
    "$ROOT/audit/defaults-stubs/net/favouritefriends/punish/PunishClient.java" \
    "$ROOT/src/client/java/net/favouritefriends/punish/AutoExampleSolver.java" \
    "$ROOT/audit/AutoExampleSolverSmoke.java"
  java -cp "$TMP" AutoExampleSolverSmoke
)
TMP_CONFIG="$(mktemp -d)"
trap 'rm -rf "$TMP" "$TMP_CONFIG"' EXIT
(
  cd "$TMP_CONFIG"
  javac -encoding UTF-8 -sourcepath '' -d "$TMP_CONFIG" \
    "$ROOT/audit/defaults-stubs/com/google/gson/Gson.java" \
    "$ROOT/audit/defaults-stubs/com/google/gson/GsonBuilder.java" \
    "$ROOT/src/main/java/net/favouritefriends/punish/PunishAction.java" \
    "$ROOT/src/main/java/net/favouritefriends/punish/PunishRule.java" \
    "$ROOT/src/main/java/net/favouritefriends/punish/PunishConfig.java" \
    "$ROOT/audit/PunishConfigDefaultsSmoke.java"
  java -cp "$TMP_CONFIG" net.favouritefriends.punish.PunishConfigDefaultsSmoke
)
TMP_OWO="$(mktemp -d)"
trap 'rm -rf "$TMP" "$TMP_CONFIG" "$TMP_OWO"' EXIT
(
  cd "$TMP_OWO"
  javac -encoding UTF-8 -sourcepath '' -d "$TMP_OWO" \
    "$ROOT/audit/defaults-stubs/io/wispforest/owo/config/annotation/Config.java" \
    "$ROOT/audit/defaults-stubs/io/wispforest/owo/config/annotation/SectionHeader.java" \
    "$ROOT/audit/defaults-stubs/io/wispforest/owo/config/annotation/ExcludeFromScreen.java" \
    "$ROOT/src/client/java/net/favouritefriends/punish/PunishOwoConfigModel.java"
  echo "PASS owo-config model syntax (including ExcludeFromScreen)"
)
