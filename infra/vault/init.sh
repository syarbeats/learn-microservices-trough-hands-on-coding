#!/bin/sh
# Writes the demo secrets into Vault's KV v2 engine (mounted at secret/).
# The Config Server's Vault backend serves:
#   secret/application        -> to every service
#   secret/<application-name> -> to that service only
set -e

vault kv put secret/application \
  spring.rabbitmq.username="$RABBITMQ_USER" \
  spring.rabbitmq.password="$RABBITMQ_PASSWORD" \
  demo.shared-secret="shared-secret-from-vault-42"

vault kv put secret/api-gateway \
  spring.security.oauth2.client.registration.google.client-id="$GOOGLE_CLIENT_ID" \
  spring.security.oauth2.client.registration.google.client-secret="$GOOGLE_CLIENT_SECRET"

vault kv put secret/product-service \
  spring.datasource.username="product_user" \
  spring.datasource.password="$PRODUCT_DB_PASSWORD"

vault kv put secret/inventory-service \
  spring.datasource.username="inventory_user" \
  spring.datasource.password="$INVENTORY_DB_PASSWORD"

vault kv put secret/order-service \
  spring.datasource.username="order_user" \
  spring.datasource.password="$ORDER_DB_PASSWORD"

vault kv put secret/user-service \
  spring.datasource.username="user_user" \
  spring.datasource.password="$USER_DB_PASSWORD"

# Without MAIL_HOST nothing is written, and config-repo/notification-service.yml applies: Mailpit.
# With it, the connection must be encrypted: from the start on port 465, with STARTTLS on others.
vault kv metadata delete secret/notification-service >/dev/null
if [ -n "$MAIL_HOST" ]; then
  if [ "$MAIL_PORT" = 465 ]; then tls=mail.smtp.ssl.enable; else tls=mail.smtp.starttls.required; fi
  vault kv put secret/notification-service \
    spring.mail.host="$MAIL_HOST" \
    spring.mail.port="$MAIL_PORT" \
    spring.mail.username="$MAIL_USERNAME" \
    spring.mail.password="$MAIL_PASSWORD" \
    "spring.mail.properties[$tls]=true" \
    notification.sender="${MAIL_FROM:-$MAIL_USERNAME}"
fi

echo "Vault secrets written."
