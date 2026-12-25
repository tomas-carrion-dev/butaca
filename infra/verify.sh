#!/usr/bin/env bash
# Checks the local environment on a disposable copy, with its own name, port and volumes.
# Needs Docker and curl. Takes about a minute.
set -euo pipefail
cd "$(dirname "$0")"

project=butaca-verify
export BUTACA_PORT=8099
auth=http://localhost:$BUTACA_PORT/auth
roles=(buyer organizer gate-staff)
failed=0

compose() { docker compose --project-name "$project" --file compose.yaml "$@"; }
start() { compose --progress quiet up --detach --wait; }
password() { compose exec -T "$1" sh -c "cat /run/butaca/$2-password && echo"; }
http() { curl -sS --connect-timeout 5 --max-time 15 "$@"; }
# As the application. By name, because the image accepts any password over the loopback address
sql() {
  compose exec -T postgres sh -c \
    'PGPASSWORD=$(cat /run/butaca/core-password) psql -qAt -h postgres -U butaca_core -d butaca -c "$1"' \
    sh "$1"
}
usernames() { grep -o '"username":"[^"]*"' | cut -d '"' -f 4 | sort | xargs; }

check() {
  local name=$1
  shift
  if "$@"; then echo "ok    $name"; else echo "FAIL  $name" && failed=1; fi
}

log_in() { # realm, username, password, client (optional)
  http "$auth/realms/$1/protocol/openid-connect/token" -d grant_type=password \
    -d "client_id=${4:-admin-cli}" -d "username=$2" -d "password=$3"
}
token() { log_in "$@" | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p'; }
admin_api() { http -H "Authorization: Bearer $admin_token" "$auth/admin/realms/butaca/$1"; }

# pg_isready: 0 accepts connections, 2 no answer. Anything else is a broken check
postgres_answer() { # network, host
  local code=0
  docker run --rm --network "${project}_$1" "$image" \
    pg_isready --quiet --timeout=3 --host="$2" || code=$?
  echo "$code"
}
reachable_from_data() { [ "$(postgres_answer data postgres)" = 0 ]; }
unreachable_from_edge() {
  local host
  [ "${#addresses[@]}" -gt 0 ] || return 1
  for host in postgres "${addresses[@]}"; do
    [ "$(postgres_answer edge "$host")" = 2 ] || return 1
  done
}
no_published_port() {
  local ports
  ports=$(docker port "$postgres") && [ -z "$ports" ]
}

one_account_per_role() {
  [ "$(admin_api users | usernames)" = "$(printf '%s\n' "${roles[@]}" | sort | xargs)" ] || return 1
  local role
  for role in "${roles[@]}"; do
    [ "$(admin_api "roles/$role/users" | usernames)" = "$role" ] || return 1
  done
}
can_log_in() { [ -n "$(token butaca "$1" "$(password keycloak demo)")" ]; }
wrong_password_fails() {
  # The exact error, because an empty or unrelated answer proves nothing
  [[ $(log_in butaca buyer wrong) == *'"error":"invalid_grant"'* ]]
}
# The parameters of a login from the website. Any other goes after them
login_page() {
  http --get "$auth/realms/butaca/protocol/openid-connect/auth" -d client_id=butaca-web \
    -d response_type=code -d scope=openid -d redirect_uri=http://localhost:4200/signed-in "$@" \
    --output /dev/null --write-out '%{http_code} %{redirect_url}'
}
website_logs_in_with_pkce() {
  local challenge=0123456789012345678901234567890123456789012
  [ "$(login_page -d "code_challenge=$challenge" -d code_challenge_method=S256)" = '200 ' ]
}
website_needs_pkce() {
  [[ $(login_page) == *'error=invalid_request'*'code_challenge_method'* ]]
}
website_rejects_direct_passwords() {
  [[ $(log_in butaca buyer "$(password keycloak demo)" butaca-web) == *'"error":"unauthorized_client"'* ]]
}
website_returns_to_exact_addresses() {
  local client
  client=$(admin_api 'clients?clientId=butaca-web')
  # The first part proves that there was an answer
  [[ $client == *'"http://localhost:4200/signed-in"'* && $client != *'*'* ]]
}
redirect_keeps_port() {
  [ "$(http "$auth" --output /dev/null --write-out '%{redirect_url}')" = "$auth/" ]
}
no_secret_in_realm() {
  ! grep -oE '"(value|secret|secretData|privateKey)": *"[^"]*"' keycloak/butaca-realm.json |
    grep -vF '"value": "${DEMO_PASSWORD}"'
}
core_is_not_superuser() {
  [ "$(sql 'SELECT rolsuper FROM pg_roles WHERE rolname = current_user')" = f ]
}
all_passwords() {
  password postgres admin
  password postgres core
  password keycloak admin
  password keycloak demo
}

trap 'compose --progress quiet down --volumes' EXIT
compose --progress quiet down --volumes

check 'one command starts everything from nothing' start

postgres=$(compose ps --quiet postgres)
image=$(docker inspect --format '{{.Config.Image}}' "$postgres")
# Every address it has, on any network
read -ra addresses <<< "$(docker inspect \
  --format '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$postgres")"
check 'PostgreSQL answers to the data network' reachable_from_data
check 'PostgreSQL does not answer to the edge network' unreachable_from_edge
check 'PostgreSQL has no published port' no_published_port
check 'the application logs in and creates its schemas' sql 'CREATE SCHEMA survivor'
check 'the application is not a superuser' core_is_not_superuser
check 'Nginx redirects to the published port' redirect_keeps_port

admin_token=$(token master admin "$(password keycloak admin)")
check 'one account per role, and no other account' one_account_per_role
for role in "${roles[@]}"; do check "$role can log in" can_log_in "$role"; done
check 'a wrong password is rejected' wrong_password_fails
check 'the website can start a login' website_logs_in_with_pkce
check 'the website cannot log in without PKCE' website_needs_pkce
check 'the website cannot send a password directly' website_rejects_direct_passwords
check 'the website returns only to exact addresses' website_returns_to_exact_addresses
check 'the realm file has no secret' no_secret_in_realm

passwords=$(all_passwords)
compose --progress quiet down
check 'it starts again after being removed' start
check 'the passwords stay the same' [ "$(all_passwords)" = "$passwords" ]
check 'the data stays' [ "$(sql "SELECT to_regnamespace('survivor')")" = survivor ]
check 'the accounts still log in' can_log_in buyer

exit "$failed"
