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
sql() { compose exec -T postgres psql -U postgres -d butaca -Atc "$1"; }
usernames() { grep -o '"username":"[^"]*"' | cut -d '"' -f 4 | sort | xargs; }

check() {
  local name=$1
  shift
  if "$@"; then echo "ok    $name"; else echo "FAIL  $name" && failed=1; fi
}

token() { # realm, username, password
  curl -sS "$auth/realms/$1/protocol/openid-connect/token" -d grant_type=password \
    -d client_id=admin-cli -d "username=$2" -d "password=$3" |
    sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p'
}

admin_api() { curl -sS -H "Authorization: Bearer $admin_token" "$auth/admin/realms/butaca/$1"; }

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
  # Its name and every address it has, on any network
  for host in postgres $(docker inspect \
    --format '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' "$postgres"); do
    [ "$(postgres_answer edge "$host")" = 2 ] || return 1
  done
}
no_published_port() { [ -z "$(docker port "$postgres")" ]; }

one_account_per_role() {
  [ "$(admin_api users | usernames)" = "$(printf '%s\n' "${roles[@]}" | sort | xargs)" ] || return 1
  local role
  for role in "${roles[@]}"; do
    [ "$(admin_api "roles/$role/users" | usernames)" = "$role" ] || return 1
  done
}
can_log_in() { [ -n "$(token butaca "$1" "$(password keycloak demo)")" ]; }
wrong_password_fails() { [ -z "$(token butaca buyer wrong)" ]; }
no_secret_in_realm() {
  ! grep -oE '"(value|secret|secretData|privateKey)": *"[^"]*"' keycloak/butaca-realm.json |
    grep -vF '"value": "${DEMO_PASSWORD}"'
}
core_is_not_superuser() {
  [ "$(sql "SELECT rolsuper FROM pg_roles WHERE rolname = 'butaca_core'")" = f ]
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
check 'PostgreSQL answers to the data network' reachable_from_data
check 'PostgreSQL does not answer to the edge network' unreachable_from_edge
check 'PostgreSQL has no published port' no_published_port
check 'the application role is not a superuser' core_is_not_superuser

admin_token=$(token master admin "$(password keycloak admin)")
check 'one account per role, and no other account' one_account_per_role
for role in "${roles[@]}"; do check "$role can log in" can_log_in "$role"; done
check 'a wrong password is rejected' wrong_password_fails
check 'the realm file has no secret' no_secret_in_realm

passwords=$(all_passwords)
sql 'CREATE TABLE survivor ()' > /dev/null
compose --progress quiet down
check 'it starts again after being removed' start
check 'the passwords stay the same' [ "$(all_passwords)" = "$passwords" ]
check 'the data stays' [ "$(sql "SELECT to_regclass('survivor')")" = survivor ]
check 'the accounts still log in' can_log_in buyer

exit "$failed"
