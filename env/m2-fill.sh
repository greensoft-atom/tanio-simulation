#!/usr/bin/env bash
# ONLINE: download every dependency/plugin into the project-local repository (.m2repo),
# then prove that an OFFLINE build works. Run once, and again whenever env/maven/warmup/pom.xml changes.
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
unset MAVEN_ARGS
ONLINE="-B -s $TANIO_HOME/env/maven/settings-online.xml -Dmaven.repo.local=$TANIO_M2_REPO"
OFFLINE="-B -o -s $TANIO_HOME/env/maven/settings.xml -Dmaven.repo.local=$TANIO_M2_REPO"
W="$TANIO_HOME/env/maven/warmup"

echo "== online: parent + warmup"
mvn $ONLINE -f "$TANIO_HOME/backend/tanio-parent/pom.xml" install
mvn $ONLINE -f "$W/pom.xml" clean install dependency:resolve-plugins
mvn $ONLINE -f "$W/pom.xml" help:effective-pom -Doutput=/dev/null >/dev/null

echo "== offline verification"
mvn $OFFLINE -f "$TANIO_HOME/backend/tanio-parent/pom.xml" install
mvn $OFFLINE -f "$W/pom.xml" clean install
rm -rf "$W/target"
echo "OK: .m2repo is complete for an offline build ($(du -sh "$TANIO_M2_REPO" | cut -f1))"
