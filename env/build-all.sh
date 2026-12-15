#!/usr/bin/env bash
# Build all backend projects OFFLINE. The fat JARs land in backend/dist. Same result as "release build" in Eclipse.
#   env/build-all.sh                     everything, with tests
#   env/build-all.sh -pl player-service -am     one service and the projects it needs
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
mvn -B -f "$TANIO_HOME/backend/pom.xml" clean package "$@"
ls -l "$TANIO_HOME/backend/dist"
