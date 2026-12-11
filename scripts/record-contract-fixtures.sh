#!/usr/bin/env bash
# Records real staging responses for the auth + home endpoints and writes sanitized copies to
# presentation/src/test/assets/contracts/. Those files are the contract the Gson models (today)
# and the kotlinx.serialization models (shared module) are tested against.
#
#   E2E_USER=<staff user> E2E_PASSWORD=<password> ./scripts/record-contract-fixtures.sh
#
# Only reads data, apart from the login and token refresh themselves. Raw responses go to a temp
# dir outside the repo that is deleted on exit; only sanitized JSON (no names, phones, addresses
# or tokens) is kept. Re-recording changes the values StagingContractTest pins: update it too.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API_BASE="${API_BASE:-https://api-staging.gigafiberperu.tech/ispadmin-staging}"
E2E_USER="${E2E_USER:?set E2E_USER}"
E2E_PASSWORD="${E2E_PASSWORD:?set E2E_PASSWORD}"
OUT="$ROOT/presentation/src/test/assets/contracts"
# Raw answers hold real names, phones and tokens: they are deleted on exit unless RAW_DIR asks to keep them.
if [[ -n "${RAW_DIR:-}" ]]; then RAW="$RAW_DIR"; else RAW="$(mktemp -d)"; trap 'rm -rf "$RAW"' EXIT; fi
case "$API_BASE" in
  *staging*) ;;
  *) [[ "${ALLOW_NON_STAGING:-}" == 1 ]] || { echo "API_BASE is not a staging host; set ALLOW_NON_STAGING=1 to record from it" >&2; exit 2; } ;;
esac
mkdir -p "$OUT" "$RAW"
: > "$RAW/.statuses"

sha384() { printf '%s' "$1" | shasum -a 384 | cut -d' ' -f1; }

# fetch NAME METHOD PATH [JSON_BODY] [BEARER] -> writes $RAW/NAME.json, echoes the HTTP status
fetch() {
  local name="$1" method="$2" path="$3" body="${4:-}" bearer="${5:-}"
  local args=(-sS -o "$RAW/$name.json" -w '%{http_code}' -X "$method" "$API_BASE/$path" -H 'Accept: application/json')
  [[ -n "$body" ]] && args+=(-H 'Content-Type: application/json' --data "$body")
  [[ -n "$bearer" ]] && args+=(-H "Authorization: Bearer $bearer")
  local code
  code="$(curl "${args[@]}")"
  printf '%s %s\n' "$name" "$code" >> "$RAW/.statuses"
  printf '%s' "$code"
}

json_field() { python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get(sys.argv[2]) or "")' "$1" "$2"; }

# Bodies are built in variables first: nested quotes inside $(...) are brace-expanded by macOS bash 3.2.
record() { local code; code="$(fetch "$@")"; echo "$1: $code"; }

LOGIN_BODY="{\"username\":\"$E2E_USER\",\"password\":\"$(sha384 "$E2E_PASSWORD")\",\"checkBox\":true}"
WRONG_BODY="{\"username\":\"$E2E_USER\",\"password\":\"$(sha384 not-the-password)\",\"checkBox\":false}"

status="$(fetch login_ok POST users/login "$LOGIN_BODY")"
[[ "$status" == 200 ]] || { echo "login failed: HTTP $status" >&2; exit 1; }
ACCESS="$(json_field "$RAW/login_ok.json" accessToken)"
REFRESH="$(json_field "$RAW/login_ok.json" refreshToken)"
USER_ID="$(json_field "$RAW/login_ok.json" id)"
REFRESH_BODY="{\"refreshToken\":\"$REFRESH\"}"

record login_wrong_password POST users/login "$WRONG_BODY"
record check_version GET app/check_version
record dashboard_home GET dashboard/home "" "$ACCESS"
for st in PENDING REOPEN ASSIGNED IN_PROGRESS CLOSED; do
  record "tickets_$(printf '%s' "$st" | tr '[:upper:]' '[:lower:]')" GET "assistanceTicket/findAll?status=$st" "" "$ACCESS"
done
# Any technician that has orders, unless one is given.
record _orders_lookup GET "installation-order/all-paginated?page=0&size=50" "" "$ACCESS"
TECHNICIAN_ID="${TECHNICIAN_ID:-$(python3 -c 'import json,sys
ids=[o["technician"]["id"] for o in json.load(open(sys.argv[1])).get("content",[]) if o.get("technician")]
print(ids[0] if ids else sys.argv[2])' "$RAW/_orders_lookup.json" "$USER_ID")}"
record orders_technician GET "installation-order/technician/$TECHNICIAN_ID?page=0&size=50" "" "$ACCESS"
record token_refresh POST users/token/refresh "$REFRESH_BODY"

python3 -c 'import json,sys
print(json.dumps(dict((n, int(c)) for n, c in (l.split() for l in open(sys.argv[1]))), indent=2))' "$RAW/.statuses" > "$RAW/http_status.json"
python3 "$ROOT/scripts/sanitize_contract_fixtures.py" "$RAW" "$OUT"
[[ -n "${RAW_DIR:-}" ]] && echo "raw (not sanitized, delete when done): $RAW"
echo "sanitized: $OUT"
