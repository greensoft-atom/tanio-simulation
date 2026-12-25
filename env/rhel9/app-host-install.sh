#!/usr/bin/env bash
# operations.md §3 "On the app host", step by step, as the owner does it on the real RHEL 9 host (build-and-offline.md §6, D194).
# Only the values are the rehearsal's: the passwords and the releases in /root/rehearsal, the MySQL host 172.31.250.20, smaller
# heaps for the 4 cores of the dev server, and a self-signed certificate. Run by env/rhel9-rehearsal.sh install, as root.
set -euo pipefail
R=/root/rehearsal
FIRST=${FIRST:?the first release, for example tanio-0.9.0}
# the files of step 8 that are copied by hand once (nginx.conf.example came with 1.0.0): from this release
EXAMPLE=${EXAMPLE:-$FIRST}
MYSQL_HOST=172.31.250.20
pw() { cat "$R/secrets/$1.password"; }
step() { printf '\n== %s\n' "$*"; }

step "1. The user"
id tanio >/dev/null 2>&1 || useradd --system --home-dir /var/lib/tanio --shell /sbin/nologin tanio

step "2. JDK 8u292 and the MySQL client tools (in the image: /opt/jdk8u292, RHEL 9's mysql package)"
/opt/jdk8u292/bin/java -version 2>&1 | head -1
mysql --version

step "3. Folders"
install -d -o tanio -g tanio -m 0750 /var/lib/tanio /var/log/tanio
install -d -o tanio -g tanio -m 0700 /var/backups/tanio
install -d -o root -g tanio -m 0750 /etc/tanio

step "4. /etc/tanio/tanio.env"
cat > /etc/tanio/tanio.env <<'EOT'
JAVA_HOME=/opt/jdk8u292
TANIO_IDENTITY=2
TANIO_PLAYER=2
TANIO_RANKING=2
TANIO_LOBBY=1
TANIO_NODES="1 2"
TANIO_DRAIN_MINUTES=1
# the rehearsal: 9 JVMs on the dev server, which has 4 cores and 15 GB with its own MySQL
TANIO_HEAP_IDENTITY=256m
TANIO_HEAP_PLAYER=384m
TANIO_HEAP_RANKING=256m
TANIO_HEAP_LOBBY=384m
TANIO_HEAP_GAME=512m
EOT

step "5. /etc/tanio/tanio.properties"
if [ -f /etc/tanio/tanio.properties ]; then
  # new secrets would part the running services: the JVMs keep the old ones, tanio and new starts read the new ones
  echo "kept: it is there already"
else
(umask 077; {
  echo "tanio.environment=production"
  echo "tanio.db.host=$MYSQL_HOST:3306"
  echo "tanio.db.ssl-mode=REQUIRED"
  for s in identity player ranking lobby; do
    echo "tanio.db.$s.user=tanio_$s"
    echo "tanio.db.$s.password=$(pw "tanio_$s")"
  done
  echo "tanio.internal-token=$(openssl rand -base64 32)"
  echo "tanio.game.ticket-secret=$(openssl rand -base64 32)"
  echo "tanio.payment.callback-secret=$(openssl rand -base64 32)"
  echo "tanio.payment.gateway=none"
  echo "tanio.swagger=false"
  echo "tanio.game.nodes[0].id=1"
  echo "tanio.game.nodes[0].url=http://127.0.0.1:9101"
  echo "tanio.game.nodes[1].id=2"
  echo "tanio.game.nodes[1].url=http://127.0.0.1:9102"
  echo "tanio.player.url=http://127.0.0.1:8120,http://127.0.0.1:8121"
  echo "tanio.ranking.url=http://127.0.0.1:8130,http://127.0.0.1:8131"
} > /etc/tanio/tanio.properties)
fi

step "6. The keys"
[ -f /etc/tanio/jwt-private.pem ] \
  || (umask 077; openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out /etc/tanio/jwt-private.pem)
openssl pkey -in /etc/tanio/jwt-private.pem -pubout -out /etc/tanio/jwt-public.pem

step "7. The two MySQL files"
install -m 0600 -o root -g root /dev/null /etc/tanio/mysql-admin.cnf
install -m 0640 -o root -g tanio /dev/null /etc/tanio/mysql-backup.cnf
for f in admin backup; do
  printf '[client]\nhost=%s\nport=3306\nuser=tanio_%s\npassword=%s\nssl-mode=REQUIRED\n' "$MYSQL_HOST" "$f" "$(pw "tanio_$f")" \
    > "/etc/tanio/mysql-$f.cnf"
done
chown root:tanio /etc/tanio/tanio.properties /etc/tanio/tanio.env /etc/tanio/jwt-private.pem /etc/tanio/jwt-public.pem
chmod 0640 /etc/tanio/tanio.properties /etc/tanio/tanio.env /etc/tanio/jwt-private.pem /etc/tanio/jwt-public.pem
mysql --defaults-extra-file=/etc/tanio/mysql-admin.cnf -N -e "SELECT CONCAT('MySQL ', VERSION(), ', TLS ',
  (SELECT VARIABLE_VALUE FROM performance_schema.session_status WHERE VARIABLE_NAME = 'Ssl_version'))"

step "8. nginx 1.18"
install -d /etc/nginx/tanio
tar -xzf "$R/releases/$FIRST.tar.gz" -C /root "$FIRST/bin/tanio"
tar -xzf "$R/releases/$EXAMPLE.tar.gz" -C /root "$EXAMPLE/nginx" "$EXAMPLE/systemd"
cp "/root/$EXAMPLE/nginx/upstreams-prod.conf" /etc/nginx/tanio/
cp "/root/$EXAMPLE/nginx/nginx.conf.example" /etc/nginx/nginx.conf
sed -i 's/server_name game.example.com;/server_name localhost;/' /etc/nginx/nginx.conf
[ -f /etc/pki/tls/private/tanio.key ] || openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj /CN=localhost \
  -keyout /etc/pki/tls/private/tanio.key -out /etc/pki/tls/certs/tanio.crt 2>/dev/null
chmod 600 /etc/pki/tls/private/tanio.key
install -d /etc/systemd/system/nginx.service.d
cp "/root/$EXAMPLE/systemd/nginx.service.d/tanio.conf" /etc/systemd/system/nginx.service.d/
systemctl daemon-reload
systemctl enable nginx   # not --now: tanio-common.conf and tanio-routes.conf come with the first deploy, which starts nginx

step "9. The first deploy"
cd /root
"./$FIRST/bin/tanio" deploy "$R/releases/$FIRST.tar.gz" --new-databases
ln -sf /opt/tanio/current/bin/tanio /usr/sbin/tanio
tanio backup && tanio status
