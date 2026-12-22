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
   && curl -fs "$API/inventory" >/dev/null 2>&1; do
  (( SECONDS < deadline )) || fail "services not reachable through the gateway after ${TIMEOUT}s"
  sleep 3
done
pass "public services reachable through the gateway"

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

# --- sign-in (Google itself can't be automated, so this checks that the doors are closed)
for path in me orders users notifications; do
  code=$(curl -s -o /dev/null -w '%{http_code}' "$API/$path")
  [[ "$code" == "401" ]] || fail "/api/$path returned $code without sign-in, expected 401"
done
curl -s -o /dev/null -w '%{redirect_url}' "$GATEWAY/oauth2/authorization/google" \
  | grep -q '^https://accounts.google.com/' || fail "sign-in does not lead to Google"
pass "sign-in required, and it starts at Google"

# --- load balancing (only meaningful with 2+ product-service instances)
instances=$(for _ in $(seq 1 10); do
  curl -fsi "$API/products/1" | tr -d '\r' | sed -n 's/^[Xx]-[Ss]erved-[Bb]y: //p'
done | sort -u | wc -l | tr -d ' ')
if [[ "${EXPECT_INSTANCES:-1}" -gt 1 && "$instances" -lt "$EXPECT_INSTANCES" ]]; then
  fail "expected $EXPECT_INSTANCES product-service instances behind the gateway, saw $instances"
fi
pass "requests spread over $instances product-service instance(s)"

echo "Smoke test passed."
