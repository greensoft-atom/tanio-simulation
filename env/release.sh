#!/usr/bin/env bash
# Make the release file backend/dist/tanio-<version>.tar.gz (docs/backend/operations.md §1): build everything with the tests,
# then pack the JARs, bin/tanio, the systemd units, the nginx files and the database files with SHA256SUMS. In Eclipse: "release
# build", then "4 release file".
#   env/release.sh <version>              for example 1.0.3
#   env/release.sh <version> --no-build   pack the JARs that are in backend/dist now
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
VERSION=${1:?usage: env/release.sh <version> [--no-build]}
[ -z "$(git -C "$TANIO_HOME" status --porcelain)" ] || echo "NOTE: there are changes that aren't committed. They are in the release."
if [ "${2:-}" != --no-build ]; then
  "$TANIO_HOME/env/build-all.sh" -T 3 -q
fi
B="$TANIO_HOME/backend"
mvn -B -q -f "$B/pom.xml" -pl tanio-common test-compile
cd "$B/tanio-common"
java -cp "$B/tanio-common/target/test-classes" io.tanio.common.dev.DevTool release "$VERSION"
