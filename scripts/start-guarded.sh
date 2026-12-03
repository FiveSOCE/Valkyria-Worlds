#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
exec java -jar plugins/ValkyriaWorlds_1.21.11-26.3.jar . launch "${PAPER_JAR:-paper.jar}" nogui
