#!/usr/bin/env bash
# Starts the whole Codehorn backend on this machine, the way it runs in production, minus Kubernetes:
# Consul + gateway + auth + user + problems + problem-submission + contest + daily-challenge + code-execution
# + the four language execution services (they run user code in Docker containers on the local Docker daemon).
#
#   scripts/e2e/stack.sh up       build jars, pull runner images, start everything, wait until ready
#   scripts/e2e/stack.sh down     stop everything
#   scripts/e2e/stack.sh logs     where the logs are
#
# Gateway: http://localhost:8080   Consul UI: http://localhost:8500
# Linux only (Consul runs with host networking so it can health-check the services on localhost).
# Needs: JDK 25, Docker, a `gradle` 9.7.x (or set GRADLE=./gradlew), curl.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
RUN_DIR="${RUN_DIR:-$ROOT/build/stack}"
GRADLE="${GRADLE:-gradle}"
CONSUL_IMAGE="${CONSUL_IMAGE:-hashicorp/consul:2.1.1}"
HEAP="${SERVICE_HEAP:--Xmx320m}"
RUNNER_IMAGES=(python:3.15.3-slim node:26.15.0-slim amazoncorretto:25 gcc:16.2.0)

# name:port. Defaults are in each service's application.yml; listed here to wait for them.
SERVICES=(
  auth-service:8081 user-service:8082 problems-service:8083 problem-submission-service:8084
  contest-service:8085 daily-challenge-service:8086 code-execution-service:8087
  cpp-execution-service:8092 java-execution-service:8093 python-execution-service:8094 javascript-execution-service:8095
  gateway-service:8080
)

wait_http() { # url, seconds
  local i; for ((i = 0; i < $2; i++)); do curl -fsS "$1" >/dev/null 2>&1 && return 0; sleep 1; done; return 1
}

up() {
  mkdir -p "$RUN_DIR/logs"
  local tasks=(); for s in "${SERVICES[@]}"; do tasks+=(":${s%%:*}:bootJar"); done
  echo ">> building jars"
  (cd "$ROOT" && $GRADLE "${tasks[@]}" -x test --console=plain -q)

  if [[ "${SKIP_PULL:-}" != "1" ]]; then
    echo ">> pulling runner images"
    for i in "${RUNNER_IMAGES[@]}"; do docker image inspect "$i" >/dev/null 2>&1 || docker pull -q "$i" >/dev/null & done; wait
  fi

  echo ">> starting consul"
  docker rm -f codehorn-consul >/dev/null 2>&1 || true
  docker run -d --name codehorn-consul --network host "$CONSUL_IMAGE" agent -dev -client=0.0.0.0 >/dev/null
  wait_http http://localhost:8500/v1/status/leader 60 || { echo "consul did not start"; exit 1; }

  local docker_host="${APP_DOCKER_HOST:-unix:///var/run/docker.sock}"
  for entry in "${SERVICES[@]}"; do
    local name="${entry%%:*}" port="${entry##*:}"
    local jar; jar="$(ls "$ROOT/$name/build/libs/"*.jar | grep -v -- '-plain' | head -1)"
    echo ">> starting $name on :$port"
    SPRING_CLOUD_CONSUL_HOST=localhost \
    SPRING_CLOUD_CONSUL_DISCOVERY_HOSTNAME=localhost \
    SPRING_CLOUD_CONSUL_DISCOVERY_PREFER_IP_ADDRESS=false \
    SPRING_CLOUD_CONSUL_DISCOVERY_HEALTH_CHECK_INTERVAL=3s \
    APP_DOCKER_HOST="$docker_host" \
    AUTH_ADMIN_PASSWORD="${AUTH_ADMIN_PASSWORD:-admin12345}" \
      nohup java $HEAP -jar "$jar" >"$RUN_DIR/logs/$name.log" 2>&1 &
    echo $! >"$RUN_DIR/$name.pid"
  done

  echo ">> waiting for every service to be healthy in consul"
  local deadline=$((SECONDS + ${STARTUP_TIMEOUT:-240}))
  while ((SECONDS < deadline)); do
    local missing=()
    for entry in "${SERVICES[@]}"; do
      local name="${entry%%:*}"
      curl -fsS "http://localhost:8500/v1/health/service/$name?passing=true" 2>/dev/null | grep -q '"Service"' || missing+=("$name")
    done
    ((${#missing[@]} == 0)) && break
    sleep 3
  done
  if ((${#missing[@]} > 0)); then
    echo "NOT READY: ${missing[*]}"; for m in "${missing[@]}"; do echo "---- $m"; tail -n 40 "$RUN_DIR/logs/$m.log"; done; exit 1
  fi
  wait_http http://localhost:8080/api/problems 60 || { echo "gateway does not route /api/problems"; tail -n 40 "$RUN_DIR/logs/gateway-service.log"; exit 1; }
  echo ">> ready: gateway on http://localhost:8080"
}

down() {
  for f in "$RUN_DIR"/*.pid; do [[ -f "$f" ]] && kill "$(cat "$f")" 2>/dev/null || true; rm -f "$f"; done
  docker rm -f codehorn-consul >/dev/null 2>&1 || true
}

case "${1:-}" in
  up) up ;;
  down) down ;;
  logs) echo "$RUN_DIR/logs" ;;
  *) echo "usage: $0 up|down|logs"; exit 2 ;;
esac
