#!/bin/sh
# Creates each missing password. Existing ones stay, because the stored data depends on them.
set -eu
umask 077

create() {
  file=/secrets/$1
  owner=$2
  [ -s "$file" ] && return
  # 128 random bits in hexadecimal, so no character needs escaping
  password=$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')
  # The pipe hides a failure of od
  if [ "${#password}" -ne 32 ]; then
    echo "Could not generate $1" >&2
    exit 1
  fi
  # It gets its name at the end, so an interrupted start never leaves a wrong password
  printf %s "$password" > "$file.new"
  chown "$owner" "$file.new"
  chmod 400 "$file.new"
  mv "$file.new" "$file"
}

keycloak_uid=1000

create postgres/admin-password postgres
create postgres/core-password postgres
create keycloak/admin-password "$keycloak_uid"
create keycloak/demo-password "$keycloak_uid"
