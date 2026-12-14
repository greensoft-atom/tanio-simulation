#!/usr/bin/env bash
# Dev nginx 1.18.0 (tools/nginx-1.18.0), user-local. Usage: nginx-dev.sh start|stop|reload|test|status
# Listens on :8080 (http) and :8443 (https, self-signed). Logs in var/nginx/logs.
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"
N="$TANIO_HOME/tools/nginx-1.18.0"; VAR="$TANIO_HOME/var/nginx"; CONF="$VAR/nginx.conf"
export LD_LIBRARY_PATH="$N/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
NGINX() { "$N/sbin/nginx" -p "$VAR/" -c "$CONF" "$@" 2> >(grep -v 'could not open error log file\|/var/log/nginx/error.log' >&2); }

render() {
  mkdir -p "$VAR"/{logs,temp,tls}
  if [ ! -f "$VAR/tls/dev.crt" ]; then
    openssl req -x509 -newkey rsa:2048 -nodes -days 825 -subj "/CN=tanio-dev" \
      -keyout "$VAR/tls/dev.key" -out "$VAR/tls/dev.crt" 2>/dev/null
    chmod 600 "$VAR/tls/dev.key"
  fi
  sed -e "s#@VAR@#$VAR#g" -e "s#@NGINX@#$N#g" -e "s#@ROOT@#$TANIO_HOME#g" \
      "$TANIO_HOME/env/nginx/nginx-dev.conf.tmpl" > "$CONF"
}
running() { [ -f "$VAR/nginx.pid" ] && kill -0 "$(cat "$VAR/nginx.pid")" 2>/dev/null; }

case "${1:-}" in
  test)   render; NGINX -t ;;
  start)  running && { echo "already running"; exit 0; }
          render; NGINX -t -q && setsid "$N/sbin/nginx" -p "$VAR/" -c "$CONF" </dev/null >/dev/null 2>&1
          sleep 1; running && echo "started: http://<ip>:8080  https://<ip>:8443" || { echo "start failed, see $VAR/logs/error.log"; exit 1; } ;;
  reload) render; NGINX -t -q && NGINX -s reload && echo "reloaded" ;;
  stop)   running && NGINX -s quit && echo "stopped" || echo "not running" ;;
  status) running && echo "running (pid $(cat "$VAR/nginx.pid"))" || echo "stopped" ;;
  *) echo "usage: $0 start|stop|reload|test|status"; exit 2 ;;
esac
