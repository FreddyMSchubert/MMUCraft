#!/bin/sh
set -eu
cp -a /image/prepared/. /data/
# The old Paper jar and voice plugin persist in the mounted data directory.
# Neither is compatible with the 26.4 waiting room.
rm -f /data/paper-26.3-140.jar /data/plugins/voicechat-bukkit-2.6.24.jar
paper_jar=$(find /image/prepared -maxdepth 1 -type f -name 'paper-*.jar' -print -quit)
[ -n "$paper_jar" ] || { echo 'Prepared Paper jar is missing' >&2; exit 1; }
export PAPER_CUSTOM_JAR="/data/${paper_jar##*/}"
rm -f /data/waiting-room.ready
exec /start "$@"
