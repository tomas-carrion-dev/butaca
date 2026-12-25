#!/bin/sh
# Creates each missing password. Existing ones stay, because the stored data depends on them.
set -eu
umask 077

create() {
  file=/secrets/$1
  owner=$2
  bytes=${3:-16}
  [ -s "$file" ] && return
  # 128 random bits by default, in hexadecimal, so no character needs escaping
  password=$(od -An -N"$bytes" -tx1 /dev/urandom | tr -d ' \n')
  # The pipe hides a failure of od
  if [ "${#password}" -ne $((bytes * 2)) ]; then
    echo "Could not generate $1" >&2
    exit 1
  fi
  # It gets its name at the end, so an interrupted start never leaves a wrong password
  printf %s "$password" > "$file.new"
  chown "$owner" "$file.new"
  chmod 400 "$file.new"
  mv "$file.new" "$file"
}

# Leaves a copy where another container can read it, without the other passwords of the first one.
# The name of the copy is the property that Spring reads
share() {
  file=/secrets/$2
  cp "/secrets/$1" "$file.new"
  chown "$app_uid" "$file.new"
  chmod 400 "$file.new"
  mv "$file.new" "$file"
}

keycloak_uid=1000
# The user of the images of core and of the simulator
app_uid=65532

create postgres/admin-password postgres
create postgres/core-password postgres
create postgres/provider-password postgres
create keycloak/admin-password "$keycloak_uid"
create keycloak/demo-password "$keycloak_uid"
# Signs the QR codes. The API reads it as Base64: 64 characters, which are 48 bytes
create core/BUTACA_TICKET_SIGNING_KEY "$app_uid" 32
share postgres/core-password core/BUTACA_DB_PASSWORD
share postgres/provider-password provider/BUTACA_PROVIDER_DB_PASSWORD
