#!/usr/bin/env bash
# End-to-end smoke test against a running stack (Option A or B from the README).
#   scripts/smoke-test.sh                 # gateway on http://localhost:8080
#   GATEWAY=http://myhost:8080 scripts/smoke-test.sh
#   FRONTEND=http://localhost:3000 scripts/smoke-test.sh   # also check the web UI (Option B)
#   MAILPIT= scripts/smoke-test.sh        # when the shop sends real e-mail: skips everything that needs a login
# Needs bash and curl only (works in Git Bash on Windows). Exits non-zero on the first failure.
set -euo pipefail

GATEWAY="${GATEWAY:-http://localhost:8080}"
API="$GATEWAY/api"
MAILPIT="${MAILPIT-http://localhost:8025}"   # test inbox, to open the links in the e-mails
TIMEOUT="${TIMEOUT:-180}"   # seconds to wait for the stack to come up

JAR=$(mktemp)               # session and CSRF cookies
trap 'rm -f "$JAR"' EXIT

pass() { echo "  ok   $1"; }
fail() { echo "  FAIL $1"; exit 1; }

# JSON field from a flat-ish response, without needing jq.
field() { sed -n "s/.*\"$1\":\"\{0,1\}\([^\",}]*\).*/\1/p" | head -1; }

# curl with the session, and with the CSRF token that the gateway wants for changes.
call() { curl -s -b "$JAR" -c "$JAR" -H "X-XSRF-TOKEN: $(awk '$6 == "XSRF-TOKEN" { print $7 }' "$JAR")" "$@"; }
status_of() { call -o /dev/null -w '%{http_code}' "$@"; }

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
pass "sign-in required, and Google sign-in starts at Google"

# --- load balancing (only meaningful with 2+ product-service instances)
instances=$(for _ in $(seq 1 10); do
  curl -fsi "$API/products/1" | tr -d '\r' | sed -n 's/^[Xx]-[Ss]erved-[Bb]y: //p'
done | sort -u | wc -l | tr -d ' ')
if [[ "${EXPECT_INSTANCES:-1}" -gt 1 && "$instances" -lt "$EXPECT_INSTANCES" ]]; then
  fail "expected $EXPECT_INSTANCES product-service instances behind the gateway, saw $instances"
fi
pass "requests spread over $instances product-service instance(s)"

if [[ -z "$MAILPIT" ]]; then
  echo "Smoke test passed, without login and orders: they need the test inbox."
  exit 0
fi

# --- sign-up, email verification, login, password reset
email="smoke-$(date +%s)-$RANDOM@example.com"
new_user="{\"email\":\"$email\",\"fullName\":\"Smoke Test\",\"password\":\"smoke-password\"}"
sign_up() { status_of -X POST "$API/sign-up" -H 'Content-Type: application/json' -d "$new_user"; }
post() { status_of -X POST "$API/$1" -H 'Content-Type: application/json' -d "$2"; }
token_for() { # page: the token in the newest link to that page that was mailed to $email
  local token=""
  for _ in $(seq 1 30); do
    token=$(curl -s -G "$MAILPIT/view/latest.txt" --data-urlencode "query=to:\"$email\"" \
      | sed -n "s|.*/$1#\([A-Za-z0-9_-]*\).*|\1|p")
    [[ -n "$token" ]] && { echo "$token"; return; }
    sleep 1
  done
}
login() { status_of -X POST "$API/login" --data-urlencode "username=$email" --data-urlencode "password=$1"; }

call -o /dev/null "$API/products"   # hands out the CSRF token
deadline=$((SECONDS + 60))          # user-service may register a little later than the others
until code=$(sign_up); [[ "$code" != "503" ]]; do
  (( SECONDS < deadline )) || break
  sleep 3
done
[[ "$code" == "201" ]] || fail "sign-up returned $code, expected 201"
code=$(sign_up);              [[ "$code" == "409" ]] || fail "second sign-up returned $code, expected 409"
code=$(login wrong-password); [[ "$code" == "401" ]] || fail "wrong password returned $code, expected 401"
code=$(login smoke-password); [[ "$code" == "401" ]] || fail "login before verifying returned $code, expected 401"
token=$(token_for verify-email)
[[ -n "$token" ]] || fail "no verification e-mail for $email in $MAILPIT"
code=$(post verify-email "{\"token\":\"$token\"}")
[[ "$code" == "204" ]] || fail "verification returned $code, expected 204"
code=$(login smoke-password); [[ "$code" == "204" ]] || fail "login returned $code, expected 204"
call "$API/me" | grep -q "\"email\":\"$email\"" || fail "not logged in after login"
code=$(status_of "$API/users"); [[ "$code" == "403" ]] || fail "a customer got $code for /api/users, expected 403"
pass "signed up, verified the e-mail address and logged in as a customer"

code=$(post forgot-password "{\"email\":\"$email\"}")
[[ "$code" == "202" ]] || fail "forgot-password returned $code, expected 202"
token=$(token_for reset-password)
[[ -n "$token" ]] || fail "no password reset e-mail for $email in $MAILPIT"
code=$(post reset-password "{\"token\":\"$token\",\"password\":\"smoke-password-2\"}")
[[ "$code" == "204" ]] || fail "password reset returned $code, expected 204"
code=$(status_of "$API/me");    [[ "$code" == "401" ]] || fail "still logged in after a password reset"
code=$(login smoke-password);   [[ "$code" == "401" ]] || fail "the old password still works"
code=$(login smoke-password-2); [[ "$code" == "204" ]] || fail "login with the new password returned $code"
pass "reset the password with an e-mailed link"

# --- order saga over RabbitMQ
wait_status() { # order-id expected-status
  local status=""
  for _ in $(seq 1 30); do
    status=$(call "$API/orders/$1" | field status)
    [[ "$status" == "$2" ]] && return 0
    sleep 1
  done
  fail "order $1 is '$status', expected $2"
}
order() { call -X POST "$API/orders" -H 'Content-Type: application/json' -d "{\"items\":[{\"productId\":$1,\"quantity\":$2}]}"; }

ok_id=$(order 2 1 | field id)
[[ -n "$ok_id" ]] || fail "order not accepted"
wait_status "$ok_id" CONFIRMED
pass "order $ok_id confirmed (order.placed -> stock.result)"

bad_id=$(order 4 100000 | field id)
[[ -n "$bad_id" ]] || fail "order not accepted"
wait_status "$bad_id" REJECTED
pass "order $bad_id rejected for lack of stock"

code=$(status_of -X POST "$GATEWAY/logout"); [[ "$code" == "204" ]] || fail "logout returned $code, expected 204"
code=$(status_of "$API/me");                 [[ "$code" == "401" ]] || fail "still logged in after logout"
pass "logged out"

echo "Smoke test passed."
