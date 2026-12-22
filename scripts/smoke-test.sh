#!/usr/bin/env bash
# End-to-end smoke test against a running stack (Option A or B from the README).
#   scripts/smoke-test.sh                 # gateway on http://localhost:8080
#   GATEWAY=http://myhost:8080 scripts/smoke-test.sh
#   FRONTEND=http://localhost:3000 scripts/smoke-test.sh   # also check the web UI (Option B)
# Needs bash and curl only (works in Git Bash on Windows). Exits non-zero on the first failure.
set -euo pipefail

GATEWAY="${GATEWAY:-http://localhost:8080}"
API="$GATEWAY/api"
TIMEOUT="${TIMEOUT:-180}"   # seconds to wait for the stack to come up

pass() { echo "  ok   $1"; }
fail() { echo "  FAIL $1"; exit 1; }

# JSON field from a flat-ish response, without needing jq.
field() { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" | head -1; }

echo "Waiting up to ${TIMEOUT}s for $GATEWAY ..."
deadline=$((SECONDS + TIMEOUT))
until curl -fs "$API/products" >/dev/null 2>&1 \
   && curl -fs "$API/inventory" >/dev/null 2>&1 \
   && curl -fs "$API/orders" >/dev/null 2>&1 \
   && curl -fs "$API/notifications" >/dev/null 2>&1 \
   && curl -fs "$API/users" >/dev/null 2>&1; do
  (( SECONDS < deadline )) || fail "services not reachable through the gateway after ${TIMEOUT}s"
  sleep 3
done
pass "all services reachable through the gateway"

if [[ -n "${FRONTEND:-}" ]]; then
  curl -fs "$FRONTEND/" | grep -q '<div id="root">' || fail "frontend not served on $FRONTEND"
  curl -fs "$FRONTEND/orders/1" | grep -q '<div id="root">' || fail "frontend does not serve its deep links"
  curl -fs "$FRONTEND/api/products/1" | grep -q '"sku":"KB-001"' || fail "frontend does not reach the gateway"
  pass "frontend served, and connected to the gateway"
fi

# --- API docs
curl -fsL "$GATEWAY/swagger-ui.html" | grep -q 'swagger-ui' || fail "Swagger UI not served by the gateway"
for service in product inventory order notification user; do
  docs=$(curl -fs "$GATEWAY/api-docs/$service-service") || fail "no API docs for $service-service"
  echo "$docs" | grep -q '"url":"/api"' || fail "$service-service docs do not point at the gateway"
done
pass "Swagger UI with the API docs of every service"

# --- catalog + config + secrets
curl -fs "$API/products/1" | grep -q '"sku":"KB-001"' || fail "product 1 not seeded"
pass "catalog seeded"

info=$(curl -fs "$API/products/config-info")
echo "$info" | grep -q 'Hello from config-repo' || fail "config-repo value missing: $info"
echo "$info" | grep -q '"db user (Vault)":"product_user"' || fail "Vault secret missing: $info"
pass "config from config-repo and secrets from Vault"

# --- user accounts
curl -fs "$API/users/1" | grep -q '"role":"ADMIN"' || fail "admin user not seeded"
email="smoke-$(date +%s)-$RANDOM@example.com"
new_user="{\"email\":\"$email\",\"fullName\":\"Smoke Test\",\"role\":\"CUSTOMER\"}"
user_id=$(curl -fs -X POST "$API/users" -H 'Content-Type: application/json' -d "$new_user" | field id)
[[ -n "$user_id" ]] || fail "user not created"
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/users" -H 'Content-Type: application/json' -d "$new_user")
[[ "$code" == "409" ]] || fail "duplicate email returned $code, expected 409"
curl -fs -X POST "$API/users/$user_id/deactivate" | grep -q '"status":"DEACTIVATED"' || fail "user $user_id not deactivated"
pass "user $user_id created and deactivated, duplicate email rejected with 409"

# --- load balancing (only meaningful with 2+ product-service instances)
instances=$(for _ in $(seq 1 10); do
  curl -fsi "$API/products/1" | tr -d '\r' | sed -n 's/^[Xx]-[Ss]erved-[Bb]y: //p'
done | sort -u | wc -l | tr -d ' ')
if [[ "${EXPECT_INSTANCES:-1}" -gt 1 && "$instances" -lt "$EXPECT_INSTANCES" ]]; then
  fail "expected $EXPECT_INSTANCES product-service instances behind the gateway, saw $instances"
fi
pass "requests spread over $instances product-service instance(s)"

# --- order saga over RabbitMQ
wait_status() { # order-id expected-status
  local status=""
  for _ in $(seq 1 30); do
    status=$(curl -fs "$API/orders/$1" | field status)
    [[ "$status" == "$2" ]] && return 0
    sleep 1
  done
  fail "order $1 is '$status', expected $2"
}

ok_id=$(curl -fs -X POST "$API/orders" -H 'Content-Type: application/json' \
  -d '{"customerEmail":"smoke-ok@example.com","items":[{"productId":2,"quantity":1}]}' | field id)
[[ -n "$ok_id" ]] || fail "order not accepted"
wait_status "$ok_id" CONFIRMED
pass "order $ok_id confirmed (order.placed -> stock.result)"

bad_id=$(curl -fs -X POST "$API/orders" -H 'Content-Type: application/json' \
  -d '{"customerEmail":"smoke-bad@example.com","items":[{"productId":4,"quantity":100000}]}' | field id)
wait_status "$bad_id" REJECTED
pass "order $bad_id rejected for lack of stock"

code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$API/orders" -H 'Content-Type: application/json' \
  -d '{"customerEmail":"smoke@example.com","items":[{"productId":99999,"quantity":1}]}')
[[ "$code" == "400" ]] || fail "unknown product returned $code, expected 400"
pass "unknown product rejected with 400"

for _ in $(seq 1 15); do
  curl -fs "$API/notifications" | grep -q "Order #$bad_id rejected" && break
  sleep 1
done
curl -fs "$API/notifications" | grep -q "Order #$ok_id confirmed" || fail "no notification for order $ok_id"
curl -fs "$API/notifications" | grep -q "Order #$bad_id rejected" || fail "no notification for order $bad_id"
pass "notifications sent (order.status)"

echo "Smoke test passed."
