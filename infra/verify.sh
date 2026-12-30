#!/usr/bin/env bash
# Checks the local environment on a disposable copy, with its own name, port and volumes.
# With BUTACA_VERSION it checks the images of that version. Without it, it builds them.
# Needs Docker, Node.js and curl. Takes about two minutes, and longer the first time, when it builds the images.
set -euo pipefail
cd "$(dirname "$0")"

project=butaca-verify
export BUTACA_PORT=8099
files=(--file compose.yaml)
if [ -n "${BUTACA_VERSION:-}" ]; then files+=(--file compose.published.yaml); fi
site=http://localhost:$BUTACA_PORT
auth=$site/auth
roles=(buyer organizer gate-staff)
# The services of this repo, and the ones of them that are in Java
services=$(node own-services.mjs)
read -ra own <<< "${services//$'\n'/ }"
java=()
for service in "${own[@]}"; do [ "$service" = nginx ] || java+=("$service"); done
failed=0

# Git Bash on Windows would change the paths of the containers
docker() { MSYS_NO_PATHCONV=1 command docker "$@"; }
compose() { docker compose --project-name "$project" "${files[@]}" "$@"; }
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
  # The first parts prove that there was an answer
  [[ $client == *'"http://localhost:4200/signed-in"'* && $client == *"\"$site/signed-in\""* && $client != *'*'* ]]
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
provider_cannot_open_the_database_of_core() {
  local answer
  answer=$(compose exec -T postgres sh -c \
    'PGPASSWORD=$(cat /run/butaca/provider-password) psql -qAt -h postgres -U butaca_provider -d "$1" -c "SELECT 1" 2>&1' \
    sh butaca_provider) && [ "$answer" = 1 ] || return 1
  answer=$(compose exec -T postgres sh -c \
    'PGPASSWORD=$(cat /run/butaca/provider-password) psql -qAt -h postgres -U butaca_provider -d "$1" -c "SELECT 1" 2>&1' \
    sh butaca) && return 1
  [[ $answer == *'permission denied for database'* ]]
}

everything_answers() {
  local path
  for path in 'api/v1/shows?limit=1' auth/realms/butaca; do
    [ "$(http --output /dev/null --write-out '%{http_code}' "$site/$path")" = 200 ] || return 1
  done
}
# Its places arrive in a message, through Kafka, maybe a moment after core answers
a_sample_show_is_on_sale() {
  local show
  for _ in $(seq 20); do
    show=$(http "$site/api/v1/shows?limit=1" | grep -o '"showId":"[^"]*"' | cut -d '"' -f 4) || true
    if [ -n "$show" ] && [[ $(http "$site/api/v1/shows/$show/availability") == *'"sections":[{'* ]]; then return; fi
    sleep 1
  done
  return 1
}
page_accepts_only_its_own_nonce() {
  local first second nonce
  first=$(http --include "$site/shows/any")
  second=$(http --include "$site/shows/any")
  nonce=$(sed -n 's/.*<butaca-root ngCspNonce="\([0-9a-f]\{32\}\)".*/\1/p' <<< "$first")
  [ -n "$nonce" ] && [[ $first == *"style-src 'self' 'nonce-$nonce'"* && $second != *"$nonce"* ]] &&
    [[ $first == *'Cache-Control: no-store'* && $first != *unsafe-* ]]
}
page_has_the_address_of_keycloak() {
  [[ $(http "$site/") == *"name=\"keycloak-origin\" content=\"$site\""* ]]
}
files_with_a_hash_are_kept() {
  local script
  script=$(http "$site/" | grep -o 'main-[^"]*\.js')
  [[ $(http --head "$site/$script") == *' 200 '*'immutable'* ]] &&
    [[ $(http --head "$site/main-00000000.js") == *' 404 '* ]]
}
keycloak_serves_its_own_files() {
  local style
  style=$(login_form | grep -o '/auth/resources/[^"]*\.css' | head -n 1)
  [ -n "$style" ] && [[ $(http --head "$site$style") == *' 200 '*'text/css'* ]]
}
# With a name like the ones of the website. An answer of Nginx would have the policy of the website
other_applications_keep_their_addresses() {
  local path answer
  for path in auth/any-00000000.js api/any-00000000.js; do
    answer=$(http --head "$site/$path")
    [[ $answer == HTTP/* && $answer != *"default-src 'none'"* ]] || return 1
  done
}
api_answers_with_its_own_correlation_id() {
  local answer
  answer=$(http --include -H 'X-Correlation-Id: chosen' "$site/api/v1/shows?limit=1")
  [[ $answer == *' 200 '*'X-Correlation-Id: '*'"showId"'* && $answer != *chosen* ]]
}

# The whole login of the website, as the browser does it
login_form() {
  http --cookie "$cookies" --cookie-jar "$cookies" --get "$auth/realms/butaca/protocol/openid-connect/auth" \
    -d client_id=butaca-web -d response_type=code -d scope=openid -d "redirect_uri=$site/signed-in" \
    -d "code_challenge=$challenge" -d code_challenge_method=S256
}
api_accepts_a_real_login() {
  local form code token
  form=$(login_form | sed -n 's/.*action="\([^"]*\)".*/\1/p' | sed 's/&amp;/\&/g')
  code=$(http --cookie "$cookies" --cookie-jar "$cookies" --output /dev/null --write-out '%{redirect_url}' \
    -d username=buyer --data-urlencode "password=$(password keycloak demo)" "$form" |
    sed -n 's/.*[?&]code=\([^&]*\).*/\1/p')
  token=$(http "$auth/realms/butaca/protocol/openid-connect/token" -d grant_type=authorization_code \
    -d client_id=butaca-web -d "redirect_uri=$site/signed-in" -d "code=$code" -d "code_verifier=$verifier" |
    sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')
  [ "$(status_of_tickets "$token")" = 200 ] && [ "$(status_of_tickets "${token%?????}wrong")" = 401 ]
}
status_of_tickets() {
  http --output /dev/null --write-out '%{http_code}' -H "Authorization: Bearer $1" "$site/api/v1/tickets"
}

# The same image, with the API in another place: here, a Keycloak that does not know the path
status_with_api_at() { # address
  local website container status
  website=$(docker inspect --format '{{.Config.Image}}' "$(compose ps --quiet nginx)")
  container=$(docker run --rm --detach --network "${project}_edge" --read-only --tmpfs /run:mode=1777 \
    --tmpfs /var/cache/nginx:mode=1777 --tmpfs /etc/nginx/conf.d:mode=1777 \
    --env "BUTACA_API_ADDRESS=$1" --env BUTACA_KEYCLOAK_ADDRESS=keycloak:8080 \
    --env "BUTACA_KEYCLOAK_ORIGIN=$site" "$website")
  # The first answers are a 502, until it finds the address
  status=$(docker exec "$container" sh -c 'for _ in $(seq 50); do
      code=$(wget -S -O /dev/null "http://127.0.0.1:8080/api/v1/shows?limit=1" 2>&1 |
        sed -n "s:.*HTTP/1.1 \([0-9]*\).*:\1:p" | head -n 1)
      case $code in 200 | 404) echo "$code"; exit ;; esac
      sleep 0.2
    done')
  docker stop --time 1 "$container" > /dev/null
  echo "$status"
}
one_image_works_with_two_apis() {
  [ "$(status_with_api_at core:8091)" = 200 ] && [ "$(status_with_api_at keycloak:8080)" = 404 ]
}

can_get() { # service, address
  compose exec -T "$1" /usr/bin/wget -q -T 3 -O /dev/null "$2" 2> /dev/null
}
only_the_data_network_reaches_the_simulator() {
  local path='v1/ledger?reference=verify' simulator address
  simulator=$(compose ps --quiet provider-simulator)
  address=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$simulator")
  # From core, which is in both networks, it answers. Nginx is only in edge
  can_get core "http://$address:8092/$path" && can_get nginx "http://core:8091/api/v1/shows?limit=1" &&
    ! can_get nginx "http://$address:8092/$path" && ! can_get nginx "http://provider-simulator:8092/$path" &&
    [ -z "$(docker port "$simulator")" ]
}
# Each of its tools is a JVM, which would take the heap of the broker
kafka() { # tool, arguments
  local tool=$1
  shift
  compose exec -T --env KAFKA_HEAP_OPTS=-Xmx64m kafka "/opt/kafka/bin/kafka-$tool.sh" --bootstrap-server kafka:9092 "$@"
}
only_the_data_network_reaches_kafka() {
  local kafka address
  kafka=$(compose ps --quiet kafka)
  address=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$kafka")
  [ -n "$address" ] && [ -z "$(docker port "$kafka")" ] && [ "$(kafka_port data "$address")" = open ] &&
    [ "$(kafka_port edge "$address")" = closed ] && [ "$(kafka_port edge kafka)" = closed ]
}
kafka_port() { # network, host
  docker run --rm --network "${project}_$1" --entrypoint /bin/bash "$image" -c \
    'timeout 3 bash -c "exec 3<>/dev/tcp/$1/9092" 2> /dev/null && echo open || echo closed' bash "$2"
}
kafka_creates_no_topic_by_itself() {
  echo lost | kafka console-producer --topic wrong-name --command-property max.block.ms=3000 > /dev/null 2>&1 || true
  local topics
  topics=$(kafka topics --list) && [[ $topics != *wrong-name* ]]
}
save_a_message() {
  kafka topics --create --topic survivors --partitions 1 > /dev/null &&
    echo survivor | kafka console-producer --topic survivors > /dev/null
}
the_message_stays() {
  [ "$(kafka console-consumer --topic survivors --from-beginning --max-messages 1 --timeout-ms 20000 2> /dev/null)" = survivor ]
}
# As infra/README.md says. With one message that says where it was
failed_messages_return() {
  local answer
  kafka topics --create --topic verify.dlq --partitions 1 > /dev/null &&
    kafka topics --create --topic returned --partitions 1 > /dev/null &&
    echo 'dlq-topic:returned,message-type:Verify|failed' | kafka console-producer --topic verify.dlq \
      --reader-property parse.headers=true --reader-property 'headers.delimiter=|' > /dev/null || return 1
  answer=$(compose exec -T core java -Xmx64m -cp app.jar com.butaca.messaging.ReturnFailedMessages \
    kafka:9092 verify.dlq) && [[ $answer == *'1 messages returned'* ]] || return 1
  answer=$(kafka console-consumer --topic returned --from-beginning --max-messages 1 --timeout-ms 20000 \
    --formatter-property print.headers=true 2> /dev/null)
  [ "$answer" = "message-type:Verify"$'\t'"failed" ]
}

# The one that its health check asks
health_address() { # service
  docker inspect --format '{{range .Config.Healthcheck.Test}}{{println .}}{{end}}' "$(compose ps --quiet "$1")" |
    grep '^http'
}
readiness() { # service
  compose exec -T "$1" /usr/bin/wget -q -T 15 -O - "$(health_address "$1")" 2>&1 || true
}
java_services_are_ready_without_details() {
  local service
  for service in "${java[@]}"; do
    [ "$(readiness "$service")" = '{"status":"UP"}' ] || return 1
  done
}
java_services_are_not_ready() {
  local service
  for service in "${java[@]}"; do
    [[ $(readiness "$service") == *' 503'* ]] || return 1
  done
}
# Nginx answers with the website or an error, and never with the health
nobody_outside_reaches_actuator() {
  local start path answer
  for start in '' api/ api/../ api/%2e%2e/; do
    for path in actuator/health/readiness actuator; do
      answer=$(http --path-as-is "$site/$start$path") && [ -n "$answer" ] || return 1
      [[ $answer != *'"UP"'* && $answer != *'"_links"'* ]] || return 1
    done
  done
}
# Docker gives 137 to what it had to kill. Java ends with 143 after the signal to stop, and Nginx with 0
own_containers_stop_by_themselves() {
  local service code
  compose --progress quiet stop "${own[@]}" || return 1
  for service in "${own[@]}"; do
    code=$(docker inspect --format '{{.State.ExitCode}}' "$(compose ps --all --quiet "$service")")
    case $code in 0 | 143) ;; *) return 1 ;; esac
  done
}
own_containers_are_not_root() {
  local service user
  for service in "${own[@]}"; do
    user=$(docker inspect --format '{{.Config.User}}' "$(compose ps --quiet "$service")")
    case $user in '' | root* | 0*) return 1 ;; esac
  done
}
can_write() { # service, file, address. Every image has wget, so it is what writes
  compose exec -T "$1" /usr/bin/wget -q -O "$2" "$3" 2> /dev/null
}
own_containers_write_only_in_memory() {
  local service memory disk address
  for service in "${own[@]}"; do
    memory=/tmp disk=/app address=$(health_address "$service")
    if [ "$service" = nginx ]; then memory=/run disk=/usr/share/nginx/html address=http://127.0.0.1:8080/; fi
    can_write "$service" "$memory/verify" "$address" || return 1
    ! can_write "$service" "$disk/verify" "$address" || return 1
    [ "$(docker inspect --format '{{.HostConfig.ReadonlyRootfs}}' "$(compose ps --quiet "$service")")" = true ] ||
      return 1
  done
}
inspect_shows_no_password() {
  local containers secret
  containers=$(compose ps --all --quiet | xargs docker inspect)
  [[ $containers == *configtree* ]] || return 1
  for secret in $(all_passwords); do
    [[ $containers != *"$secret"* ]] || return 1
  done
}
logs_are_json() { # service
  local logs
  logs=$(compose logs --no-log-prefix "$1") && [ -n "$logs" ] && ! grep -qv '^{.*}$' <<< "$logs"
}

all_passwords() {
  password postgres admin
  password postgres core
  password postgres provider
  password keycloak admin
  password keycloak demo
  # The image of core has no program that reads a file
  docker run --rm --volume "${project}_core-secrets:/secrets:ro" "$image" cat /secrets/BUTACA_TICKET_SIGNING_KEY
  echo
}

cookies=$(mktemp)
# The example of RFC 7636
verifier=dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk
challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM

remove_everything() { compose --progress quiet down --volumes --rmi local; }
trap 'remove_everything; rm -f "$cookies"' EXIT
remove_everything

check 'one command starts everything from nothing' start
# Before any other check, because the time that they take would hide a late answer
check 'the API and Keycloak answer as soon as it is ready' everything_answers
check 'a sample show goes on sale' a_sample_show_is_on_sale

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

check 'the page accepts only the styles with its nonce' page_accepts_only_its_own_nonce
check 'the page has the address of Keycloak' page_has_the_address_of_keycloak
check 'the browser keeps the files with a hash' files_with_a_hash_are_kept
check 'Keycloak serves its own files' keycloak_serves_its_own_files
check 'Nginx takes no address of Keycloak or the API' other_applications_keep_their_addresses
check 'the API answers, with its own correlation id' api_answers_with_its_own_correlation_id
check 'the API accepts a real login and rejects a changed token' api_accepts_a_real_login
check 'one image of the website works with two APIs' one_image_works_with_two_apis
check 'only the data network reaches the simulator' only_the_data_network_reaches_the_simulator
check 'only the data network reaches Kafka' only_the_data_network_reaches_kafka
check 'Kafka does not create a topic with a wrong name' kafka_creates_no_topic_by_itself
check 'Kafka saves a message' save_a_message
check 'the failed messages return to their topic' failed_messages_return
check 'the simulator cannot open the database of core' provider_cannot_open_the_database_of_core
check 'the images of the repo do not run as root' own_containers_are_not_root
check 'the images of the repo write only in memory' own_containers_write_only_in_memory
check 'docker inspect shows no password' inspect_shows_no_password
for service in "${java[@]}"; do check "the logs of $service are JSON" logs_are_json "$service"; done
check 'the readiness of the Java services shows no details' java_services_are_ready_without_details
check 'nobody outside Docker reaches the readiness' nobody_outside_reaches_actuator
check 'the images of the repo stop by themselves' own_containers_stop_by_themselves

passwords=$(all_passwords)
compose --progress quiet down
check 'it starts again after being removed' start
check 'the passwords stay the same' [ "$(all_passwords)" = "$passwords" ]
check 'the data stays' [ "$(sql "SELECT to_regnamespace('survivor')")" = survivor ]
check 'the message is still in Kafka' the_message_stays
check 'the accounts still log in' can_log_in buyer
compose --progress quiet stop kafka
check 'the Java services are ready without Kafka' java_services_are_ready_without_details
compose --progress quiet stop postgres
check 'the Java services are not ready without PostgreSQL' java_services_are_not_ready

exit "$failed"
