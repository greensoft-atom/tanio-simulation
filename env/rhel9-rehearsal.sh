#!/usr/bin/env bash
# The RHEL 9 rehearsal in Docker (build-and-offline.md §6, D194), on the dev server only (D10). Three containers on the network
# tanio-rh: the app host (RHEL 9 with systemd, env/rhel9/Dockerfile), the MySQL host and a second MySQL to restore into.
#   env/rhel9-rehearsal.sh up                 the image, the network and the three containers; the MySQL users of operations.md §3
#   env/rhel9-rehearsal.sh install <release> [<release of the hand-copied nginx files>]
#                                             operations.md §3 on the app host (env/rhel9/app-host-install.sh) with that release
#   env/rhel9-rehearsal.sh new-target         a new, empty MySQL to restore into (operations.md §8 refuses one with data)
#   env/rhel9-rehearsal.sh shell              a root shell on the app host
#   env/rhel9-rehearsal.sh down               removes the containers, their data and the network; the images stay
#   env/rhel9-rehearsal.sh save               the images as files in tools/docker/, for a dev server without the internet
# The release files are in var/rhel9/releases (env/release.sh makes them); the app host sees them in /root/rehearsal/releases.
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
D="sudo docker"
V="$TANIO_HOME/var/rhel9"
SECRETS="$V/secrets"
UBI=registry.access.redhat.com/ubi9/ubi-init:latest
MYSQL_IMAGE=mysql:8.0.28-oracle
APP_IMAGE=tanio-rhel9-app:1
APP_IP=172.31.250.10
JDK="$TANIO_HOME/tools/_downloads/OpenJDK8U-jdk_aarch64_linux_hotspot_8u292b10.tar.gz"
NGINX="$TANIO_HOME/tools/_downloads/nginx-1.18.0.tar.gz"

secret() { # name: a password made once
  [ -f "$SECRETS/$1.password" ] || { install -d -m 0700 "$SECRETS"; (umask 077; openssl rand -hex 16 > "$SECRETS/$1.password"); }
  cat "$SECRETS/$1.password"
}
root_env() { # the file for docker run --env-file: the root password never shows in a command line (sudo logs them)
  [ -f "$SECRETS/root.env" ] || (umask 077; echo "MYSQL_ROOT_PASSWORD=$(secret root)" > "$SECRETS/root.env")
  echo "$SECRETS/root.env"
}
# The SQL commands read the password inside the container, from the variable that docker run set
sql() { # container, then the SQL on stdin, as root
  $D exec -i "$1" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --protocol=socket'
}
wait_mysql() { # over TCP: the image's first server, which only sets up the data folder, has no network
  local i
  for i in $(seq 1 90); do
    $D exec "$1" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -h127.0.0.1 --protocol=tcp -e "SELECT 1"' >/dev/null 2>&1 \
      && return 0
    sleep 2
  done
  echo "$1 didn't start" >&2; exit 1
}
exists() { $D container inspect "$1" >/dev/null 2>&1; }

up() {
  if ! $D image inspect "$APP_IMAGE" >/dev/null 2>&1; then
    local b="$V/build"
    mkdir -p "$b"
    cp "$TANIO_HOME/env/rhel9/Dockerfile" "$TANIO_HOME/env/rhel9/nginx.service" "$NGINX" "$b/"
    cp "$JDK" "$b/jdk8u292.tar.gz"
    $D build -t "$APP_IMAGE" "$b"
  fi
  $D network inspect tanio-rh >/dev/null 2>&1 || $D network create --subnet 172.31.250.0/24 tanio-rh >/dev/null
  exists tanio-rh-app || $D run -d --name tanio-rh-app --hostname app-host --network tanio-rh --ip "$APP_IP" \
    --privileged --cgroupns=private -p 127.0.0.1:18080:80 -p 127.0.0.1:18443:443 \
    -v "$V/releases:/root/rehearsal/releases:ro" "$APP_IMAGE" >/dev/null
  exists tanio-rh-mysql || mysql_host
  exists tanio-rh-restore || restore_target
  echo "up: app host $APP_IP (https://127.0.0.1:18443), MySQL host 172.31.250.20, restore target 172.31.250.30"
}

mysql_host() { # the MySQL host, with operations.md §3 "On the MySQL host"
  $D run -d --name tanio-rh-mysql --hostname mysql-host --network tanio-rh --ip 172.31.250.20 --env-file "$(root_env)" \
    -v "$TANIO_HOME/env/rhel9/mysql.cnf:/etc/mysql/conf.d/tanio.cnf:ro" "$MYSQL_IMAGE" >/dev/null
  wait_mysql tanio-rh-mysql
  # step 2: each user only from the app host
  sql tanio-rh-mysql <<EOT
CREATE USER 'tanio_admin'@'$APP_IP' IDENTIFIED BY '$(secret tanio_admin)';
GRANT ALL ON \`tanio\_%\`.* TO 'tanio_admin'@'$APP_IP';
CREATE USER 'tanio_backup'@'$APP_IP' IDENTIFIED BY '$(secret tanio_backup)';
GRANT SELECT, SHOW VIEW, TRIGGER, LOCK TABLES, EVENT ON \`tanio\_%\`.* TO 'tanio_backup'@'$APP_IP';
GRANT RELOAD, PROCESS, REPLICATION CLIENT, REPLICATION SLAVE ON *.* TO 'tanio_backup'@'$APP_IP';
CREATE USER 'tanio_identity'@'$APP_IP' IDENTIFIED BY '$(secret tanio_identity)';
GRANT SELECT, INSERT, UPDATE, DELETE ON tanio_identity.* TO 'tanio_identity'@'$APP_IP';
CREATE USER 'tanio_player'@'$APP_IP' IDENTIFIED BY '$(secret tanio_player)';
GRANT SELECT, INSERT, UPDATE, DELETE ON tanio_player.* TO 'tanio_player'@'$APP_IP';
CREATE USER 'tanio_ranking'@'$APP_IP' IDENTIFIED BY '$(secret tanio_ranking)';
GRANT SELECT, INSERT, UPDATE, DELETE ON tanio_ranking.* TO 'tanio_ranking'@'$APP_IP';
CREATE USER 'tanio_lobby'@'$APP_IP' IDENTIFIED BY '$(secret tanio_lobby)';
GRANT SELECT, INSERT, UPDATE, DELETE ON tanio_social.* TO 'tanio_lobby'@'$APP_IP';
SELECT @@version, @@transaction_isolation, @@require_secure_transport, @@log_bin, @@server_id;
EOT
}

restore_target() { # the MySQL to restore into (operations.md §8): empty, the settings of §3 (another server-id), a user like root
  $D run -d --name tanio-rh-restore --hostname restore-host --network tanio-rh --ip 172.31.250.30 --env-file "$(root_env)" \
    -v "$TANIO_HOME/env/rhel9/mysql.cnf:/etc/mysql/conf.d/tanio.cnf:ro" "$MYSQL_IMAGE" --server-id=2 >/dev/null
  wait_mysql tanio-rh-restore
  # WITH GRANT OPTION: the binlog may have GRANTs, and only a user who may grant can replay them
  sql tanio-rh-restore <<EOT
CREATE USER 'tanio_restore'@'$APP_IP' IDENTIFIED BY '$(secret tanio_restore)';
GRANT ALL ON *.* TO 'tanio_restore'@'$APP_IP' WITH GRANT OPTION;
EOT
}

install_app() { # release name, for example tanio-0.9.0
  local first=${1:?usage: env/rhel9-rehearsal.sh install <release, for example tanio-0.9.0>}
  [ -f "$V/releases/$first.tar.gz" ] || { echo "no $V/releases/$first.tar.gz" >&2; exit 1; }
  $D exec tanio-rh-app install -d -m 0700 /root/rehearsal/secrets
  local s
  for s in tanio_admin tanio_backup tanio_identity tanio_player tanio_ranking tanio_lobby tanio_restore; do
    secret "$s" | $D exec -i tanio-rh-app sh -c "cat > /root/rehearsal/secrets/$s.password"
  done
  $D cp "$TANIO_HOME/env/rhel9/app-host-install.sh" tanio-rh-app:/root/rehearsal/app-host-install.sh
  # TANIO_NGINX_RELOAD: for a first release from before D191, which only reloads nginx
  $D exec -e FIRST="$first" -e EXAMPLE="${2:-$first}" ${TANIO_NGINX_RELOAD:+-e TANIO_NGINX_RELOAD="$TANIO_NGINX_RELOAD"} tanio-rh-app \
    bash /root/rehearsal/app-host-install.sh
}

case "${1:-}" in
  up) up ;;
  install) install_app "${2:-}" "${3:-}" ;;
  new-target) $D rm -f -v tanio-rh-restore >/dev/null 2>&1 || true; restore_target; echo "new restore target 172.31.250.30" ;;
  shell) exec $D exec -it tanio-rh-app bash ;;
  down) $D rm -f -v tanio-rh-app tanio-rh-mysql tanio-rh-restore >/dev/null 2>&1 || true
        $D network rm tanio-rh >/dev/null 2>&1 || true; echo "down" ;;
  save) mkdir -p "$TANIO_HOME/tools/docker"
        $D save "$UBI" | gzip > "$TANIO_HOME/tools/docker/ubi9-init.tar.gz"
        $D save "$MYSQL_IMAGE" | gzip > "$TANIO_HOME/tools/docker/mysql-8.0.28-oracle.tar.gz"
        $D save "$APP_IMAGE" | gzip > "$TANIO_HOME/tools/docker/tanio-rhel9-app.tar.gz"
        ls -l "$TANIO_HOME/tools/docker" ;;
  *) sed -n '2,11p' "$0"; exit 1 ;;
esac
