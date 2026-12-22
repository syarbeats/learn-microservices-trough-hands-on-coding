#!/usr/bin/env bash
# Starts every service jar in dependency order, waiting for each to be healthy.
#   infrastructure (docker compose) -> config-server -> discovery-server
#   -> product (x2), inventory, order, notification, user -> api-gateway -> frontend dev server
# Output goes to logs/<service>.log. Works on macOS, Linux and Git Bash.
#
#   scripts/run-all.sh                  build jars if missing, start everything
#   scripts/run-all.sh --build          always rebuild first
#   scripts/run-all.sh --no-infra       infrastructure is already running
#   scripts/run-all.sh --single-product one product-service instead of two
#   scripts/run-all.sh --no-frontend    backend only (also the default when Node.js is missing)
#   scripts/run-all.sh --stop           stop the services started by this script
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT=$(pwd)
LOG_DIR="$ROOT/logs"
PID_FILE="$LOG_DIR/pids.txt"
TIMEOUT="${TIMEOUT:-180}"
BUILD=false; INFRA=true; SECOND_PRODUCT=true; FRONTEND=true; STOP=false
for arg in "$@"; do
  case "$arg" in
    --build) BUILD=true ;;
    --no-infra) INFRA=false ;;
    --single-product) SECOND_PRODUCT=false ;;
    --no-frontend) FRONTEND=false ;;
    --stop) STOP=true ;;
    *) echo "Unknown option: $arg"; exit 2 ;;
  esac
done

stop_all() {
  [[ -f "$PID_FILE" ]] || { echo "Nothing to stop (no logs/pids.txt)."; return; }
  while IFS='=' read -r name pid; do
    if kill -0 "$pid" 2>/dev/null; then kill "$pid" && echo "  stopped $name (pid $pid)"; fi
  done < "$PID_FILE"
  rm -f "$PID_FILE"
}

if $STOP; then
  stop_all
  echo "Infrastructure is still running. Stop it with: docker compose down"
  exit 0
fi

command -v java >/dev/null || { echo "java not found on PATH (JDK 17+ required)."; exit 1; }
command -v curl >/dev/null || { echo "curl not found on PATH."; exit 1; }
if $FRONTEND && ! command -v npm >/dev/null; then
  echo "npm not found on PATH, so the frontend is skipped (Node.js 22.22+ required)."
  FRONTEND=false
fi
if [[ -f "$PID_FILE" ]]; then echo "Stopping services from a previous run first."; stop_all; fi

MODULES=(config-server discovery-server product-service inventory-service order-service notification-service user-service api-gateway)
missing=false
for m in "${MODULES[@]}"; do [[ -f "$m/target/$m.jar" ]] || missing=true; done
if $BUILD || $missing; then
  echo "Building jars..."
  if [[ -f .mvn/wrapper/maven-wrapper.properties ]]; then sh ./mvnw -q -B package -DskipTests; else mvn -q -B package -DskipTests; fi
fi
mkdir -p "$LOG_DIR"

# If anything below fails, stop whatever was already started.
trap 'rc=$?; if (( rc != 0 )) && [[ -f "$PID_FILE" ]]; then echo "Startup failed; stopping the services that were started."; stop_all; fi' EXIT

# name -> port / pid lookups without associative arrays (macOS still ships bash 3.2)
SERVICES=()
port_of() { local e; for e in "${SERVICES[@]}"; do [[ "${e%%:*}" == "$1" ]] && { e=${e#*:}; echo "${e%%:*}"; return; }; done; }
pid_of()  { local e; for e in "${SERVICES[@]}"; do [[ "${e%%:*}" == "$1" ]] && { echo "${e##*:}"; return; }; done; }

wait_port() { # name port
  local deadline=$((SECONDS + TIMEOUT))
  until (exec 3<>"/dev/tcp/localhost/$2") 2>/dev/null; do
    (( SECONDS < deadline )) || { echo "$1 did not open port $2 within ${TIMEOUT}s."; exit 1; }
    sleep 2
  done
}

start_jar() { # name module port
  nohup java -jar "$ROOT/$2/target/$2.jar" --server.port="$3" > "$LOG_DIR/$1.log" 2>&1 &
  local pid=$!
  echo "$1=$pid" >> "$PID_FILE"
  SERVICES+=("$1:$3:$pid")
  printf "  started %-22s port %s  pid %s\n" "$1" "$3" "$pid"
}

start_frontend() {
  # npm ci only when dependencies are missing or package-lock.json changed since the last install
  if [[ ! -f frontend/node_modules/.package-lock.json || frontend/package-lock.json -nt frontend/node_modules/.package-lock.json ]]; then
    echo "  installing dependencies..."
    (cd frontend && npm ci --no-audit --no-fund) > "$LOG_DIR/frontend.log" 2>&1 \
      || { echo "npm ci failed. Last lines of logs/frontend.log:"; tail -n 25 "$LOG_DIR/frontend.log"; exit 1; }
  fi
  # node directly rather than "npm run dev", so that the recorded pid is the server itself
  (cd frontend && exec nohup node node_modules/vite/bin/vite.js) > "$LOG_DIR/frontend.log" 2>&1 &
  local pid=$! deadline=$((SECONDS + TIMEOUT))
  echo "frontend=$pid" >> "$PID_FILE"
  printf "  started %-22s port %s  pid %s\n" frontend 5173 "$pid"
  until curl -fs -m 3 -o /dev/null http://localhost:5173; do
    kill -0 "$pid" 2>/dev/null || { echo "frontend exited. Last lines of logs/frontend.log:"; tail -n 25 "$LOG_DIR/frontend.log"; exit 1; }
    (( SECONDS < deadline )) || { echo "frontend did not answer within ${TIMEOUT}s. See logs/frontend.log."; exit 1; }
    sleep 1
  done
  printf "  healthy %-22s http://localhost:%s\n" frontend 5173
}

wait_healthy() { # names...
  local deadline=$((SECONDS + TIMEOUT)) pending=("$@")
  while ((${#pending[@]})); do
    local still=()
    for name in "${pending[@]}"; do
      if ! kill -0 "$(pid_of "$name")" 2>/dev/null; then
        echo; echo "$name exited. Last lines of logs/$name.log:"; tail -n 25 "$LOG_DIR/$name.log"
        exit 1
      fi
      if curl -fs -m 3 "http://localhost:$(port_of "$name")/actuator/health" | grep -q '"status":"UP"'; then
        printf "  healthy %-22s http://localhost:%s\n" "$name" "$(port_of "$name")"
      else
        still+=("$name")
      fi
    done
    pending=("${still[@]+"${still[@]}"}")
    ((${#pending[@]})) || break
    (( SECONDS < deadline )) || { echo "Not healthy after ${TIMEOUT}s: ${pending[*]}. See logs/."; exit 1; }
    sleep 2
  done
}

STEPS=5; if $FRONTEND; then STEPS=6; fi

if $INFRA; then
  echo "1/$STEPS Infrastructure (Vault, Postgres, RabbitMQ, Mailpit)"
  docker compose up -d
  wait_port Vault 8200; wait_port Postgres 5432; wait_port RabbitMQ 5672
fi

echo "2/$STEPS Config Server"
start_jar config-server config-server 8888
wait_healthy config-server

echo "3/$STEPS Service registry"
start_jar discovery-server discovery-server 8761
wait_healthy discovery-server

echo "4/$STEPS Domain services"
domain=(product-service inventory-service order-service notification-service user-service)
start_jar product-service product-service 8081
if $SECOND_PRODUCT; then start_jar product-service-2 product-service 8091; domain+=(product-service-2); fi
start_jar inventory-service inventory-service 8083
start_jar order-service order-service 8082
start_jar notification-service notification-service 8084
start_jar user-service user-service 8085
wait_healthy "${domain[@]}"

echo "5/$STEPS API Gateway"
start_jar api-gateway api-gateway 8080
wait_healthy api-gateway

if $FRONTEND; then
  echo "6/$STEPS Frontend"
  start_frontend
fi

echo
echo "All services are up."
if $FRONTEND; then echo "  Shop    : http://localhost:5173"; fi
cat <<MSG
  Gateway : http://localhost:8080/api/products
  API docs: http://localhost:8080/swagger-ui.html
  Eureka  : http://localhost:8761
  Mail    : http://localhost:8025 (test inbox)
  Logs    : logs/<service>.log
  Stop    : scripts/run-all.sh --stop
Give the gateway ~15 s to pick up all instances from Eureka before testing.
MSG
