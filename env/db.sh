#!/usr/bin/env bash
# Dev databases on this server (hand-edited schema, no migration tool: docs/backend/database.md §3).
#   db.sh setup                     once: create the MySQL user tanio_dev, backend/local and the login keys
#   db.sh reset <service|all>       delete the database and create it again from schema.sql + seed.sql
#   db.sh apply <service> <file>    run one file of backend/<service>-service/db/changes, keeps the data
#   db.sh check <service|all>       compare the dev database with schema.sql, list change files that weren't applied
#   db.sh check <service> <dump>    the same for another database, for example production (docs/backend/database.md §3.2)
#   db.sh sql <service>             open a mysql shell
# Services: identity player ranking lobby. The work is done by DevTool.java, the same tool as in Eclipse on Windows.
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
M="$TANIO_HOME/env/mysql-dev.sh"; B="$TANIO_HOME/backend"; LOCAL="$B/local/tanio.properties"
schema_of() { case "$1" in identity) echo tanio_identity;; player) echo tanio_player;; ranking) echo tanio_ranking;; lobby) echo tanio_social;; *) echo "unknown service: $1" >&2; exit 2;; esac; }
prop() { sed -n "s/^$1=//p" "$LOCAL"; }
tool() {
  mvn -B -q -f "$B/pom.xml" -pl tanio-common -am test-compile
  java -cp "$B/tanio-common/target/test-classes:$(ls "$TANIO_M2_REPO"/com/mysql/mysql-connector-j/*/*.jar)" io.tanio.common.dev.DevTool "$@"
}

case "${1:-}" in
  setup)
    if [ ! -f "$LOCAL" ]; then
      PW="$(head -c 18 /dev/urandom | base64 | tr -d '/+=')"
      for h in localhost 127.0.0.1; do
        "$M" root -e "CREATE USER IF NOT EXISTS 'tanio_dev'@'$h'; ALTER USER 'tanio_dev'@'$h' IDENTIFIED BY '$PW';
          GRANT ALL ON \`tanio\\_%\`.* TO 'tanio_dev'@'$h';" 2>&1 | grep -v 'Using a password' || true
      done
      mkdir -p "$B/local"
      (umask 077; printf '# Settings of this dev server (made by env/db.sh setup). This folder is never in Git.\ntanio.db.host=127.0.0.1:3306\ntanio.db.user=tanio_dev\ntanio.db.password=%s\ntanio.swagger=true\n' "$PW" > "$LOCAL")
    fi
    tool setup ;;
  reset) tool db-reset "${2:?service or all}" ;;
  apply) tool db-apply "${2:?service}" "${3:?file}" ;;
  check) tool db-check "${@:2}" ;;
  sql)
    db=$(schema_of "${2:?service}")
    MYSQL_PWD="$(prop tanio.db.password)" exec "$M" cli --protocol=TCP -h 127.0.0.1 -u"$(prop tanio.db.user)" "$db" ;;
  *) sed -n '2,9p' "$0"; exit 2 ;;
esac
