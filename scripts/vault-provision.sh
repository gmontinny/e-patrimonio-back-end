#!/usr/bin/env sh
# Provisionamento de segredos no HashiCorp Vault (dev mode)
# Execute APOS `docker compose up -d vault` e ANTES de subir o servico `app`.
#
# Uso:
#   VAULT_ADDR=http://localhost:8200 \
#   VAULT_TOKEN=<seu-token> \
#   AUTH_JWT_SECRET_BASE64=$(openssl rand -base64 32) \
#   sh scripts/vault-provision.sh

set -e

VAULT_ADDR="${VAULT_ADDR:-http://localhost:8200}"
VAULT_TOKEN="${VAULT_TOKEN:?Defina VAULT_TOKEN}"
JWT_SECRET="${AUTH_JWT_SECRET_BASE64:?Defina AUTH_JWT_SECRET_BASE64}"
SILO_ACCESS="${SILO_ACCESS_KEY:-silo_admin}"
SILO_SECRET="${SILO_SECRET_KEY:-}"

export VAULT_ADDR VAULT_TOKEN

echo "Provisionando segredos em $VAULT_ADDR ..."

if [ -n "$SILO_SECRET" ]; then
  vault kv put secret/gmontinny \
    "auth.jwt.secret-base64=$JWT_SECRET" \
    "storage.silo.access-key=$SILO_ACCESS" \
    "storage.silo.secret-key=$SILO_SECRET"
else
  vault kv put secret/gmontinny \
    "auth.jwt.secret-base64=$JWT_SECRET"
fi

echo "Segredos provisionados. Execute: docker compose up -d app"
