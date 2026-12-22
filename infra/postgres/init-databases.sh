#!/bin/bash
# Creates one database and one owner per service. Runs as the one-shot postgres-init container on
# every "docker compose up" and skips what exists, so a new service also gets its database on a
# data volume that was created before the service was added.
set -e

create_db() {
  local db=$1 user=$2 password=$3
  if [[ -z $(psql -tAc "SELECT 1 FROM pg_roles WHERE rolname = '$user'") ]]; then
    psql -v ON_ERROR_STOP=1 -c "CREATE USER $user WITH PASSWORD '$password'"
  fi
  if [[ -z $(psql -tAc "SELECT 1 FROM pg_database WHERE datname = '$db'") ]]; then
    psql -v ON_ERROR_STOP=1 -c "CREATE DATABASE $db OWNER $user"
  fi
}

create_db productdb   product_user   "$PRODUCT_DB_PASSWORD"
create_db inventorydb inventory_user "$INVENTORY_DB_PASSWORD"
create_db orderdb     order_user     "$ORDER_DB_PASSWORD"
create_db userdb      user_user      "$USER_DB_PASSWORD"

echo "Databases ready."
