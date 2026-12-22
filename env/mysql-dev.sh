#!/usr/bin/env bash
# Dev MySQL 8.0.28, user-local. Usage: mysql-dev.sh init|start|stop|status|cli [args]|root
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
LIB="$MYSQL_HOME/usr/lib/aarch64-linux-gnu"
export LD_LIBRARY_PATH="$LIB${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
VAR="$TANIO_HOME/var/mysql"; DATA="$VAR/data"; CNF="$VAR/my.cnf"; SOCK="$VAR/mysql.sock"; PID="$VAR/mysqld.pid"
ROOTPW_FILE="$VAR/root.password"
MYSQLD="$MYSQL_HOME/usr/sbin/mysqld"; MYSQL="$MYSQL_HOME/usr/bin/mysql"; MYSQLADMIN="$MYSQL_HOME/usr/bin/mysqladmin"

write_cnf() {
  mkdir -p "$VAR/files" "$VAR/binlog" && chmod 700 "$VAR/files" "$VAR/binlog"
  cat > "$CNF" <<CNF
[mysqld]
basedir=$MYSQL_HOME/usr
lc-messages-dir=$MYSQL_HOME/usr/share/mysql
datadir=$DATA
socket=$SOCK
pid-file=$PID
log-error=$VAR/mysqld.err
secure-file-priv=$VAR/files
bind-address=127.0.0.1
port=3306
mysqlx=OFF
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
default-time-zone='+00:00'
max_connections=300
innodb_buffer_pool_size=1G
# the same lock behaviour as production (docs/backend/database.md section 9, D110)
transaction-isolation=READ-COMMITTED
innodb_lock_wait_timeout=5
innodb_rollback_on_timeout=ON
innodb_print_all_deadlocks=ON
# binlog, to practise a restore to a point in time. Kept 3 days on dev (production: 14)
server-id=1
log-bin=$VAR/binlog/binlog
binlog_expire_logs_seconds=259200
slow_query_log=ON
slow_query_log_file=$VAR/slow.log
long_query_time=0.2
[client]
socket=$SOCK
CNF
}
running() { [ -f "$PID" ] && kill -0 "$(cat "$PID")" 2>/dev/null; }
rootpw() { cat "$ROOTPW_FILE"; }
# root auth args without ever prompting: password file if present, else empty password (right after init)
auth() { if [ -f "$ROOTPW_FILE" ]; then echo "-uroot -p$(rootpw)"; else echo "-uroot --skip-password"; fi; }

case "${1:-}" in
  init)
    [ -d "$DATA" ] && { echo "already initialized: $DATA"; exit 1; }
    write_cnf
    "$MYSQLD" --defaults-file="$CNF" --initialize-insecure
    "$0" start
    PW="$(head -c 18 /dev/urandom | base64 | tr -d '/+=')"
    "$MYSQL" --defaults-file="$CNF" -uroot --skip-password -e "ALTER USER 'root'@'localhost' IDENTIFIED BY '$PW';"
    (umask 077; echo "$PW" > "$ROOTPW_FILE")
    echo "initialized; root password in $ROOTPW_FILE" ;;
  start)
    running && { echo "already running"; exit 0; }
    write_cnf
    setsid nohup "$MYSQLD" --defaults-file="$CNF" </dev/null >/dev/null 2>&1 &
    for i in $(seq 1 60); do
      if [ -f "$PID" ] && ! running; then break; fi
      [ -S "$SOCK" ] && "$MYSQLADMIN" --defaults-file="$CNF" $(auth) ping >/dev/null 2>&1 && { echo "started (127.0.0.1:3306)"; exit 0; }
      sleep 1
    done
    echo "start failed, see $VAR/mysqld.err"; exit 1 ;;
  stop)
    running || { echo "not running"; exit 0; }
    "$MYSQLADMIN" --defaults-file="$CNF" $(auth) shutdown 2>/dev/null; echo "stopped" ;;
  status)
    running && echo "running (pid $(cat "$PID"))" || echo "stopped" ;;
  root)
    shift; exec "$MYSQL" --defaults-file="$CNF" $(auth) "$@" ;;
  cli)
    shift; exec "$MYSQL" --defaults-file="$CNF" "$@" ;;
  *) echo "usage: $0 init|start|stop|status|root [args]|cli [args]"; exit 2 ;;
esac
