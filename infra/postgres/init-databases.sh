#!/bin/bash
# Runs once, when the Postgres data volume is first created.
# Creates one database and one owner per service.
set -e

create_db() {
  local db=$1 user=$2 password=$3
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" <<-SQL
    CREATE USER $user WITH PASSWORD '$password';
    CREATE DATABASE $db OWNER $user;
SQL
}

create_db productdb   product_user   "$PRODUCT_DB_PASSWORD"
create_db inventorydb inventory_user "$INVENTORY_DB_PASSWORD"
create_db orderdb     order_user     "$ORDER_DB_PASSWORD"
