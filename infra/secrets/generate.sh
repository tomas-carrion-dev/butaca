#!/bin/sh
# Creates each missing password. Existing ones stay, because the stored data depends on them.
set -eu

create() {
  file=/secrets/$1
  owner=$2
  [ -s "$file" ] && return
  # 128 random bits in hexadecimal, so no character needs escaping
  od -An -N16 -tx1 /dev/urandom | tr -d ' \n' > "$file"
  chown "$owner" "$file"
  chmod 400 "$file"
}

keycloak_uid=1000

create postgres/admin-password postgres
create postgres/core-password postgres
create keycloak/admin-password "$keycloak_uid"
create keycloak/demo-password "$keycloak_uid"
