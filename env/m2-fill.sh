#!/usr/bin/env bash
# ONLINE: download every dependency/plugin into the project-local repository (.m2repo),
# then prove that an OFFLINE build works. Run once, and again whenever env/maven/warmup/pom.xml changes.
# Both Maven versions are used: 3.9.9 (this server) and 3.6.3 (inside Eclipse 2020-06). They need slightly different files.
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
unset MAVEN_ARGS
ONLINE="-B -q -s $TANIO_HOME/env/maven/settings-online.xml -Dmaven.repo.local=$TANIO_M2_REPO"
OFFLINE="-B -q -o -s $TANIO_HOME/env/maven/settings.xml -Dmaven.repo.local=$TANIO_M2_REPO"
W="$TANIO_HOME/env/maven/warmup/pom.xml"; B="$TANIO_HOME/backend/pom.xml"

for v in 3.9.9 3.6.3; do
  MVN="$TANIO_HOME/tools/apache-maven-$v/bin/mvn"
  echo "== online, Maven $v"
  "$MVN" $ONLINE -f "$W" clean install dependency:resolve-plugins
  "$MVN" $ONLINE -f "$B" clean package
done
for v in 3.9.9 3.6.3; do
  MVN="$TANIO_HOME/tools/apache-maven-$v/bin/mvn"
  echo "== offline check, Maven $v"
  "$MVN" $OFFLINE -f "$W" clean install
  "$MVN" $OFFLINE -f "$B" clean package
done
rm -rf "$TANIO_HOME/env/maven/warmup/target" "$TANIO_M2_REPO/io/tanio"
echo "OK: .m2repo is complete for an offline build ($(du -sh "$TANIO_M2_REPO" | cut -f1))"
