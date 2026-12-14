#!/usr/bin/env bash
# Build every backend project OFFLINE, in dependency order. Each project can also be built alone:
#   . env/env.sh && cd backend/<project> && mvn install
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
B="$TANIO_HOME/backend"
ORDER="tanio-parent tanio-platform tanio-protocol tanio-gamedata identity-service player-service ranking-service lobby-service game-server loadtest"
for p in $ORDER; do
  if [ -f "$B/$p/pom.xml" ]; then echo "== $p"; mvn -B -f "$B/$p/pom.xml" ${GOALS:-clean install}; fi
done
echo "build-all: OK"
