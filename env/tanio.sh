#!/usr/bin/env bash
# deploy/bin/tanio on the dev server, with the settings of backend/local (docs/backend/operations.md):
#   env/tanio.sh status | drain <node> [minutes] | kick <node> <accountId> [ADMIN|BANNED] | bots <node> on|off [fill-to]
# Node n listens on port 9100 + n on 127.0.0.1. The nodes are TANIO_NODES (default "1").
set -euo pipefail
TANIO_HOME="${TANIO_HOME:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
export TANIO_CONFIG_DIR="${TANIO_CONFIG_DIR:-$TANIO_HOME/backend/local}"
exec "$TANIO_HOME/deploy/bin/tanio" "$@"
