#!/bin/bash
# usage: audit/run.sh <части> [лог]
# Нужны: JDK в /var/tmp/jdk25, собранный мод (build/libs), /tmp/client-runtime-cp.txt (задача printClientCp),
# загрузчик и Mixin той версии, что у игрока, в /var/tmp/alt (fabric-loader-0.19.3.jar, sponge-mixin-0.17.3.jar).
set -e
HERE=$(cd "$(dirname "$0")" && pwd); PROJ=$(dirname "$HERE"); ROOT=$(dirname "$PROJ")
PARTS=${1:-buttons}; LOG=${2:-/tmp/audit-run.log}
JAVA=/var/tmp/jdk25/bin; P=/var/tmp/prod
JAR=$(ls -t "$PROJ"/build/libs/friends-punish-*-26.3.jar | grep -v sources | head -1)
CP=/tmp/client-runtime-cp.txt
BASE=$(grep -v "^$PROJ/build/" $CP | grep . | paste -sd:)
rm -rf $P/classes && mkdir -p $P/classes $P/mods $P/run
$JAVA/javac -nowarn -encoding UTF-8 -cp "$BASE:$JAR" -d $P/classes "$HERE"/src/audit/*.java 2>&1 | grep -v "^Note:\|Unsafe\|^ *\^\|^import sun\|warnings\?$" || true
cp "$HERE/mod/fabric.mod.json" $P/classes/
rm -f $P/mods/*.jar
cp "$JAR" "$ROOT/fabric-api-0.167.0+26.3.jar" "$ROOT/owo-lib-0.13.1+26.3.jar" $P/mods/
$JAVA/jar cf $P/mods/zz-audit.jar -C $P/classes .
LIBS=$(grep -v "fabric-loader-\|/asm-\|sponge-mixin\|mixinextras\|dev-launch-injector\|fabric-log4j-util\|net.fabricmc.fabric-api\|fabric-api-0.167\|owo-lib\|minecraft-clientOnly\|minecraft-common\|$PROJ" $CP | grep . | paste -sd:)
ASM=$(grep "/asm-" $CP | paste -sd:)
rm -rf $P/run/config $P/run/logs $P/run/.mixin.out; ln -sfn $P/mods $P/run/mods
cd $P/run
$JAVA/java -Xmx700m -XX:+UseSerialGC -Daudit.suite=$PARTS ${AUDIT_JVM:-} \
  -cp "/var/tmp/alt/fabric-loader-0.19.3.jar:/var/tmp/alt/sponge-mixin-0.17.3.jar:$ASM:$LIBS:/var/tmp/gradle-home/caches/fabric-loom/26.3/minecraft-client.jar" \
  net.fabricmc.loader.impl.launch.knot.KnotClient --gameDir $P/run --version 26.3 --accessToken 0 --username Tester > $LOG 2>&1 || true
grep -h "PASS\|FAIL\|CRASHED\|SUITE\|^\[.*STDOUT\]: [A-Z][0-9а-я]*:" $LOG | grep -v "\[CHAT\]" | sed 's/^.*\[STDOUT\]: //'
