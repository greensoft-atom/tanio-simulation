#!/usr/bin/env bash
# The operator command for game-servers (architecture.md §6, realtime-and-rooms.md §10, §11), over their /internal/** API:
#   env/tanio.sh status                          every node: state, rooms, players, workers, spool, switches
#   env/tanio.sh drain <node> [minutes]          no new players; the rooms end after the minutes (default drain-minutes)
#   env/tanio.sh kick <node> <accountId> [ADMIN|BANNED]
# Node n listens on port 9100 + n on 127.0.0.1. The nodes are TANIO_NODES (default "1"). The token is tanio.internal-token from
# tanio.properties in TANIO_CONFIG_DIR (default backend/local). The release will ship the same script as bin/tanio.
set -euo pipefail
TANIO_HOME="${TANIO_HOME:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
CONFIG="${TANIO_CONFIG_DIR:-$TANIO_HOME/backend/local}/tanio.properties"
NODES="${TANIO_NODES:-1}"

token() {
  local t
  t=$(grep -E '^tanio\.internal-token=' "$CONFIG" | head -1 | cut -d= -f2-) || true
  if [ -z "$t" ]; then
    echo "tanio.internal-token is missing in $CONFIG" >&2
    exit 1
  fi
  printf '%s' "$t"
}

call() { # method node path [body]
  local method=$1 node=$2 path=$3 body=${4:-}
  local args=(-sS -m 5 -X "$method" -H "X-Internal-Token: $(token)" -H 'Content-Type: application/json')
  if [ -n "$body" ]; then
    args+=(-d "$body")
  fi
  local out
  out=$(curl "${args[@]}" "http://127.0.0.1:$((9100 + node))$path") || return 1
  printf '%s\n' "$out" | python3 -m json.tool 2>/dev/null || printf '%s\n' "$out"
}

case "${1:-}" in
  status)
    for node in $NODES; do
      echo "== node $node"
      call GET "$node" /internal/status || echo "node $node doesn't answer"
    done
    ;;
  drain)
    [ $# -ge 2 ] || { echo "usage: $0 drain <node> [minutes]" >&2; exit 2; }
    if [ $# -ge 3 ]; then
      call POST "$2" /internal/drain "{\"minutes\":$3}"
    else
      call POST "$2" /internal/drain
    fi
    ;;
  kick)
    [ $# -ge 3 ] || { echo "usage: $0 kick <node> <accountId> [ADMIN|BANNED]" >&2; exit 2; }
    call POST "$2" /internal/kick "{\"accountId\":$3,\"reason\":\"${4:-ADMIN}\"}"
    ;;
  *)
    sed -n '2,7p' "$0"
    exit 2
    ;;
esac
