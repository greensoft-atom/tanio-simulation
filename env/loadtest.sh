#!/usr/bin/env bash
# The load test of step 2f (docs/backend/load-test.md §2). Dev server only; MySQL and nginx run already.
#   env/loadtest.sh start            starts identity, player, ranking, lobby (with node 2) and game-servers 1 and 2 from backend/dist,
#                                    logs and GC logs in var/loadtest/<time>/ (var/loadtest/current points there); waits until all answer
#   env/loadtest.sh run [options]    runs backend/dist/loadtest.jar; options in load-test.md §3, for example
#                                    --players 2070 --minutes 30 --drain 2@25   or   --players 500 --minutes 10 --ws nginx
#   env/loadtest.sh stop             stops only the processes that "start" started
# Variables for start (load-test.md §2):
#   NODES="1"                        only these game-servers (default "1 2"); the lobby knows only them, run reads only them
#   GAME_CPUS=0-1 OTHER_CPUS=2-3     pins the game-servers to those cores and the services and the test program to the others
#   GAME_ARGS="--tanio.game.native-transport=false"   more arguments for every game-server
#   SERVICE_NICE=10                  CPU priority of identity, player, ranking and lobby below the game-servers (0: the same)
# Build first: env/build-all.sh -DskipTests (or with the tests).
set -euo pipefail
. "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/env.sh"

BACKEND="$TANIO_HOME/backend"
LOADS="$TANIO_HOME/var/loadtest"
CURRENT="$LOADS/current"
JAVA="$JAVA_HOME/bin/java"
SERVICE_JVM="-Xmx512m"
NODES="${NODES:-1 2}"
GAME_CPUS="${GAME_CPUS:-}"
OTHER_CPUS="${OTHER_CPUS:-}"
GAME_ARGS="${GAME_ARGS:-}"
SERVICE_NICE="${SERVICE_NICE:-10}"
GAME_JVM="-Xms2g -Xmx2g -XX:+UseG1GC -XX:MaxGCPauseMillis=10 -XX:+PrintGCDetails -XX:+PrintGCDateStamps -XX:+PrintGCApplicationStoppedTime"

token() {
  sed -n 's/^tanio\.internal-token=//p' "$BACKEND/local/tanio.properties" | tr -d '\r'
}

port_free() {
  ! (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null
}

# pinned <cores> <niceness> <command…>: the command on those cores only (taskset; anywhere when empty), with that niceness
pinned() {
  local cpus="$1" niceness="$2"
  shift 2
  if [ -n "$cpus" ]; then exec nice -n "$niceness" taskset -c "$cpus" "$@"; else exec nice -n "$niceness" "$@"; fi
}

# launch <name> <project folder> <cores> <JVM options> <JAR> [arguments]: "id name folder JAR" goes into pids
launch() {
  local name="$1" dir="$2" cpus="$3" jvm="$4" jar="$5" niceness=0
  shift 5
  [[ "$name" == game-* ]] || niceness="$SERVICE_NICE"
  # exec (also through nice and taskset): the noted id is the one of java itself, not of a shell around it
  (cd "$BACKEND/$dir" && pinned "$cpus" "$niceness" "$JAVA" $jvm -jar "../dist/$jar" "$@" > "$CURRENT/$name.log" 2>&1) &
  echo "$! $name $dir $jar" >> "$CURRENT/pids"
}

# ours <id> <folder> <JAR>: the process still is the java we started (a process id can be used again by another program)
ours() {
  local folder
  folder="$(cd "$BACKEND/$2" && pwd -P)" && [ -n "$folder" ] && [ -r "/proc/$1/cmdline" ] &&
    [ "$(readlink "/proc/$1/cwd" 2>/dev/null)" = "$folder" ] && tr '\0' ' ' < "/proc/$1/cmdline" | grep -q -- "-jar ../dist/$3 "
}

wait_for() {
  local name="$1" url="$2" header="${3:-}"
  for _ in $(seq 1 90); do
    if curl -fsS -o /dev/null ${header:+-H "$header"} "$url" 2>/dev/null; then
      echo "  $name is up"
      return 0
    fi
    sleep 1
  done
  echo "$name didn't answer within 90 s: see $CURRENT/$name.log" >&2
  return 1
}

start() {
  for jar in identity-service player-service ranking-service lobby-service game-server loadtest; do
    [ -f "$BACKEND/dist/$jar.jar" ] || { echo "backend/dist/$jar.jar is missing: env/build-all.sh -DskipTests" >&2; exit 1; }
  done
  for port in 8110 8120 8130 8140 $(for node in $NODES; do echo $((9100 + node)); done); do
    port_free "$port" || { echo "Port $port is in use: stop what runs there first" >&2; exit 1; }
  done
  local run
  run="$LOADS/$(date -u +%Y%m%d-%H%M%S)"
  mkdir -p "$run"
  ln -sfn "$run" "$CURRENT"
  : > "$CURRENT/pids"
  echo "$NODES" | tr ' ' ',' > "$CURRENT/nodes"
  echo "$OTHER_CPUS" > "$CURRENT/other-cpus"
  launch identity identity-service "$OTHER_CPUS" "$SERVICE_JVM" identity-service.jar
  launch player player-service "$OTHER_CPUS" "$SERVICE_JVM" player-service.jar
  launch ranking ranking-service "$OTHER_CPUS" "$SERVICE_JVM" ranking-service.jar
  local lobby_nodes=() i=0 node
  for node in $NODES; do
    lobby_nodes+=("--tanio.game.nodes[$i].id=$node" "--tanio.game.nodes[$i].url=http://127.0.0.1:$((9100 + node))")
    i=$((i + 1))
  done
  launch lobby lobby-service "$OTHER_CPUS" "$SERVICE_JVM" lobby-service.jar "${lobby_nodes[@]}"
  for node in $NODES; do
    # shellcheck disable=SC2086 # GAME_ARGS: several arguments
    launch "game-$node" game-server "$GAME_CPUS" "$GAME_JVM -Xloggc:$CURRENT/gc-game-$node.log" game-server.jar \
      "--tanio.game.node=$node" "--tanio.game.port=$((9100 + node))" $GAME_ARGS
  done
  echo "Started, logs in $run"
  wait_for identity http://127.0.0.1:8110/actuator/health
  wait_for player http://127.0.0.1:8120/actuator/health
  wait_for ranking http://127.0.0.1:8130/actuator/health
  wait_for lobby http://127.0.0.1:8140/actuator/health
  for node in $NODES; do
    wait_for "game-$node" "http://127.0.0.1:$((9100 + node))/internal/health" "X-Internal-Token: $(token)"
  done
}

run() {
  [ -f "$CURRENT/pids" ] || { echo "Nothing started: env/loadtest.sh start" >&2; exit 1; }
  cd "$TANIO_HOME"
  local nodes cpus
  nodes="$(cat "$CURRENT/nodes" 2>/dev/null || echo 1,2)"
  cpus="$(cat "$CURRENT/other-cpus" 2>/dev/null || true)"
  local out
  out="$(readlink -f "$CURRENT")"
  (pinned "$cpus" 0 "$JAVA" -Xmx1g -XX:+UseG1GC -XX:+PrintGCDetails -XX:+PrintGCDateStamps -XX:+PrintGCApplicationStoppedTime \
    "-Xloggc:$out/loadtest-gc.log" -jar backend/dist/loadtest.jar --out "$out" \
    --settings backend/local/tanio.properties --nodes "$nodes" "$@")
}

stop() {
  [ -f "$CURRENT/pids" ] || { echo "Nothing started" >&2; exit 0; }
  local pid name dir jar
  while read -r pid name dir jar; do
    if ours "$pid" "$dir" "$jar"; then
      kill "$pid" && echo "  $name stops"
    fi
  done < "$CURRENT/pids"
  for _ in $(seq 1 30); do
    local alive=0
    while read -r pid name dir jar; do
      ours "$pid" "$dir" "$jar" && alive=1
    done < "$CURRENT/pids"
    [ "$alive" = 0 ] && { rm "$CURRENT/pids"; echo "Stopped"; return 0; }
    sleep 1
  done
  echo "Some processes still run after 30 s: $CURRENT/pids" >&2
  return 1
}

case "${1:-}" in
  start) start ;;
  run) shift; run "$@" ;;
  stop) stop ;;
  *) sed -n '2,13p' "$0"; exit 2 ;;
esac
