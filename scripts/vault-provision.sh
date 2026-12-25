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

export VAULT_ADDR VAULT_TOKEN

echo "Provisionando segredos em $VAULT_ADDR ..."

vault kv put secret/gmontinny \
  "auth.jwt.secret-base64=$JWT_SECRET"

echo "Segredos provisionados. Execute: docker compose up -d app"
