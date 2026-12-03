#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p plugins/ValkyriaWorlds
exec 9>plugins/ValkyriaWorlds/server-operation.lock
flock -n 9 || { echo "Server or world operation already running"; exit 1; }
test ! -e plugins/ValkyriaWorlds/season-request.properties || { echo "Run offline helper season-restore first"; exit 1; }
test ! -e plugins/ValkyriaWorlds/restore.properties || { echo "Resolve world restore journal first"; exit 1; }
test ! -e plugins/ValkyriaWorlds/reset-request.txt || { echo "Resolve reset request first"; exit 1; }
exec java -jar "${PAPER_JAR:-paper.jar}" nogui
