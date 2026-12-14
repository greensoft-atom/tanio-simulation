#!/usr/bin/env bash
# Dev database helper (hand-edited schema workflow, no migration tool — see docs/backend/database.md).
#   db.sh init                      create all schemas + one user per service (passwords in var/mysql/)
#   db.sh reset <service>           drop + recreate the schema from backend/<service>/db/schema.sql (+ seed.sql)
#   db.sh apply <service> <file>    apply one change script (backend/<service>/db/changes/*.sql)
#   db.sh sql <service>             open a mysql shell as that service's user
# Services: identity player ranking lobby
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
M="$TANIO_HOME/env/mysql-dev.sh"
schema_of() { case "$1" in identity) echo tanio_identity;; player) echo tanio_player;; ranking) echo tanio_ranking;; lobby) echo tanio_social;; *) echo "unknown service: $1" >&2; exit 2;; esac; }
pw_file() { echo "$TANIO_HOME/var/mysql/$1.password"; }
SERVICES="identity player ranking lobby"

case "${1:-}" in
  init)
    for s in $SERVICES; do
      db=$(schema_of "$s"); f=$(pw_file "$s")
      [ -f "$f" ] || (umask 077; head -c 18 /dev/urandom | base64 | tr -d '/+=' > "$f")
      "$M" root -e "CREATE DATABASE IF NOT EXISTS $db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
        CREATE USER IF NOT EXISTS '$db'@'localhost' IDENTIFIED BY '$(cat "$f")';
        CREATE USER IF NOT EXISTS '$db'@'127.0.0.1' IDENTIFIED BY '$(cat "$f")';
        GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES, CREATE TEMPORARY TABLES, LOCK TABLES ON $db.* TO '$db'@'localhost';
        GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES, CREATE TEMPORARY TABLES, LOCK TABLES ON $db.* TO '$db'@'127.0.0.1';" 2>/dev/null
      echo "schema $db, user $db, password in $f"
    done ;;
  reset)
    s="$2"; db=$(schema_of "$s"); d="$TANIO_HOME/backend/$s-service/db"
    [ -f "$d/schema.sql" ] || { echo "missing $d/schema.sql"; exit 1; }
    "$M" root -e "DROP DATABASE IF EXISTS $db; CREATE DATABASE $db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;" 2>/dev/null
    "$M" root "$db" < "$d/schema.sql" 2>/dev/null
    [ -f "$d/seed.sql" ] && "$M" root "$db" < "$d/seed.sql" 2>/dev/null
    echo "reset $db from $d" ;;
  apply)
    db=$(schema_of "$2"); "$M" root "$db" < "$3" 2>/dev/null; echo "applied $3 to $db" ;;
  sql)
    db=$(schema_of "$2"); exec "$M" cli -u"$db" -p"$(cat "$(pw_file "$2")")" "$db" ;;
  *) sed -n '2,8p' "$0"; exit 2 ;;
esac
